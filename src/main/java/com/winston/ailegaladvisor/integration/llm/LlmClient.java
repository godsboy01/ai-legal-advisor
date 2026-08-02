package com.winston.ailegaladvisor.integration.llm;

import java.util.List;
import java.util.function.Consumer;

/**
 * 大模型客户端抽象（由 Mock 或 LangChain4j 实现）。
 */
public interface LlmClient {

    /**
     * 同步完整回复。
     */
    String chat(List<LlmMessage> messages);

    /**
     * 流式回复；onDelta 每次推送增量文本。
     */
    void streamChat(List<LlmMessage> messages, Consumer<String> onDelta);
}
