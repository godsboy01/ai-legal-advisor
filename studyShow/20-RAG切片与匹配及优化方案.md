# 20 · RAG 切片与匹配规则及精准化优化方案

> 对应代码：`LawArticleChunker`、`TextChunker`、`LexicalScorer`、`KnowledgeRagStore`、`RagFacade`。  
> 关联：[16 Iter5法规RAG](./16-Iter5法规RAG.md)、[17 法律文献知识库](./17-法律文献知识库.md)。  
> **P1 已落地**（2026-07-29）：法条级切片 + 可选混合检索。

## 一、总览

当前知识库 RAG 采用：

1. **切片（P1）**：优先按「第×条」法条级切；识别不到足够条目标记时回退 **窗口切片**  
2. **匹配**：默认 **关键词 lexical**（`embedding-enabled=false`）；向量可用时 **hybrid**（α·向量 + β·关键词）

目标读者：理解条号与「片段N」区别、得分怎么来，以及 P2/P3 还可怎么升级。

---

## 二、切片规则（P1 现行）

### 2.1 调用参数

上传 / 重切时（`LawKnowledgeService` → `LawArticleChunker`）：

```text
chunkSize = max(400, app.rag.max-chunk-chars)   # 默认 800
overlap   = chunkSize / 5                         # 默认 160
```

```yaml
app:
  rag:
    enabled: true
    top-k: 3
    max-chunk-chars: 800
    embedding-enabled: false
    embedding-base-url:      # 可选，独立向量网关；空则用 app.llm
    embedding-api-key:       # 可选，独立 Key
    hybrid-vector-weight: 0.65
    hybrid-lexical-weight: 0.35
```

库表：执行 `schema_v6_law_knowledge.sql`（含条号字段）或已有库执行 `schema_v8_law_chunk_article.sql`。

### 2.2 法条策略（`LawArticleChunker`）

| 步骤 | 规则 |
|------|------|
| 识别条 | 正则 `第[… ]条`（含「之N」）；前一字符为汉字/字母数字则跳过（降低「见第一百条」误切） |
| 门槛 | 命中 ≥2 条才用法条策略，否则整文回退窗口 |
| 章节 | 条目前最近的 编 / 章 / 节 → `chapter_path` |
| 标题 | `文献名 · 章节 · 第×条`；窗口片仍为「（片段N）」 |
| 过长条 | 单条过长再按 `TextChunker` 二次切，`chunk_kind=ARTICLE_PART`，同一 `article_no` |
| 前言 | 第一条前较长正文按 WINDOW 入库 |

元数据字段：`article_no` / `chapter_path` / `chunk_kind`（`ARTICLE` \| `ARTICLE_PART` \| `WINDOW`）。

旧文献：ADMIN 可在知识库页点「重切」，或 `POST /api/v1/knowledge/documents/{id}/rechunk`。

### 2.3 窗口回退（`TextChunker`）

案例/论文等无法条结构时仍用约 800 字窗口 + 重叠 + 句末断点（与优化前一致）。

---

## 三、匹配 / 准确度判断

### 3.1 检索链路

```text
用户问题
  → KnowledgeRagStore.retrieve
      ├─ lexical 全库打分（含条号精确命中 bonus）
      ├─ embeddingReady？→ 向量候选 + hybrid 归一加权
      └─ 否则仅 lexical
  → RagFacade：相对阈值 + TopK=3 + 截断
  → Prompt + SSE citations
```

模式日志：`mode=lexical` 或 `mode=hybrid`。

### 3.2 关键词打分（`LexicalScorer`）

同前：2/3/4 字片 + 弱词降权；另：**问句包含切片 `article_no` 时 +18**。

### 3.3 混合检索（P1）

```text
final = 0.65 * vec_norm + 0.35 * lex_norm   # 权重可配
```

- 需 `embedding-enabled=true` 且探测 `embed("probe")` 成功  
- 可与聊天模型分离：配 `embedding-base-url` / `embedding-api-key`（如聊天 DeepSeek、向量 OpenAI/百炼）  
- DeepSeek 聊天网关通常无 embedding → 保持 `false`

### 3.4 「准确」含义

无向量时仍是字片加权匹配；有向量时语义召回与关键词精确词（含条号）互补。

---

## 四、后续优化（P2 / P3，未做）

| 阶段 | 做法 |
|------|------|
| **P2** | Parent-Child、查询改写、Rerank Top20→Top3 |
| **P3** | 按分类策略细化、向量持久化（现定 **Chroma**，见 [22](./22-本地BGE与Milvus接入方案.md)；Milvus 暂缓）、倒排索引 |

验收指标建议仍见原表：押金类 Hit@3、劳动误召下降、「第×条」整条可见（P1 已基本满足）。

---

## 五、代码地图

| 路径 | 职责 |
|------|------|
| `LawArticleChunker.java` | 法条优先切片 |
| `TextChunker.java` | 窗口切片（回退/过长条） |
| `LawKnowledgeService.java` | 上传 / 重切落库 |
| `LexicalScorer.java` | 关键词 + 条号 bonus |
| `KnowledgeRagStore.java` | 索引 + lexical / hybrid |
| `RagFacade.java` | TopK、阈值、进 Prompt |
| `schema_v8_law_chunk_article.sql` | 存量库加列 |

---

## 六、小结

- **P1 已落地**：法条级切片 + 条号展示 + 可选独立 Embedding 混合检索 + ADMIN 重切。  
- **下一步（可选）**：P2 Rerank / 查询改写。
