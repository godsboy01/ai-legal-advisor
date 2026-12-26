package com.winston.ailegaladvisor.integration.llm;

import java.util.List;
import java.util.Optional;

/**
 * LLM 配置读取端口。实现放在业务模块，集成层不直接碰 mapper。
 */
public interface LlmProviderCatalog {

    Optional<LlmProviderSnapshot> findEnabledById(Long id);

    Optional<LlmProviderSnapshot> findDefaultEnabled();

    List<LlmProviderSnapshot> listEnabled();
}
