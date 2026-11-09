# 22 · 本地 BGE + Chroma 接入方案与 RAG 技术栈选型

> 整理日期：2026-08-21；**方向修订：2026-09-03**  
> 关联：[20 RAG切片与匹配](./20-RAG切片与匹配及优化方案.md)、[21 ChromaDB入门](./21-ChromaDB与Embedding入门及项目接入思路.md)、[19 LLM工作台](./19-LLM工作台多厂商.md)

## 一、目标架构（已定方向 · 2026-09-03）

**定稿：本地 BGE Embedding + 本机已有 Chroma；不上 Milvus（规模不够时再议）。**

```text
云端：LLM 对话（DeepSeek / 通义等，LlmProviderRegistry + OpenAI 兼容）
本地：BGE Embedding → Chroma 向量库 → MySQL 存切片正文与元数据
检索：LexicalScorer（关键词）+ Chroma 向量 → hybrid（KnowledgeRagStore 已有逻辑）
```

| 层级 | 选型 | 说明 |
|------|------|------|
| LLM | 云端为主，后续支持本地 | 已有 `LlmGateway` / `llm_provider` |
| Embedding | **本地 BGE（推荐 bge-m3 / 入门可用 bge-small-zh）** | 数据不出域；Mac 已有 Conda `ailegal-rag` |
| 向量库 | **Chroma（本机已有）** | 复用 `notebooks/data/chroma_learn` 练习经验；持久化目录独立于业务 |
| 正文与元数据 | MySQL `law_chunk` | 不变 |
| ~~Milvus~~ | **暂缓** | 文献量大、要集群时再评估 |

本机已具备：

- Miniconda 环境 `ailegal-rag`（chromadb 1.5.9）
- 练习库路径：`notebooks/data/chroma_learn/`（当前练习模型为 MiniLM，接入业务时改为 BGE）
- 一键脚本：`notebooks/setup_chroma_mac.py`

---

## 二、市面主流 RAG 技术栈（速览）

### 2.1 五层结构

```text
① 业务应用      Spring Boot / FastAPI
② 编排框架      LangChain4j / Spring AI / LangChain
③ Embedding     云端 API 或 本地 BGE / Ollama / TEI
④ 向量数据库    Chroma / Milvus / Qdrant / pgvector
⑤ 正文存储      MySQL / PostgreSQL + 切片表
```

### 2.2 Java 编排层

| 框架 | 地位 |
|------|------|
| **LangChain4j** | 本项目已用；RAG、OpenAI 兼容 Embedding |
| **自研薄封装** | `KnowledgeRagStore` 即 hybrid + 落库 |

### 2.3 向量库选型（本项目）

| 产品 | 本项目态度 |
|------|------------|
| **Chroma** | **当前选用**：本机已装、学习成本低、单机演示足够 |
| Milvus | 大规模 / 多实例时再上 |
| Qdrant / pgvector | 备选，非当前重点 |

---

## 三、中文 Embedding 模型选型

### 3.1 结论（法律 RAG）

| 场景 | 推荐 |
|------|------|
| **本机首选** | **`BAAI/bge-m3`**（效果好，M4 + 16GB 可跑） |
| 资源紧 / 先打通 | `bge-small-zh-v1.5`（快，够联调） |
| 仅 Notebook 练习 | `all-MiniLM-L6-v2`（已下载，**不推荐进业务中文库**） |

### 3.2 为何法律场景优先 BGE（非 MiniLM）

| 能力 | 价值 |
|------|------|
| 中文检索强 | 法条语义召回 |
| bge-m3 支持长文 | 长条不易截断 |
| 可本地 | 符合 embedding 不出域 |

### 3.3 推荐配置草案（Chroma 路线）

```yaml
app:
  rag:
    embedding-enabled: true
    embedding-model: bge-m3          # 或 bge-small-zh-v1.5
    embedding-dimension: 1024        # small-zh 为 512，需与 Collection 一致
    # 方案甲：Python 侧 Chroma + BGE，Java 只调 HTTP 检索 API
    chroma-base-url: http://127.0.0.1:8001
    # 方案乙：Java 仍用 OpenAI 兼容 Embedding，向量仍写 InMemory / 日后写 Chroma
    embedding-base-url: http://127.0.0.1:8081/v1
    embedding-api-key: local
    hybrid-vector-weight: 0.65
    hybrid-lexical-weight: 0.35
    vector-store: chroma             # 替代原 milvus 草案
```

