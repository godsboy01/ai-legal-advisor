package com.winston.ailegaladvisor.modules.chat.support;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.winston.ailegaladvisor.integration.llm.LlmMessage;
import com.winston.ailegaladvisor.integration.llm.LlmProperties;
import com.winston.ailegaladvisor.modules.chat.entity.ChatMessage;
import com.winston.ailegaladvisor.modules.chat.mapper.ChatMessageMapper;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.memory.ChatMemory;
import dev.langchain4j.memory.chat.MessageWindowChatMemory;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 按会话从 DB 组装本轮 LLM 上下文。
 * <p>
 * 【学习·波次 B】历史真相仍在 MySQL；此处用 LangChain4j {@link MessageWindowChatMemory}
 * 做条数窗口，再用 {@code maxContextChars} 从新到旧裁剪，防止上下文爆炸。
 */
@Component
@RequiredArgsConstructor
public class SessionPromptAssembler {

    private final ChatMessageMapper chatMessageMapper;
    private final LlmProperties llmProperties;

    /**
     * 组装发送给模型的消息列表（不含 system；system 由 RoutingLlmClient 统一前置）。
     */
    public List<LlmMessage> assemble(Long sessionId) {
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
        // DB 查出的是新→旧，写入 Memory 需旧→新
        for (int i = newestFirst.size() - 1; i >= 0; i--) {
            ChatMessage item = newestFirst.get(i);
            if ("user".equals(item.getRole())) {
                memory.add(UserMessage.from(nullToEmpty(item.getContent())));
            } else if ("assistant".equals(item.getRole())) {
                memory.add(AiMessage.from(nullToEmpty(item.getContent())));
            }
        }

        List<LlmMessage> prompt = new ArrayList<>();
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
     * 【学习】从最新消息往回累加，超过预算则丢掉更旧的轮次；至少保留最新一条。
     */
    static List<LlmMessage> trimByMaxChars(List<LlmMessage> messages, int maxContextChars) {
        if (messages == null || messages.isEmpty()) {
            return List.of();
        }
        int budget = Math.max(1, maxContextChars);
        List<LlmMessage> kept = new ArrayList<>();
        int total = 0;
        for (int i = messages.size() - 1; i >= 0; i--) {
            LlmMessage item = messages.get(i);
            int len = nullToEmpty(item.getContent()).length();
            if (!kept.isEmpty() && total + len > budget) {
                break;
            }
            kept.add(0, item);
            total += len;
        }
        return kept;
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
