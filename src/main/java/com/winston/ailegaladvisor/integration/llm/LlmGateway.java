package com.winston.ailegaladvisor.integration.llm;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * 对话 LLM 入口：按 providerId 解析端点并调用，无配置则 Mock。
 * 普通咨询会注入法律顾问 system；路由调用走 chatWithoutAppSystem，避免模型直接作答。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LlmGateway {

    private final LlmProviderRegistry providerRegistry;
    private final OpenAiCompatClientFactory clientFactory;
    private final MockLlmClient mockLlmClient;
    private final LlmProperties llmProperties;

    public String chat(Long providerId, List<LlmMessage> messages) {
        return invokeChat(providerId, withSystemPrompt(messages));
    }

    /**
     * 路由等内部调用：不前置法律顾问 system，避免模型直接作答而不输出 JSON。
     */
    public String chatWithoutAppSystem(Long providerId, List<LlmMessage> messages) {
        return invokeChat(providerId, messages == null ? List.of() : messages);
    }

    private String invokeChat(Long providerId, List<LlmMessage> messages) {
        LlmEndpoint endpoint = providerRegistry.resolve(providerId);
        // 【学习】没有任何可用厂商时回落 Mock，保证无 Key 也能把咨询主链路跑通
        if (endpoint == null) {
            log.info("无可用 LLM 配置，使用 Mock");
            return mockLlmClient.chat(messages);
        }
        log.debug("LLM chat providerId={} name={} model={} fallback={}",
                endpoint.providerId(), endpoint.name(), endpoint.model(), endpoint.fallback());
        LlmModelBeans beans = clientFactory.getOrCreate(endpoint);
        return clientFactory.chat(beans, messages);
    }

    public void streamChat(Long providerId, List<LlmMessage> messages,
                           Consumer<String> onDelta, BooleanSupplier cancelled) {
        List<LlmMessage> withSystem = withSystemPrompt(messages);
        LlmEndpoint endpoint = providerRegistry.resolve(providerId);
        if (endpoint == null) {
            log.info("无可用 LLM 配置，使用 Mock 流式");
            mockLlmClient.streamChat(withSystem, onDelta, cancelled);
            return;
        }
        log.debug("LLM stream providerId={} name={} model={} fallback={}",
                endpoint.providerId(), endpoint.name(), endpoint.model(), endpoint.fallback());
        LlmModelBeans beans = clientFactory.getOrCreate(endpoint);
        clientFactory.streamChat(beans, withSystem, onDelta, cancelled);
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
