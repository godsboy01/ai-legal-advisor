package com.winston.ailegaladvisor.integration.llm;

import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * 大模型客户端抽象（由 Mock 或 LangChain4j 实现）。
 * <p>
 * 【学习】业务层只依赖本接口；真正选哪家实现看 RoutingLlmClient（@Primary）。
 */
public interface LlmClient {

    /**
     * 同步完整回复。
     */
    String chat(List<LlmMessage> messages);

    /**
     * 流式回复；onDelta 每次推送增量文本。
     */
    default void streamChat(List<LlmMessage> messages, Consumer<String> onDelta) {
        streamChat(messages, onDelta, () -> false);
    }

    /**
     * 【学习】打字机数据源：onDelta = 一段 token；cancelled = 停止生成检查点。
     */
    void streamChat(List<LlmMessage> messages, Consumer<String> onDelta, BooleanSupplier cancelled);
}
