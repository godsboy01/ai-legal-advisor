package com.winston.ailegaladvisor.modules.llmconfig.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.winston.ailegaladvisor.common.exception.BusinessException;
import com.winston.ailegaladvisor.common.result.ResultCode;
import com.winston.ailegaladvisor.integration.llm.LlmApiKeys;
import com.winston.ailegaladvisor.integration.llm.LlmEndpoint;
import com.winston.ailegaladvisor.integration.llm.LlmKeyCipher;
import com.winston.ailegaladvisor.integration.llm.LlmMessage;
import com.winston.ailegaladvisor.integration.llm.LlmModelBeans;
import com.winston.ailegaladvisor.integration.llm.LlmProviderRegistry;
import com.winston.ailegaladvisor.integration.llm.LlmProviderSnapshot;
import com.winston.ailegaladvisor.integration.llm.OpenAiCompatClientFactory;
import com.winston.ailegaladvisor.modules.llmconfig.domain.LlmVendor;
import com.winston.ailegaladvisor.modules.llmconfig.dto.LlmProviderOptionResponse;
import com.winston.ailegaladvisor.modules.llmconfig.dto.LlmProviderResponse;
import com.winston.ailegaladvisor.modules.llmconfig.dto.LlmProviderTestRequest;
import com.winston.ailegaladvisor.modules.llmconfig.dto.LlmProviderUpsertRequest;
import com.winston.ailegaladvisor.modules.llmconfig.dto.LlmVendorPresetResponse;
import com.winston.ailegaladvisor.modules.llmconfig.entity.LlmProvider;
import com.winston.ailegaladvisor.modules.llmconfig.mapper.LlmProviderMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * 全局 LLM 厂商配置（管理员工作台）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class LlmProviderService {

    private final LlmProviderMapper llmProviderMapper;
    private final LlmKeyCipher llmKeyCipher;
    private final OpenAiCompatClientFactory clientFactory;
    private final LlmProviderRegistry providerRegistry;

    public List<LlmVendorPresetResponse> listPresets() {
        return Arrays.stream(LlmVendor.values()).map(v -> {
            LlmVendorPresetResponse item = new LlmVendorPresetResponse();
            item.setCode(v.getCode());
            item.setLabel(v.getLabel());
            item.setDefaultBaseUrl(v.getDefaultBaseUrl());
            item.setDefaultModel(v.getDefaultModel());
            return item;
        }).toList();
    }

    public List<LlmProviderResponse> listAll() {
        return llmProviderMapper.selectList(new LambdaQueryWrapper<LlmProvider>()
                        .orderByAsc(LlmProvider::getSortOrder)
                        .orderByAsc(LlmProvider::getId))
                .stream()
                .map(this::toResponse)
                .toList();
    }

    public List<LlmProviderOptionResponse> listOptions() {
        List<LlmProviderOptionResponse> options = new ArrayList<>();
        for (LlmProviderSnapshot row : providerRegistry.listEnabled()) {
            options.add(toOption(row, false));
        }
        if (options.isEmpty()) {
            providerRegistry.ymlFallback().ifPresent(ep -> {
                LlmProviderOptionResponse fallback = new LlmProviderOptionResponse();
                fallback.setId(null);
                fallback.setName(ep.name());
                fallback.setVendor(ep.vendor());
                fallback.setVendorLabel(LlmVendor.fromCode(ep.vendor()).map(LlmVendor::getLabel).orElse(ep.vendor()));
                fallback.setModel(ep.model());
                fallback.setIsDefault(true);
                fallback.setFallback(true);
                options.add(fallback);
            });
        }
        return options;
    }

    @Transactional
    public LlmProviderResponse create(LlmProviderUpsertRequest request) {
        LlmVendor vendor = requireVendor(request.getVendor());
        String code = normalizeCode(request.getCode());
        assertCodeUnique(code, null);
        if (vendor.requiresApiKey() && !StringUtils.hasText(request.getApiKey())) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), "请填写 API Key");
        }

        LlmProvider row = new LlmProvider();
        applyUpsert(row, request, vendor, code, true);
        LocalDateTime now = LocalDateTime.now();
        row.setCreatedAt(now);
        row.setUpdatedAt(now);
        llmProviderMapper.insert(row);
        if (Boolean.TRUE.equals(row.getIsDefault())) {
            clearOtherDefaults(row.getId());
        }
        clientFactory.invalidateAll();
        return toResponse(llmProviderMapper.selectById(row.getId()));
    }

    @Transactional
    public LlmProviderResponse update(Long id, LlmProviderUpsertRequest request) {
        LlmProvider row = requireProvider(id);
        LlmVendor vendor = requireVendor(request.getVendor());
        String code = normalizeCode(request.getCode());
        assertCodeUnique(code, id);
        applyUpsert(row, request, vendor, code, false);
        row.setUpdatedAt(LocalDateTime.now());
        llmProviderMapper.updateById(row);
        if (Boolean.TRUE.equals(row.getIsDefault())) {
            clearOtherDefaults(id);
        }
        clientFactory.invalidateProvider(id);
        return toResponse(llmProviderMapper.selectById(id));
    }

    @Transactional
    public void delete(Long id) {
        requireProvider(id);
        llmProviderMapper.deleteById(id);
        clientFactory.invalidateProvider(id);
    }

    @Transactional
    public LlmProviderResponse setDefault(Long id) {
        LlmProvider row = requireProvider(id);
        if (!Boolean.TRUE.equals(row.getEnabled())) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), "请先启用该模型");
        }
        row.setIsDefault(true);
        row.setUpdatedAt(LocalDateTime.now());
        llmProviderMapper.updateById(row);
        clearOtherDefaults(id);
        return toResponse(row);
    }

    public String testConnectivity(LlmProviderTestRequest request) {
        String baseUrl;
        String apiKey;
        String model;
        if (request.getProviderId() != null) {
            LlmEndpoint endpoint = providerRegistry.resolve(request.getProviderId());
            baseUrl = endpoint.baseUrl();
            apiKey = endpoint.apiKey();
            model = endpoint.model();
        } else {
            baseUrl = request.getBaseUrl();
            apiKey = request.getApiKey();
            model = request.getModel();
            if (!StringUtils.hasText(baseUrl) || !StringUtils.hasText(model)) {
                throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), "请填写 baseUrl / model");
            }
            apiKey = LlmApiKeys.forClient(apiKey);
        }
        try {
            LlmModelBeans beans = clientFactory.buildEphemeral(baseUrl, apiKey, model);
            String reply = clientFactory.chat(beans, List.of(
                    new LlmMessage("user", "请只回复：ok")));
            return StringUtils.hasText(reply) ? reply.trim() : "ok";
        } catch (Exception ex) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(),
                    "连通性测试失败：" + (ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage()));
        }
    }

    private void applyUpsert(LlmProvider row, LlmProviderUpsertRequest request,
                             LlmVendor vendor, String code, boolean creating) {
        row.setCode(code);
        row.setName(request.getName().trim());
        row.setVendor(vendor.getCode());
        row.setBaseUrl(request.getBaseUrl().trim());
        row.setModel(request.getModel().trim());
        row.setEnabled(request.getEnabled() == null || request.getEnabled());
        row.setIsDefault(Boolean.TRUE.equals(request.getIsDefault()));
        row.setSortOrder(request.getSortOrder() == null ? 0 : request.getSortOrder());
        // 【学习】更新时 apiKey 留空表示不改密钥；新建 CUSTOM 可写入本地占位 Key
        if (creating || StringUtils.hasText(request.getApiKey())) {
            String plain = StringUtils.hasText(request.getApiKey())
                    ? request.getApiKey().trim()
                    : LlmApiKeys.LOCAL_PLACEHOLDER;
            row.setApiKeyEnc(llmKeyCipher.encrypt(plain));
        }
    }

    private void clearOtherDefaults(Long keepId) {
        llmProviderMapper.update(null, new LambdaUpdateWrapper<LlmProvider>()
                .ne(LlmProvider::getId, keepId)
                .set(LlmProvider::getIsDefault, false));
    }

    private LlmProvider requireProvider(Long id) {
        LlmProvider row = llmProviderMapper.selectById(id);
        if (row == null) {
            throw new BusinessException(ResultCode.NOT_FOUND.getCode(), "厂商配置不存在");
        }
        return row;
    }

    private LlmVendor requireVendor(String code) {
        return LlmVendor.fromCode(code)
                .orElseThrow(() -> new BusinessException(ResultCode.BAD_REQUEST.getCode(), "无效的厂商类型"));
    }

    private void assertCodeUnique(String code, Long excludeId) {
        LambdaQueryWrapper<LlmProvider> query = new LambdaQueryWrapper<LlmProvider>()
                .eq(LlmProvider::getCode, code);
        if (excludeId != null) {
            query.ne(LlmProvider::getId, excludeId);
        }
        if (llmProviderMapper.selectCount(query) > 0) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), "编码已存在：" + code);
        }
    }

    private static String normalizeCode(String code) {
        return code.trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_-]", "-");
    }

    private LlmProviderResponse toResponse(LlmProvider row) {
        LlmProviderResponse response = new LlmProviderResponse();
        response.setId(row.getId());
        response.setCode(row.getCode());
        response.setName(row.getName());
        response.setVendor(row.getVendor());
        response.setVendorLabel(LlmVendor.fromCode(row.getVendor()).map(LlmVendor::getLabel).orElse(row.getVendor()));
        response.setBaseUrl(row.getBaseUrl());
        try {
            String plain = llmKeyCipher.decrypt(row.getApiKeyEnc());
            response.setApiKeyMasked(LlmApiKeys.isBlankOrPlaceholder(plain) ? "" : LlmKeyCipher.mask(plain));
        } catch (Exception ex) {
            response.setApiKeyMasked("****");
        }
        response.setModel(row.getModel());
        response.setEnabled(row.getEnabled());
        response.setIsDefault(row.getIsDefault());
        response.setSortOrder(row.getSortOrder());
        response.setCreatedAt(row.getCreatedAt());
        response.setUpdatedAt(row.getUpdatedAt());
        return response;
    }

    private LlmProviderOptionResponse toOption(LlmProviderSnapshot row, boolean fallback) {
        LlmProviderOptionResponse option = new LlmProviderOptionResponse();
        option.setId(row.getId());
        option.setName(row.getName());
        option.setVendor(row.getVendor());
        option.setVendorLabel(LlmVendor.fromCode(row.getVendor()).map(LlmVendor::getLabel).orElse(row.getVendor()));
        option.setModel(row.getModel());
        option.setIsDefault(Boolean.TRUE.equals(row.getIsDefault()));
        option.setFallback(fallback);
        return option;
    }
}
