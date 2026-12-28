package com.winston.ailegaladvisor.modules.llmconfig.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.winston.ailegaladvisor.common.exception.BusinessException;
import com.winston.ailegaladvisor.common.result.ResultCode;
import com.winston.ailegaladvisor.integration.llm.LlmProviderCatalog;
import com.winston.ailegaladvisor.modules.llmconfig.dto.LlmPreferenceResponse;
import com.winston.ailegaladvisor.modules.llmconfig.entity.UserLlmPreference;
import com.winston.ailegaladvisor.modules.llmconfig.mapper.UserLlmPreferenceMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * 用户级默认模型：跨浏览器记住上次选用的厂商。
 */
@Service
@RequiredArgsConstructor
public class LlmPreferenceService {

    private final UserLlmPreferenceMapper preferenceMapper;
    private final LlmProviderCatalog llmProviderCatalog;

    public LlmPreferenceResponse getPreference(Long userId) {
        UserLlmPreference row = findByUserId(userId);
        LlmPreferenceResponse response = new LlmPreferenceResponse();
        if (row == null) {
            return response;
        }
        // 【学习】用户上次选的模型若已被禁用，当作未设置，避免前端选中一个不可用 id
        if (llmProviderCatalog.findEnabledById(row.getProviderId()).isEmpty()) {
            return response;
        }
        response.setProviderId(row.getProviderId());
        return response;
    }

    @Transactional
    public LlmPreferenceResponse savePreference(Long userId, Long providerId) {
        if (providerId == null || llmProviderCatalog.findEnabledById(providerId).isEmpty()) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), "所选模型不可用");
        }
        LocalDateTime now = LocalDateTime.now();
        UserLlmPreference row = findByUserId(userId);
        if (row == null) {
            row = new UserLlmPreference();
            row.setUserId(userId);
            row.setProviderId(providerId);
            row.setCreatedAt(now);
            row.setUpdatedAt(now);
            preferenceMapper.insert(row);
        } else {
            row.setProviderId(providerId);
            row.setUpdatedAt(now);
            preferenceMapper.updateById(row);
        }
        LlmPreferenceResponse response = new LlmPreferenceResponse();
        response.setProviderId(providerId);
        return response;
    }

    private UserLlmPreference findByUserId(Long userId) {
        return preferenceMapper.selectOne(new LambdaQueryWrapper<UserLlmPreference>()
                .eq(UserLlmPreference::getUserId, userId)
                .last("LIMIT 1"));
    }
}
