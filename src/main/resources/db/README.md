# 数据库脚本说明

| 文件 | 用途 |
|------|------|
| **`schema.sql`** | **新环境全量建库建表**（推荐；已汇总至当前最新结构） |
| `schema_v8_law_chunk_article.sql` | 存量：旧 `law_chunk` 补 `article_no` / `chapter_path` / `chunk_kind` |

## 新环境

```bash
mysql -uroot -p < src/main/resources/db/schema.sql
```

## 存量升级

若库中已有 `law_chunk` 但缺少法条元数据列，执行：

```bash
mysql -uroot -p ai_legal_advisor < src/main/resources/db/schema_v8_law_chunk_article.sql
```

已含最新列的库无需再跑 v8。
