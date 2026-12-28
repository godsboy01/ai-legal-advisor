package com.winston.ailegaladvisor.modules.chat.support;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.winston.ailegaladvisor.integration.llm.LlmMessage;
import com.winston.ailegaladvisor.integration.llm.LlmProperties;
import com.winston.ailegaladvisor.integration.rag.LawCitation;
import com.winston.ailegaladvisor.integration.rag.RagFacade;
import com.winston.ailegaladvisor.modules.chat.entity.ChatMessage;
import com.winston.ailegaladvisor.modules.chat.mapper.ChatMessageMapper;
import com.winston.ailegaladvisor.modules.file.support.SessionMaterialReader;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.memory.ChatMemory;
import dev.langchain4j.memory.chat.MessageWindowChatMemory;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;

/**
 * 按会话从 DB 组装本轮 LLM 上下文。
 * <p>
 * 【学习·波次 B】历史真相仍在 MySQL；MessageWindow + maxContextChars。
 * 【学习·Iter-5】可注入法规检索上下文（system 消息，仅本轮）。
 */
@Component
@RequiredArgsConstructor
public class SessionPromptAssembler {

    private final ChatMessageMapper chatMessageMapper;
    private final LlmProperties llmProperties;
    private final RagFacade ragFacade;
    private final SessionMaterialReader sessionMaterialReader;

    /**
     * 组装发送给模型的消息列表（不含全局 system；由 RoutingLlmClient 前置）。
     *
     * @param citations 本轮 RAG 命中；空则不加检索上下文
     */
    public List<LlmMessage> assemble(Long sessionId, List<LawCitation> citations) {
        int maxMessages = Math.max(1, llmProperties.getMaxHistoryMessages());
        List<ChatMessage> newestFirst = chatMessageMapper.selectList(new LambdaQueryWrapper<ChatMessage>()
                .eq(ChatMessage::getSessionId, sessionId)
                .eq(ChatMessage::getStatus, "SUCCESS")
                .orderByDesc(ChatMessage::getId)
                .last("LIMIT " + maxMessages));

        ChatMemory memory = MessageWindowChatMemory.builder()
                .id(sessionId)
                .maxMessages(maxMessages)
                .build();
        // 【学习】库里按 id 倒序取出最近 N 条，这里必须倒着填回正序，否则对话顺序会反
        for (int i = newestFirst.size() - 1; i >= 0; i--) {
            ChatMessage item = newestFirst.get(i);
            if ("user".equals(item.getRole())) {
                memory.add(UserMessage.from(nullToEmpty(item.getContent())));
            } else if ("assistant".equals(item.getRole())) {
                memory.add(AiMessage.from(nullToEmpty(item.getContent())));
            }
        }

        List<LlmMessage> prompt = new ArrayList<>();
        String materialBlock = sessionMaterialReader.buildContextBlock(sessionId);
        if (StringUtils.hasText(materialBlock)) {
            prompt.add(new LlmMessage("system", materialBlock));
        }
        String ragBlock = ragFacade.buildContextBlock(citations == null ? List.of() : citations);
        if (StringUtils.hasText(ragBlock)) {
            // 【学习】本轮检索上下文用 system，避免污染用户历史气泡
            prompt.add(new LlmMessage("system", ragBlock));
        }
        for (dev.langchain4j.data.message.ChatMessage msg : memory.messages()) {
            if (msg instanceof UserMessage userMessage) {
                prompt.add(new LlmMessage("user", userMessage.singleText()));
            } else if (msg instanceof AiMessage aiMessage) {
                prompt.add(new LlmMessage("assistant", nullToEmpty(aiMessage.text())));
            }
        }
        return trimByMaxChars(prompt, llmProperties.getMaxContextChars());
    }

    /**
     * 路由阶段用的近几轮对话，不含检索块。当前用户消息若已落库，会出现在列表末尾。
     */
    public List<LlmMessage> recentDialogue(Long sessionId) {
        int maxMessages = Math.max(1, llmProperties.getMaxHistoryMessages());
        List<ChatMessage> newestFirst = chatMessageMapper.selectList(new LambdaQueryWrapper<ChatMessage>()
                .eq(ChatMessage::getSessionId, sessionId)
                .eq(ChatMessage::getStatus, "SUCCESS")
                .orderByDesc(ChatMessage::getId)
                .last("LIMIT " + maxMessages));
        List<LlmMessage> dialogue = new ArrayList<>();
        for (int i = newestFirst.size() - 1; i >= 0; i--) {
            ChatMessage item = newestFirst.get(i);
            if ("user".equals(item.getRole())) {
                dialogue.add(new LlmMessage("user", nullToEmpty(item.getContent())));
            } else if ("assistant".equals(item.getRole())) {
                dialogue.add(new LlmMessage("assistant", nullToEmpty(item.getContent())));
            }
        }
        return dialogue;
    }

    /**
     * 【学习】从最新消息往回累加，超过预算则丢掉更旧的轮次；system 检索块尽量保留。
     */
    static List<LlmMessage> trimByMaxChars(List<LlmMessage> messages, int maxContextChars) {
        if (messages == null || messages.isEmpty()) {
            return List.of();
        }
        int budget = Math.max(1, maxContextChars);
        List<LlmMessage> systemPrefix = new ArrayList<>();
        List<LlmMessage> rest = new ArrayList<>();
        boolean collectingSystem = true;
        for (LlmMessage item : messages) {
            if (collectingSystem && "system".equalsIgnoreCase(item.getRole())) {
                systemPrefix.add(item);
            } else {
                collectingSystem = false;
                rest.add(item);
            }
        }
        List<LlmMessage> keptRest = new ArrayList<>();
        int total = systemPrefix.stream().mapToInt(m -> nullToEmpty(m.getContent()).length()).sum();
        for (int i = rest.size() - 1; i >= 0; i--) {
            LlmMessage item = rest.get(i);
            int len = nullToEmpty(item.getContent()).length();
            if (!keptRest.isEmpty() && total + len > budget) {
                break;
            }
            keptRest.add(0, item);
            total += len;
        }
        List<LlmMessage> result = new ArrayList<>(systemPrefix);
        result.addAll(keptRest);
        return result;
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
