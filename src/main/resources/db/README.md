# 数据库脚本说明

| 文件 | 用途 |
|------|------|
| **`schema.sql`** | **新环境全量建库建表**（推荐；已汇总至当前最新结构） |
| `schema_v2_auth.sql` | 存量：`sys_user` 补 status/role |
| `schema_v3_chat.sql` | 存量：会话 / 消息表 |
| `schema_v4_oplog.sql` | 存量：操作日志表 |
| `schema_v5_file.sql` | 存量：用户材料表 |
| `schema_v6_law_knowledge.sql` | 存量：法律文献 + 切片（含条号列） |
| `schema_v7_llm_provider.sql` | 存量：LLM 厂商配置 |
| `schema_v8_law_chunk_article.sql` | 存量：旧 `law_chunk` 补 article_no 等列 |

## 新环境

```bash
mysql -uroot -p < src/main/resources/db/schema.sql
```

## 存量升级

按缺什么补什么，顺序执行对应 `schema_v*.sql`；已含最新列的库无需再跑 v8。
