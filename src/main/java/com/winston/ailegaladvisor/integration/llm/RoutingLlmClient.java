package com.winston.ailegaladvisor.integration.llm;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * 按配置在 Mock 与 LangChain4j（OpenAI 兼容）实现之间路由。
 * <p>
 * 【学习】ChatService 只依赖 LlmClient；本类是 @Primary，有 api-key 走真模型，否则 Mock 伪流式，
 * 方便本地无 Key 也能联调打字机 UI。
 * <p>
 * 【学习·波次 B】真模型是否可用还取决于 {@link LlmModelBeans#available()}（启动时单例初始化）。
 */
@Slf4j
@Primary
@Service
@RequiredArgsConstructor
public class RoutingLlmClient implements LlmClient {

    private final LlmProperties llmProperties;
    private final MockLlmClient mockLlmClient;
    private final LangChain4jLlmClient langChain4jLlmClient;

    @Override
    public String chat(List<LlmMessage> messages) {
        return delegate().chat(withSystemPrompt(messages));
    }

    @Override
    public void streamChat(List<LlmMessage> messages, Consumer<String> onDelta, BooleanSupplier cancelled) {
        delegate().streamChat(withSystemPrompt(messages), onDelta, cancelled);
    }

    /** 【学习】路由决策点：环境变量 / yml 里配了 Key 且模型单例可用才打 DeepSeek */
    private LlmClient delegate() {
        if (llmProperties.hasApiKey()) {
            return langChain4jLlmClient;
        }
        log.info("未配置 app.llm.api-key，使用 Mock LLM");
        return mockLlmClient;
    }

    private List<LlmMessage> withSystemPrompt(List<LlmMessage> messages) {
        List<LlmMessage> result = new ArrayList<>();
        if (StringUtils.hasText(llmProperties.getSystemPrompt())) {
            result.add(new LlmMessage("system", llmProperties.getSystemPrompt().trim()));
        }
        result.addAll(messages);
        return result;
    }
}
