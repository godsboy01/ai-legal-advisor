# 22 · 本地 BGE + Milvus 接入方案与 RAG 技术栈选型

> 整理日期：2026-08-21  
> 关联：[20 RAG切片与匹配](./20-RAG切片与匹配及优化方案.md)、[21 ChromaDB入门](./21-ChromaDB与Embedding入门及项目接入思路.md)、[19 LLM工作台](./19-LLM工作台多厂商.md)

## 一、目标架构（已定方向）

```text
云端：LLM 对话（DeepSeek / 通义等，LlmProviderRegistry + OpenAI 兼容）
本地：BGE Embedding → Milvus 向量库 → MySQL 存切片正文与元数据
检索：LexicalScorer（关键词）+ Milvus 向量 → hybrid（KnowledgeRagStore 已有逻辑）
```

| 层级 | 选型 | 说明 |
|------|------|------|
| LLM | 云端为主，后续支持本地 | 已有 `LlmGateway` / `llm_provider`，换 provider 即可 |
| Embedding | **本地 BGE** | 数据不出域 |
| 向量库 | **Milvus** | 持久化、可扩展，替代 `InMemoryEmbeddingStore` |
| 正文与元数据 | MySQL `law_chunk` | 不变 |

---

## 二、市面主流 RAG 技术栈（速览）

### 2.1 五层结构

```text
① 业务应用      Spring Boot / FastAPI
② 编排框架      LangChain4j / Spring AI / LangChain
③ Embedding     云端 API 或 本地 BGE / Ollama / TEI
④ 向量数据库    Milvus / Qdrant / pgvector / Elasticsearch
⑤ 正文存储      MySQL / PostgreSQL + 切片表
```

### 2.2 Java 编排层

| 框架 | 地位 |
|------|------|
| **LangChain4j** | 本项目已用；RAG、VectorStore、OpenAI 兼容 |
| **Spring AI** | Spring 官方，新项目常见 |
| **自研薄封装** | `KnowledgeRagStore` 即 hybrid + 落库 |

### 2.3 向量库（企业 Java 生产常见）

| 产品 | 场景 |
|------|------|
| **Milvus** | 大规模、本项目选定 |
| Qdrant | 性能/过滤好，云原生 |
| pgvector | 已有 PostgreSQL 时少组件 |
| Chroma | Python 学习/POC，Java 生产较少 |

### 2.4 低代码（非开发框架）

Dify、RAGFlow、Coze 等——快速上线用；深度定制仍回落 LangChain4j / Spring AI。

---

## 三、中文 Embedding 模型选型

### 3.1 结论（法律 RAG）

| 场景 | 推荐 |
|------|------|
| **生产首选** | **`BAAI/bge-m3`** |
| 资源极紧（仅 CPU） | `bge-large-zh-v1.5` 或 `bge-base-zh-v1.5` |
| MVP / 演示 | `bge-small-zh-v1.5`（不推荐生产） |
| 有 GPU、追求 SOTA | `Qwen3-Embedding-0.6B/4B` |

### 3.2 为何法律场景优先 bge-m3（非 small）

| 能力 | 价值 |
|------|------|
| 中文检索强（C-MTEB 第一梯队） | 法条语义召回 |
| **8192 token** | 长条、章节路径不易截断 |
| **Dense + Sparse** | 与现有 LexicalScorer、Milvus hybrid 互补 |
| 1024 维 | 与 Milvus collection 常见配置一致 |
| MIT、可本地 | 符合 embedding 全本地 |

### 3.3 模型对比表

| 模型 | 维度 | 最大长度 | 体量 | 本项目 |
|------|------|----------|------|--------|
| **bge-m3** | 1024 | 8192 | ~568M | **推荐** |
| bge-large-zh-v1.5 | 1024 | 512 | ~326M | 切片恒 <512 token 时可备选 |
| bge-base-zh-v1.5 | 768 | 512 | ~102M | 低配 |
| bge-small-zh-v1.5 | 512 | 512 | ~24M | 仅练手 |
| OpenAI embedding-3 | 1536 | 8191 | API | 非本地目标 |

### 3.4 P2 配套 Reranker

`BAAI/bge-reranker-v2-m3`：Milvus 召回 Top20 → rerank → Top3。

### 3.5 推荐配置草案

```yaml
app:
  rag:
    embedding-enabled: true
    embedding-model: bge-m3
    embedding-dimension: 1024
    embedding-base-url: http://127.0.0.1:8081/v1   # TEI / Xinference / Ollama
    embedding-api-key: local
    hybrid-vector-weight: 0.65
    hybrid-lexical-weight: 0.35
    vector-store: milvus
    milvus:
      host: 127.0.0.1
      port: 19530
      collection: law_chunk_vectors
      metric-type: COSINE
```

---

## 四、Milvus 部署方式（不限于 Docker）

对 Java 而言 Milvus 只是 **host:port 服务**，部署方式与业务代码解耦。

| 方式 | 是否需要 Docker | 适用 |
|------|-----------------|------|
| **Docker Compose** | 是 | 开发、单机生产（最省事） |
| **RPM/DEB 裸机** | 否 | Linux 生产，`systemctl start milvus` |
| **K8s + Helm** | 容器运行时 | 集群、高可用 |
| **Zilliz Cloud** | 否 | 托管（向量非全本地则不符合） |
| **Milvus Lite** | 否 | Python 嵌入式，**不适合 Java 生产** |

