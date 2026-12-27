package com.winston.ailegaladvisor.integration.llm;

import com.winston.ailegaladvisor.modules.chat.support.ChatRagRouter;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

class MockLlmClientRouterTests {

    private final MockLlmClient client = new MockLlmClient();

    @Test
    void greetingRouterReturnsNeedRagFalse() {
        String reply = client.chat(List.of(
                new LlmMessage("system", ChatRagRouter.ROUTER_MARKER + " 只输出 JSON"),
                new LlmMessage("user", "你好")));
        assertTrue(reply.contains("\"needRag\":false") || reply.contains("\"needRag\": false"));
    }

    @Test
    void legalRouterReturnsNeedRagTrue() {
        String reply = client.chat(List.of(
                new LlmMessage("system", ChatRagRouter.ROUTER_MARKER + " 只输出 JSON"),
                new LlmMessage("user", "房东不退押金怎么办")));
        assertTrue(reply.contains("\"needRag\":true") || reply.contains("\"needRag\": true"));
    }
}
