package com.winston.ailegaladvisor.modules.chat.support;

import com.winston.ailegaladvisor.integration.llm.LlmMessage;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SessionPromptAssemblerTrimTests {

    @Test
    void trimKeepsAllLeadingSystemMessages() {
        List<LlmMessage> messages = List.of(
                new LlmMessage("system", "材料上下文：押金叁仟元"),
                new LlmMessage("system", "检索上下文：押金应当返还"),
                new LlmMessage("user", "旧问题"),
                new LlmMessage("assistant", "旧回答"),
                new LlmMessage("user", "押金约定是多少？")
        );

        List<LlmMessage> trimmed = SessionPromptAssembler.trimByMaxChars(messages, 28);

        assertEquals("system", trimmed.get(0).getRole());
        assertTrue(trimmed.get(0).getContent().contains("叁仟元"));
        assertEquals("system", trimmed.get(1).getRole());
        assertTrue(trimmed.get(1).getContent().contains("押金应当返还"));
        assertEquals("user", trimmed.get(trimmed.size() - 1).getRole());
        assertTrue(trimmed.stream().noneMatch(item -> "旧问题".equals(item.getContent())));
    }
}
