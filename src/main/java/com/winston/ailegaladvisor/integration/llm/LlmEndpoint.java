package com.winston.ailegaladvisor.integration.llm;

import java.time.LocalDateTime;

/**
 * 一次调用解析出的端点（库配置或 yml 兜底）。
 */
public record LlmEndpoint(
        Long providerId,
        String name,
        String vendor,
        String baseUrl,
        String apiKey,
        String model,
        LocalDateTime versionStamp,
        boolean fallback
) {
    public String cacheKey() {
        String stamp = versionStamp == null ? "0" : versionStamp.toString();
        return (providerId == null ? "yml" : providerId) + "|" + stamp + "|" + model;
    }
}
