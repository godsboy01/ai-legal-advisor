package com.winston.ailegaladvisor.integration.llm;

import com.winston.ailegaladvisor.common.exception.BusinessException;
import com.winston.ailegaladvisor.common.result.ResultCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Optional;

/**
 * 解析对话应使用的 LLM 端点：指定 provider → 默认启用项 → yml 兜底。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LlmProviderRegistry {

    private final LlmProviderCatalog llmProviderCatalog;
    private final LlmKeyCipher llmKeyCipher;
    private final LlmProperties llmProperties;

    public LlmEndpoint resolve(Long providerId) {
        if (providerId != null) {
            LlmProviderSnapshot row = llmProviderCatalog.findEnabledById(providerId)
                    .orElseThrow(() -> new BusinessException(ResultCode.BAD_REQUEST.getCode(), "所选模型不可用"));
            return toEndpoint(row);
        }
        Optional<LlmProviderSnapshot> def = llmProviderCatalog.findDefaultEnabled();
        if (def.isPresent()) {
            return toEndpoint(def.get());
        }
        List<LlmProviderSnapshot> enabled = listEnabled();
        if (!enabled.isEmpty()) {
            return toEndpoint(enabled.get(0));
        }
        return ymlFallback().orElse(null);
    }

    public Optional<LlmEndpoint> ymlFallback() {
        if (!llmProperties.hasApiKey()) {
            return Optional.empty();
        }
        return Optional.of(new LlmEndpoint(
                null,
                "默认配置(yml)",
                "DEEPSEEK",
                llmProperties.getBaseUrl(),
                llmProperties.getApiKey(),
                llmProperties.getModel(),
                null,
                true));
    }

    public List<LlmProviderSnapshot> listEnabled() {
        return llmProviderCatalog.listEnabled();
    }

    private LlmEndpoint toEndpoint(LlmProviderSnapshot row) {
        String plain = llmKeyCipher.decrypt(row.getApiKeyEnc());
        if (!StringUtils.hasText(plain) && !"CUSTOM".equalsIgnoreCase(row.getVendor())) {
            throw new BusinessException(ResultCode.INTERNAL_ERROR.getCode(), "模型密钥无效");
        }
        return new LlmEndpoint(
                row.getId(),
                row.getName(),
                row.getVendor(),
                row.getBaseUrl(),
                LlmApiKeys.forClient(plain),
                row.getModel(),
                row.getUpdatedAt(),
                false);
    }
}
