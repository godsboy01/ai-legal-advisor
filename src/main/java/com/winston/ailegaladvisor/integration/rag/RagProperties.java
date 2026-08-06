package com.winston.ailegaladvisor.integration.rag;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * RAG 配置（Iter-5 / P1 Hybrid）。
 */
@Data
@Component
@ConfigurationProperties(prefix = "app.rag")
public class RagProperties {

    /** 总开关 */
    private boolean enabled = true;

    /** 返回条数 */
    private int topK = 3;

    /** 单条引用正文最大字符 */
    private int maxChunkChars = 800;

    /** OpenAI 兼容 embedding 模型名（厂商不支持时会自动降级 lexical） */
    private String embeddingModel = "text-embedding-3-small";

    /**
     * 是否尝试向量检索。DeepSeek 等多数国产网关无 embedding，可设 false 跳过探测。
     */
    private boolean embeddingEnabled = false;

    /**
     * 独立 Embedding 网关；空则回落 app.llm.base-url。
     * 【学习】聊天用 DeepSeek、向量用 OpenAI/百炼 时可分开配。
     */
    private String embeddingBaseUrl = "";

    /** 独立 Embedding Key；空则回落 app.llm.api-key */
    private String embeddingApiKey = "";

    /** 混合检索：向量权重（与 lexical 归一化后加权） */
    private double hybridVectorWeight = 0.65;

    /** 混合检索：关键词权重 */
    private double hybridLexicalWeight = 0.35;
}
