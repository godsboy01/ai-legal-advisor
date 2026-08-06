# 16 · Iter-5 法规 RAG

> 对应 [05 系统迭代计划](./05系统迭代计划.md) Iter-5。  
> **更新**：内置示例语料已剔除，检索仅依赖 [17 法律文献知识库](./17-法律文献知识库.md) 上传切片。

## 一、当前能力

| 项 | 落地 |
|----|------|
| 检索来源 | 仅用户上传 `law_chunk`（`KnowledgeRagStore`） |
| 关键词 / 向量 | 知识库内 lexical；可选 embedding（`app.rag.embedding-enabled`） |
| 门面 | `RagFacade`：开关、TopK、截断、相关性过滤 |
| 进 Prompt | `SessionPromptAssembler` 注入本轮 system 检索块 |
| SSE | `event:citations`；`done` 也可带 citations |
| 前端 | 助手气泡下「参考依据」 |

## 二、链路

```text
用户问题
  → RagFacade.retrieve（知识库）
  → citations → event:citations
  → Prompt（system 检索块 + 历史）
  → LLM 流式 delta
  → event:done（含 citations 摘要）
  → ChatView 展示参考依据
```

无上传文献时：不注入参考依据（模型仍可一般性回答）。

## 三、配置

```yaml
app:
  rag:
    enabled: true
    top-k: 3
    max-chunk-chars: 800
    embedding-enabled: false
    embedding-model: ${RAG_EMBEDDING_MODEL:text-embedding-3-small}
```

关闭：`app.rag.enabled=false`。

## 四、关键文件

| 路径 | 说明 |
|------|------|
| `integration/rag/RagFacade.java` | 门面 |
| `integration/rag/KnowledgeRagStore.java` | 上传文献索引 |
| `modules/chat/support/SessionPromptAssembler.java` | 拼检索上下文 |
| `modules/chat/service/ChatService.java` | 流式前检索并发 citations |
| `frontend/src/api/chat.ts` / `ChatView.vue` | 引用展示 |

## 五、验收

- 已上传租房/押金相关文献后提问：出现 `doc-…#…` 参考依据  
- 未上传任何文献：无「参考依据」或为空  
- `enabled=false`：行为回到无 RAG  

## 六、说明

- 历史上曾使用 `labor-law-samples.json` 内置演示语料，已删除  
- 切片与匹配细则、精准化路线：见 [20](./20-RAG切片与匹配及优化方案.md)  
- 上传合同进 Prompt（Iter-4.1）、Milvus 等仍见迭代计划  
