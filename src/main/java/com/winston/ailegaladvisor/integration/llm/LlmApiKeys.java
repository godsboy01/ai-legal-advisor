package com.winston.ailegaladvisor.integration.llm;

import org.springframework.util.StringUtils;

/**
 * 本地 OpenAI 兼容端点允许不配真实 Key；LangChain4j 仍要求非空，故用占位串。
 */
public final class LlmApiKeys {

    public static final String LOCAL_PLACEHOLDER = "local-no-key";

    private LlmApiKeys() {
    }

    public static boolean isBlankOrPlaceholder(String apiKey) {
        return !StringUtils.hasText(apiKey) || LOCAL_PLACEHOLDER.equals(apiKey.trim());
    }

    public static String forClient(String apiKey) {
        return isBlankOrPlaceholder(apiKey) ? LOCAL_PLACEHOLDER : apiKey.trim();
    }
}
