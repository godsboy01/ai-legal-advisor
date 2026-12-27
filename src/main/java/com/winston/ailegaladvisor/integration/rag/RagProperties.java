package com.winston.ailegaladvisor.integration.rag;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * RAG 配置（Iter-5 / P1 Hybrid / 本地 Chroma）。
 */
@Data
@Component
@ConfigurationProperties(prefix = "app.rag")
public class RagProperties {

    /** 总开关 */
    private boolean enabled = true;

    /**
     * 两段式路由：先判断是否需要检索。关闭时回退为每轮都用原文检索。
     */
    private boolean routerEnabled = true;

    /** 返回条数 */
    private int topK = 3;

    /** 单条引用正文最大字符 */
    private int maxChunkChars = 800;

    /** OpenAI 兼容 embedding 模型名（memory 模式用） */
    private String embeddingModel = "text-embedding-3-small";

    /**
     * 是否启用向量检索。
     * chroma 模式下探测 Python /health；memory 模式探测 OpenAI 兼容 embedding。
     */
    private boolean embeddingEnabled = false;

    /**
     * 向量后端：chroma（本地 BGE+Chroma HTTP） / memory（进程内 OpenAI 兼容） / none。
     */
    private String vectorStore = "chroma";

    /** 本地 Chroma RAG 服务根地址，如 http://127.0.0.1:8001 */
    private String chromaBaseUrl = "http://127.0.0.1:8001";

    /**
     * 独立 Embedding 网关；空则回落 app.llm.base-url（仅 memory 模式）。
     */
    private String embeddingBaseUrl = "";

    /** 独立 Embedding Key；空则回落 app.llm.api-key（仅 memory 模式） */
    private String embeddingApiKey = "";

    /** 混合检索：向量权重 */
    private double hybridVectorWeight = 0.65;

    /** 混合检索：关键词权重 */
    private double hybridLexicalWeight = 0.35;

    public boolean useChroma() {
        return "chroma".equalsIgnoreCase(vectorStore == null ? "" : vectorStore.trim());
    }

    public boolean useMemoryEmbedding() {
        return "memory".equalsIgnoreCase(vectorStore == null ? "" : vectorStore.trim());
    }
}
