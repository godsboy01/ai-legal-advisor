package com.winston.ailegaladvisor.modules.chat.support;

import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.winston.ailegaladvisor.integration.llm.LlmGateway;
import com.winston.ailegaladvisor.integration.llm.LlmMessage;
import com.winston.ailegaladvisor.integration.rag.RagProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;

/**
 * 两段式 RAG 路由：本地意图门先判闲聊/法律问句，不确定时再让模型给出是否检索和检索句。
 * 本类不执行检索，也不生成法律回答。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ChatRagRouter {

    public static final String ROUTER_MARKER = "RAG_ROUTER";

    private static final String ROUTER_PROMPT = ROUTER_MARKER + """
            
            你只判断当前用户问题是否需要检索法律知识库，不要回答法律问题。
            只输出一个 JSON 对象，不要 Markdown，不要解释：
            {"needRag":true或false,"query":"面向知识库的检索句"}
            needRag=false：问候、感谢、闲聊、与法规无关的操作问题。此时 query 可为空字符串。
            needRag=true：涉及权利义务、合同、赔偿、诉讼、具体法条或需要知识库依据的问题。
            若是追问，query 应结合上文补全主题。
            """;

    private final LlmGateway llmGateway;
    private final SessionPromptAssembler sessionPromptAssembler;
    private final RagProperties ragProperties;

    public RagDecision decide(Long sessionId, String userQuery, Long providerId) {
        String original = userQuery == null ? "" : userQuery.trim();
        if (!ragProperties.isEnabled()) {
            return new RagDecision(false, original);
        }
        if (!ragProperties.isRouterEnabled()) {
            return new RagDecision(true, original);
        }
        // 【学习】先走本地意图门：明确闲聊/法律问句不再打一轮路由模型
        RagIntentGate.Verdict gate = RagIntentGate.classify(original);
        if (gate == RagIntentGate.Verdict.SKIP) {
            return new RagDecision(false, "");
        }
        if (gate == RagIntentGate.Verdict.RETRIEVE) {
            return new RagDecision(true, original);
        }
        try {
            List<LlmMessage> prompt = buildPrompt(sessionId, original);
            String raw = llmGateway.chatWithoutAppSystem(providerId, prompt);
            return parse(raw, original);
        } catch (Exception ex) {
            // 【学习】路由失败时保守回退为检索，宁可多查一次，也不要把法律问题当成闲聊
            log.warn("RAG 路由失败，回退为原文检索 sessionId={}: {}", sessionId, ex.getMessage());
            return new RagDecision(true, original);
        }
    }

    RagDecision parse(String raw, String fallbackQuery) {
        String json = extractJsonObject(raw);
        if (!StringUtils.hasText(json)) {
            log.warn("RAG 路由输出无法解析，回退为原文检索: {}", raw);
            return new RagDecision(true, fallbackQuery);
        }
        try {
            JSONObject obj = JSONUtil.parseObj(json);
            if (!obj.containsKey("needRag")) {
                log.warn("RAG 路由缺少 needRag，回退为原文检索: {}", raw);
                return new RagDecision(true, fallbackQuery);
            }
            boolean needRag = obj.getBool("needRag", true);
            if (!needRag) {
                return new RagDecision(false, "");
            }
            String query = obj.getStr("query");
            if (!StringUtils.hasText(query)) {
                query = fallbackQuery;
            }
            return new RagDecision(true, query.trim());
        } catch (Exception ex) {
            log.warn("RAG 路由 JSON 解析失败，回退为原文检索: {}", ex.getMessage());
            return new RagDecision(true, fallbackQuery);
        }
    }

    private List<LlmMessage> buildPrompt(Long sessionId, String userQuery) {
        List<LlmMessage> prompt = new ArrayList<>();
        prompt.add(new LlmMessage("system", ROUTER_PROMPT.trim()));
        List<LlmMessage> history = sessionPromptAssembler.recentDialogue(sessionId);
        prompt.addAll(history);
        boolean alreadyHasCurrent = !history.isEmpty()
                && "user".equals(history.get(history.size() - 1).getRole())
                && userQuery.equals(history.get(history.size() - 1).getContent());
        if (!alreadyHasCurrent) {
            prompt.add(new LlmMessage("user", userQuery));
        }
        return prompt;
    }

    static String extractJsonObject(String raw) {
        if (!StringUtils.hasText(raw)) {
            return "";
        }
        int start = raw.indexOf('{');
        int end = raw.lastIndexOf('}');
        if (start < 0 || end <= start) {
            return "";
        }
        return raw.substring(start, end + 1);
    }

    public record RagDecision(boolean needRag, String query) {
    }
}