---

## 四、Chroma 怎么接 Java（推荐路径）

对 Java 而言，最省事是：**Python 小服务托管 BGE + Chroma**，Spring Boot 只 HTTP 调检索/写入。

```text
LawKnowledgeService 切片落 MySQL
  → POST /internal/rag/upsert   {chunkId, content, metadata}
  → Python：BGE embed → Chroma add

Chat 检索
  → POST /internal/rag/query    {query, topK}
  → Python：BGE embed → Chroma query → 返回 chunkId 列表
  → KnowledgeRagStore 用 chunkId 取 MySQL 正文 + LexicalScorer hybrid
```

| 方式 | 说明 |
|------|------|
| **推荐** | FastAPI / Flask 包一层 Chroma HTTP（与现有 Conda 环境同机） |
| 备选 | Java 调 OpenAI 兼容本地 Embedding，向量仍先放 `InMemoryEmbeddingStore`；Chroma 仅作旁路实验 |
| 不推荐现阶段 | 强上 Milvus / 重写一半 KnowledgeRagStore |

Chroma 也可 `chroma run --path ...` 起 HTTP；Embedding 仍建议在 Python 侧用 `SentenceTransformer(bge-*)` 算好再写入，维度与 Collection 绑定。

---

## 五、后续改进步骤（修订版 · 无 Milvus）

```text
阶段 0  本机：Conda + bge-m3 + chroma_law/law_chunks          ✅
阶段 1  Python：notebooks/rag_service（upsert/query/delete） ✅
阶段 2  Java：KnowledgeRagStore → Chroma HTTP + hybrid       ✅
阶段 3  上传/重切/删除自动同步（已随 2 接入）；ADMIN rebuild 可增强
阶段 4  （可选）bge-reranker Top20→Top3
阶段 5  （可选）本地 LLM；规模不够再评估 Milvus
```

### 本地联调

```bash
# 终端 1：向量服务
conda activate ailegal-rag
cd notebooks/rag_service && export HF_ENDPOINT=https://hf-mirror.com
uvicorn main:app --host 127.0.0.1 --port 8001

# 终端 2：Spring Boot（dev 默认 embedding-enabled=true + vector-store=chroma）
# 日志应出现 mode=hybrid/chroma
```

---

## 六、与现有代码对应

| 现状 | 改后 |
|------|------|
| `InMemoryEmbeddingStore` | Chroma（经 Python HTTP 或日后客户端） |
| `OpenAiEmbeddingModel` + 云端 | 可改为本地 BGE HTTP，或完全交给 Python 服务 |
| `chunkMap` + `LexicalScorer` | **保留** |
| `LlmGateway` | **不动** |
| Notebook MiniLM 练习 | **保留作学习**；业务用 BGE Collection |

检索链路：

```text
用户问题
  → BGE query 向量
  → Chroma TopK
  → LexicalScorer + hybrid
  → （可选）rerank Top3
  → RagFacade → Prompt → 云端 LLM
```

---

## 七、风险与决策

1. **换 embedding 模型需新建 Collection 并全量重切/重建索引**
2. Chroma 单机够演示/内测；千万级切片再考虑 Milvus
3. Java 与 Python 进程要同时起；开发期可用 docker-compose 或两个终端
4. 原文档中的 Milvus / TEI 方案仍可作远期参考，**当前不实施**

---

## 八、推荐阅读顺序

1. [21 ChromaDB入门](./21-ChromaDB与Embedding入门及项目接入思路.md) — 你已跑通的概念与本机环境  
2. 本文 — **BGE + Chroma 定稿**  
3. [20 RAG切片与匹配](./20-RAG切片与匹配及优化方案.md) — P1 已落地逻辑  
4. [05 Embedding 复盘](./bugSaveReview/05-embedding-vectorize-fail-deepseek.md)

---

## 九、小结

- **LLM**：云端 DeepSeek/通义。  
- **Embedding**：本地 **BGE**（业务勿继续用 MiniLM）。  
- **向量库**：本机 **Chroma**（已有 Conda/练习环境）；**不上 Milvus**。  
- **实施顺序**：BGE 业务 Collection → Python 检索服务 → Java hybrid 对接 → 同步/rebuild → 可选 rerank。
