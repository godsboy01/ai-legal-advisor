package com.winston.ailegaladvisor.modules.chat.support;

import com.winston.ailegaladvisor.integration.llm.LlmGateway;
import com.winston.ailegaladvisor.integration.llm.LlmMessage;
import com.winston.ailegaladvisor.integration.rag.RagProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ChatRagRouterTests {

    @Mock
    private LlmGateway llmGateway;
    @Mock
    private SessionPromptAssembler sessionPromptAssembler;

    private RagProperties ragProperties;
    private ChatRagRouter router;

    @BeforeEach
    void setUp() {
        ragProperties = new RagProperties();
        ragProperties.setEnabled(true);
        ragProperties.setRouterEnabled(true);
        router = new ChatRagRouter(llmGateway, sessionPromptAssembler, ragProperties);
    }

    @Test
    void greetingJsonSkipsRetrieval() {
        ChatRagRouter.RagDecision decision = router.decide(3L, "你好", 9L);

        assertFalse(decision.needRag());
        verify(llmGateway, never()).chatWithoutAppSystem(eq(9L), any());
    }

    @Test
    void obviousLegalQuestionRetrievesWithoutRouterModel() {
        ChatRagRouter.RagDecision decision = router.decide(3L, "房东到期不退押金怎么办", 9L);

        assertTrue(decision.needRag());
        assertEquals("房东到期不退押金怎么办", decision.query());
        verify(llmGateway, never()).chatWithoutAppSystem(eq(9L), any());
    }

    @Test
    void legalJsonUsesRewrittenQuery() {
        when(sessionPromptAssembler.recentDialogue(3L)).thenReturn(List.of(
                new LlmMessage("user", "房东不退押金")));
        when(llmGateway.chatWithoutAppSystem(eq(9L), any()))
                .thenReturn("```json\n{\"needRag\":true,\"query\":\"房屋租赁 押金返还\"}\n```");

        ChatRagRouter.RagDecision decision = router.decide(3L, "那我能要多少", 9L);

        assertTrue(decision.needRag());
        assertEquals("房屋租赁 押金返还", decision.query());
    }

    @Test
    void unparsableOutputFallsBackToOriginalQuery() {
        when(sessionPromptAssembler.recentDialogue(3L)).thenReturn(List.of());
        when(llmGateway.chatWithoutAppSystem(eq(9L), any()))
                .thenReturn("我是法律顾问，下面开始分析。");

        ChatRagRouter.RagDecision decision = router.decide(3L, "请继续说明刚才的情况", 9L);

        assertTrue(decision.needRag());
        assertEquals("请继续说明刚才的情况", decision.query());
    }

    @Test
    void emptyRewrittenQueryFallsBackToOriginal() {
        when(sessionPromptAssembler.recentDialogue(3L)).thenReturn(List.of());
        when(llmGateway.chatWithoutAppSystem(eq(9L), any()))
                .thenReturn("{\"needRag\":true,\"query\":\"  \"}");

        ChatRagRouter.RagDecision decision = router.decide(3L, "请继续说明刚才的情况", 9L);

        assertTrue(decision.needRag());
        assertEquals("请继续说明刚才的情况", decision.query());
    }

    @Test
    void routerDisabledAlwaysRetrievesOriginalQuery() {
        ragProperties.setRouterEnabled(false);

        ChatRagRouter.RagDecision decision = router.decide(3L, "你好", 9L);

        assertTrue(decision.needRag());
        assertEquals("你好", decision.query());
    }

    @Test
    void routingPromptContainsHistoryAndMarker() {
        when(sessionPromptAssembler.recentDialogue(3L)).thenReturn(List.of(
                new LlmMessage("user", "房东不退押金"),
                new LlmMessage("assistant", "可以先协商")));
        when(llmGateway.chatWithoutAppSystem(eq(9L), any()))
                .thenReturn("{\"needRag\":true,\"query\":\"押金\"}");

        router.decide(3L, "那利息呢", 9L);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<LlmMessage>> captor = ArgumentCaptor.forClass(List.class);
        verify(llmGateway).chatWithoutAppSystem(eq(9L), captor.capture());
        List<LlmMessage> prompt = captor.getValue();
        assertTrue(prompt.get(0).getContent().contains(ChatRagRouter.ROUTER_MARKER));
        assertTrue(prompt.stream().anyMatch(m -> "房东不退押金".equals(m.getContent())));
        assertTrue(prompt.stream().anyMatch(m -> "那利息呢".equals(m.getContent())));
    }
}
