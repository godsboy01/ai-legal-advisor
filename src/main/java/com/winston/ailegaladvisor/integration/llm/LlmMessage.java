package com.winston.ailegaladvisor.integration.llm;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * LLM 对话消息。
 */
@Data
@AllArgsConstructor
public class LlmMessage {

    private String role;
    private String content;
}
