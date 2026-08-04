# 05 · 切片向量化失败（DeepSeek 无 Embedding）

## 一、总览

### 1.1 现象

法律文献上传与切片入库成功（MyBatis `Updates: 1` 正常），但日志大量出现：

```text
切片向量化失败 chunkId=1:
切片向量化失败 chunkId=2:
...
```

`getMessage()` 常为空，看起来像「文献失败」，实际是 **embedding 调用失败**。

### 1.2 影响范围

| 项 | 说明 |
|----|------|
| 端 | 知识库上传 / 启动加载索引 |
| 模块 | `KnowledgeRagStore` |
| 严重度 | 中（入库仍成功；向量未建成；日志刷屏干扰判断） |

### 1.3 一句话结论

DeepSeek 等聊天网关通常 **不提供** OpenAI 风格 embedding；不能仅因「有 API Key」就判定向量可用。应探测失败后降级关键词，或默认关闭 `embedding-enabled`。

---

## 二、复现

1. 配置 DeepSeek `api-key` + chat model  
2. `app.rag.embedding-model=text-embedding-3-small`  
3. 上传民法典等文献  
4. 观察 DEBUG：每条切片一次「向量化失败」

---

## 三、定位

| 步骤 | 动作 | 结果 |
|------|------|------|
| 1 | 看 SQL 日志 | `law_document` / `law_chunk` 插入成功 |
| 2 | 看失败位置 | `KnowledgeRagStore.addEmbedding` |
| 3 | 对比内置索引 | `EmbeddingLawIndex` 启动时 embed 失败会整库降级；知识库旧逻辑把 builder 成功当成 ready |
| 4 | 根因 | `embeddingReady=true` 后对每条切片 `embed()`，厂商不支持 → 逐条 catch |

---

## 四、修复

1. 增加配置 `app.rag.embedding-enabled`（默认 **false**，适配 DeepSeek）  
2. 若开启：启动时 **probe 一次** `embed("probe")`，失败则整库 `embeddingReady=false`  
3. 运行期首次失败：关闭向量并 **只打一条 WARN**，避免刷屏  
4. 检索自动走 `LexicalScorer` 关键词，对话引用仍可用  

关键代码：

- `RagProperties.embeddingEnabled`  
- `KnowledgeRagStore.initEmbeddingModel` / `addEmbedding`  
- `application.yml`：`embedding-enabled: ${RAG_EMBEDDING_ENABLED:false}`  

---

## 五、验证

- 重启后日志：`知识库向量已关闭 ... 使用关键词检索`（或一次探测失败 WARN）  
- 上传文献不再刷几十条 DEBUG  
- 对话仍可出现知识库「参考依据」  

若换 OpenAI 等支持 embedding 的服务：设 `embedding-enabled=true` 并配置正确 `embedding-model`。

---

## 六、复盘

| 项 | 内容 |
|----|------|
| 根因 | 聊天 API ≠ embedding API；ready 判定过早 |
| 易再犯 | 新接国产模型默认打开向量 |
| 预防 | 默认关向量；开启必须探测；失败快速降级 |

## 七、关联

- [17 法律文献知识库](../17-法律文献知识库.md)  
- [18 工作同步](../18-工作同步-知识库与RAG.md)  
