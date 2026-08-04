# 18 · 工作同步：法律知识库与 RAG（2026-08-04）

> 对应提交：`61d5de9`（及后续文档同步提交）。  
> 详细能力见 [16 Iter5法规RAG](./16-Iter5法规RAG.md)、[17 法律文献知识库](./17-法律文献知识库.md)。

## 一、总览

本日把 **Iter-5 法规引用** 从「内置示例 JSON」演进为 **可管理的法律文献知识库**：分类上传 → 抽文本切片 → 入库索引 → 对话引用。并处理 DeepSeek 无向量、关键词误召回等问题，最终 **剔除内置示例语料**，检索仅依赖用户上传文献。

## 二、功能落地清单

| 项 | 说明 |
|----|------|
| 表结构 | `schema_v6_law_knowledge.sql`：`law_document` / `law_chunk` |
| 管理 API | 分类、列表、详情（含切片）、上传、删除 |
| 格式 | `pdf` / `docx` / `doc` / `txt` / `md`（PDFBox + Apache POI） |
| 前端 | `/law-library`；Chat 侧栏「法律文献」 |
| 对话链路 | `RagFacade` → Prompt 检索块 + SSE `citations` + 气泡「参考依据」 |
| 向量策略 | 默认 `app.rag.embedding-enabled=false`；有兼容 embedding 时可开 |
| 语料策略 | **已删除** `labor-law-samples.json`；无内置演示切片 |

## 三、本地必做

```bash
mysql -u root -p ai_legal_advisor < src/main/resources/db/schema_v6_law_knowledge.sql
```

重启后端 → 上传文献 → 再提问验证引用。

## 四、配置要点

```yaml
app:
  rag:
    enabled: true
    top-k: 3
    max-chunk-chars: 800
    embedding-enabled: false   # DeepSeek 建议保持 false
    embedding-model: text-embedding-3-small
```

## 五、当日踩坑（详见 Bug 复盘）

| Bug | 现象 | 文档 |
|-----|------|------|
| 05 | 上传成功但日志刷「切片向量化失败」 | [05](./bugSaveReview/05-embedding-vectorize-fail-deepseek.md) |
| 06 | 问租房押金却引用劳动合同示例 | [06](./bugSaveReview/06-rag-lexical-false-hit.md) |

## 六、验收口径

1. 法律文献页可上传 Word/PDF，详情可见切片  
2. 对话命中时出现 `doc-{id}#{chunkIndex}`，来源为上传分类/文件名  
3. 未上传文献时，不应再出现「示例摘要」类内置引用  
4. DeepSeek 下启动日志应为关键词模式，无向量失败刷屏  

## 七、明确未做 / 下一步可选

- Iter-4.1：会话材料抽文本进 Prompt  
- 管理员角色与知识库权限隔离  
- 真正可用的向量服务（换 OpenAI 兼容 embedding）  
- Milvus / PGVector 持久化向量库  
- URL/粘贴文本一键入库  
