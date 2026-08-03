package com.winston.ailegaladvisor.integration.llm;

import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.StreamingChatModel;

/**
 * 真实 LLM 模型持有者（单例 Bean 容器）。
 * <p>
 * 【学习】无 api-key 时 {@link #absent()}，Routing 走 Mock；有 Key 时两个 Model 各建一次、全局复用。
 */
public record LlmModelBeans(ChatModel chatModel, StreamingChatModel streamingChatModel) {

    public static LlmModelBeans absent() {
        return new LlmModelBeans(null, null);
    }

    public boolean available() {
        return chatModel != null && streamingChatModel != null;
    }
}
