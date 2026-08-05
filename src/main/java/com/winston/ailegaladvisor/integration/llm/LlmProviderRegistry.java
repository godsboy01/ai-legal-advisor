package com.winston.ailegaladvisor.integration.llm;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.winston.ailegaladvisor.common.exception.BusinessException;
import com.winston.ailegaladvisor.common.result.ResultCode;
import com.winston.ailegaladvisor.modules.llmconfig.entity.LlmProvider;
import com.winston.ailegaladvisor.modules.llmconfig.mapper.LlmProviderMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.List;

/**
 * 解析对话应使用的 LLM 端点：指定 provider → 默认启用项 → yml 兜底。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LlmProviderRegistry {

    private final LlmProviderMapper llmProviderMapper;
    private final LlmKeyCipher llmKeyCipher;
    private final LlmProperties llmProperties;

    public LlmEndpoint resolve(Long providerId) {
        if (providerId != null) {
            LlmProvider row = llmProviderMapper.selectById(providerId);
            if (row == null || !Boolean.TRUE.equals(row.getEnabled())) {
                throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), "所选模型不可用");
            }
            return toEndpoint(row);
        }
        LlmProvider def = findDefaultEnabled();
        if (def != null) {
            return toEndpoint(def);
        }
        List<LlmProvider> enabled = listEnabled();
        if (!enabled.isEmpty()) {
            return toEndpoint(enabled.get(0));
        }
        return ymlFallback().orElse(null);
    }

    public java.util.Optional<LlmEndpoint> ymlFallback() {
        if (!llmProperties.hasApiKey()) {
            return java.util.Optional.empty();
        }
        return java.util.Optional.of(new LlmEndpoint(
                null,
                "默认配置(yml)",
                "DEEPSEEK",
                llmProperties.getBaseUrl(),
                llmProperties.getApiKey(),
                llmProperties.getModel(),
                null,
                true));
    }

    public List<LlmProvider> listEnabled() {
        try {
            return llmProviderMapper.selectList(new LambdaQueryWrapper<LlmProvider>()
                    .eq(LlmProvider::getEnabled, true)
                    .orderByAsc(LlmProvider::getSortOrder)
                    .orderByAsc(LlmProvider::getId));
        } catch (Exception ex) {
            log.warn("读取 llm_provider 失败（请执行 schema_v7）: {}", ex.getMessage());
            return List.of();
        }
    }

    private LlmProvider findDefaultEnabled() {
        try {
            return llmProviderMapper.selectOne(new LambdaQueryWrapper<LlmProvider>()
                    .eq(LlmProvider::getEnabled, true)
                    .eq(LlmProvider::getIsDefault, true)
                    .last("LIMIT 1"));
        } catch (Exception ex) {
            return null;
        }
    }

    private LlmEndpoint toEndpoint(LlmProvider row) {
        String plain = llmKeyCipher.decrypt(row.getApiKeyEnc());
        if (!StringUtils.hasText(plain)) {
            throw new BusinessException(ResultCode.INTERNAL_ERROR.getCode(), "模型密钥无效");
        }
        return new LlmEndpoint(
                row.getId(),
                row.getName(),
                row.getVendor(),
                row.getBaseUrl(),
                plain,
                row.getModel(),
                row.getUpdatedAt(),
                false);
    }
}
