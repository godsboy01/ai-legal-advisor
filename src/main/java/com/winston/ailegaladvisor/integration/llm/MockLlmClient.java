package com.winston.ailegaladvisor.integration.llm;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * 无 API Key 时的本地模拟回复（支持伪流式）。
 */
@Component
public class MockLlmClient implements LlmClient {

    @Override
    public String chat(List<LlmMessage> messages) {
        return buildReply(messages);
    }

    @Override
    public void streamChat(List<LlmMessage> messages, Consumer<String> onDelta, BooleanSupplier cancelled) {
        String reply = buildReply(messages);
        int step = Math.max(8, reply.length() / 20);
        for (int i = 0; i < reply.length(); i += step) {
            if (cancelled.getAsBoolean()) {
                throw new StreamCancelledException();
            }
            int end = Math.min(reply.length(), i + step);
            onDelta.accept(reply.substring(i, end));
            try {
                Thread.sleep(40L);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new StreamCancelledException();
            }
        }
        if (cancelled.getAsBoolean()) {
            throw new StreamCancelledException();
        }
    }

    private String buildReply(List<LlmMessage> messages) {
        String lastUser = "";
        for (int i = messages.size() - 1; i >= 0; i--) {
            if ("user".equals(messages.get(i).getRole())) {
                lastUser = messages.get(i).getContent();
                break;
            }
        }
        return """
                ## 初步分析（Mock）

                我已收到你的问题：

                > %s

                ### 结论要点
                1. 这是本地 Mock 回复，用于验证会话与流式输出链路。
                2. 配置环境变量 `DEEPSEEK_API_KEY`（或 `LLM_API_KEY`）后，将通过 LangChain4j 调用 DeepSeek。

                ### 建议你补充
                - 主体身份（个人/公司）
                - 关键时间线与证据材料
                - 期望达到的结果

                > 声明：以上内容仅供一般性参考，不构成正式法律意见。
                """.formatted(lastUser == null ? "" : lastUser.trim());
    }
}