**Windows 开发**：无原生 Windows 服务端；常用 Docker Desktop、WSL2 内 DEB、或远程 Linux。

Milvus 3.x Standalone 可用 Woodpecker + 内嵌 etcd，裸机安装比老版本简单。

---

## 五、后续改进步骤（6 阶段）

```mermaid
flowchart LR
  P0[阶段0 基础设施] --> P1[阶段1 本地 BGE]
  P1 --> P2[阶段2 Milvus]
  P2 --> P3[阶段3 索引同步]
  P3 --> P4[阶段4 检索提质]
  P4 --> P5[阶段5 本地 LLM 预留]
```

### 阶段 0：基础设施（1～2 天）

- 部署 Milvus（Docker 或 Linux DEB）
- 部署 BGE 服务（TEI / Xinference / Ollama），暴露 OpenAI 兼容 `/v1/embeddings`
- 固定 **model 名、dimension=1024、metric=COSINE**

### 阶段 1：本地 BGE Embedding（2～3 天）

- 扩展 `RagProperties`：`embedding-provider`、`embedding-dimension`
- 抽离 `EmbeddingModelFactory`（从 `KnowledgeRagStore` 拆出）
- 本地 BGE 仍用 `OpenAiEmbeddingModel` + 本地 `base-url`（改动最小）
- 暂保留 `InMemoryEmbeddingStore`，先验证 `mode=hybrid`

**涉及**：`RagProperties.java`、`KnowledgeRagStore.java`、`application-dev.yml`

### 阶段 2：Milvus 持久化（4～6 天）

- 依赖：`langchain4j-milvus-v2`（与 LangChain4j 版本对齐）
- 新增 `LawVectorStore` 接口 + `MilvusLawVectorStore`
- `KnowledgeRagStore`：`addEmbedding` / `removeByDocumentId` / `scoreEmbedding` 改走 Milvus
- `chunkMap` 保留（lexical 仍扫内存）

**Collection 字段建议**：`id`=chunkId，`vector`=1024 维，`metadata`=documentId/articleNo/chunkKind

### 阶段 3：索引同步与存量迁移（2～3 天）

- 上传/重切 → MySQL → `upsertChunks` → BGE → Milvus
- 删文档 → Milvus 按 documentId 删除
- ADMIN：`POST /api/v1/knowledge/index/rebuild` 或 `rebuild-on-start` 开关
- 可选：`law_chunk` 增加 `embedding_status` / `embedded_at`

### 阶段 4：检索提质 P2（3～5 天）

- Milvus 召回扩大至 Top20
- 本地 **bge-reranker-v2-m3** 重排 → Top3
- 可选：Milvus 2.5+ BM25 + 向量 hybrid

### 阶段 5：本地 LLM 预留（2 天）

- 在 `llm_provider` 增加 Ollama 等本地端点即可
- **Embedding / Milvus 与 LLM 完全解耦**

### 阶段 6：运维

- `docker-compose`：mysql + milvus + tei(bge-m3) + app
- 健康检查：MySQL chunk 数、Milvus 连通、BGE probe
- `application-dev.yml` 全本地；`application-prod.yml` LLM 云端 + Milvus 内网

---

## 六、与现有代码对应

| 现状 | 改后 |
|------|------|
| `OpenAiEmbeddingModel` + 云端 URL | 同 API，**base-url → 本地 BGE** |
| `InMemoryEmbeddingStore` | `MilvusLawVectorStore` |
| `chunkMap` + `LexicalScorer` | **保留** |
| `LlmGateway` / `LlmProviderRegistry` | **不动** |
| `LawKnowledgeService.upsertChunks` | 仍调 `KnowledgeRagStore` |

检索链路：

```text
用户问题
  → bge-m3 query 向量
  → Milvus dense Top20
  → LexicalScorer + hybrid 加权
  → （P2）bge-reranker 重排 Top3
  → RagFacade → Prompt → 云端 LLM
```

---

## 七、风险与决策

1. **换 embedding 模型需 rebuild collection**（维度绑定）
2. **BGE 服务**：TEI（生产）vs Ollama（简单）——Java 侧均为 OpenAI 兼容
3. **lexical 短期保留 Java 实现**；数据量大再迁 Milvus BM25
4. **LangChain4j Milvus 模块版本**与 `1.17.2` 对齐，避免 SDK 冲突

---

## 八、推荐阅读顺序

1. [20 RAG切片与匹配](./20-RAG切片与匹配及优化方案.md) — P1 已落地逻辑  
2. 本文 — 架构定稿与实施路线  
3. [21 ChromaDB入门](./21-ChromaDB与Embedding入门及项目接入思路.md) — Embedding 概念（Chroma 仅学习用，生产走向 Milvus）  
4. [05 Embedding 复盘](./bugSaveReview/05-embedding-vectorize-fail-deepseek.md) — DeepSeek 无 embedding 的坑  

---

## 九、小结

- **LLM**：云端 DeepSeek/通义，后续本地 provider 即插即用。  
- **Embedding**：中文法律场景首选 **bge-m3**（1024 维），本地 TEI/Ollama 部署。  
- **向量库**：**Milvus**（Docker / Linux 裸机 / K8s 均可，非只能 Docker）。  
- **实施顺序**：先 BGE hybrid（内存向量）→ 再 Milvus 持久化 → rebuild → rerank。
