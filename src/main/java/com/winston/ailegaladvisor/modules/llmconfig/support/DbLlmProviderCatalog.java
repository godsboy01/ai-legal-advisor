package com.winston.ailegaladvisor.modules.llmconfig.support;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.winston.ailegaladvisor.integration.llm.LlmProviderCatalog;
import com.winston.ailegaladvisor.integration.llm.LlmProviderSnapshot;
import com.winston.ailegaladvisor.modules.llmconfig.entity.LlmProvider;
import com.winston.ailegaladvisor.modules.llmconfig.mapper.LlmProviderMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

@Slf4j
@Component
@RequiredArgsConstructor
public class DbLlmProviderCatalog implements LlmProviderCatalog {

    private final LlmProviderMapper llmProviderMapper;

    @Override
    public Optional<LlmProviderSnapshot> findEnabledById(Long id) {
        if (id == null) {
            return Optional.empty();
        }
        try {
            LlmProvider row = llmProviderMapper.selectById(id);
            if (row == null || !Boolean.TRUE.equals(row.getEnabled())) {
                return Optional.empty();
            }
            return Optional.of(toSnapshot(row));
        } catch (Exception ex) {
            log.warn("读取 llm_provider 失败: {}", ex.getMessage());
            return Optional.empty();
        }
    }

    @Override
    public Optional<LlmProviderSnapshot> findDefaultEnabled() {
        try {
            LlmProvider row = llmProviderMapper.selectOne(new LambdaQueryWrapper<LlmProvider>()
                    .eq(LlmProvider::getEnabled, true)
                    .eq(LlmProvider::getIsDefault, true)
                    .last("LIMIT 1"));
            return row == null ? Optional.empty() : Optional.of(toSnapshot(row));
        } catch (Exception ex) {
            return Optional.empty();
        }
    }

    @Override
    public List<LlmProviderSnapshot> listEnabled() {
        try {
            return llmProviderMapper.selectList(new LambdaQueryWrapper<LlmProvider>()
                            .eq(LlmProvider::getEnabled, true)
                            .orderByAsc(LlmProvider::getSortOrder)
                            .orderByAsc(LlmProvider::getId))
                    .stream()
                    .map(this::toSnapshot)
                    .toList();
        } catch (Exception ex) {
            log.warn("读取 llm_provider 失败（请执行 schema_v7）: {}", ex.getMessage());
            return List.of();
        }
    }

    private LlmProviderSnapshot toSnapshot(LlmProvider row) {
        LlmProviderSnapshot snapshot = new LlmProviderSnapshot();
        snapshot.setId(row.getId());
        snapshot.setName(row.getName());
        snapshot.setVendor(row.getVendor());
        snapshot.setBaseUrl(row.getBaseUrl());
        snapshot.setApiKeyEnc(row.getApiKeyEnc());
        snapshot.setModel(row.getModel());
        snapshot.setEnabled(row.getEnabled());
        snapshot.setIsDefault(row.getIsDefault());
        snapshot.setSortOrder(row.getSortOrder());
        snapshot.setUpdatedAt(row.getUpdatedAt());
        return snapshot;
    }
}
