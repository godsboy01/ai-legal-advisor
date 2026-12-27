# 数据库脚本说明

| 文件 | 用途 |
|------|------|
| **`schema.sql`** | **新环境全量建库建表**（推荐；已汇总至当前最新结构） |
| `schema_v8_law_chunk_article.sql` | 存量：旧 `law_chunk` 补 `article_no` / `chapter_path` / `chunk_kind` |
| `schema_v9_chat_message_citations.sql` | 存量：`chat_message` 补 `citations_json`，用于历史还原参考依据 |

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

若 `chat_message` 还没有 `citations_json`（历史会话无法还原参考依据），执行：

```bash
mysql -uroot -p ai_legal_advisor < src/main/resources/db/schema_v9_chat_message_citations.sql
```

未执行时读写 `chat_message` 会因缺列失败，启动日志会打出 SQL 异常，不能静默丢掉引用。

## 设置管理员

知识库的上传 / 重切 / 删除、LLM 工作台、人员管理（`/api/users`）要求 `ADMIN` 角色。注册用户默认是 `USER`，
需要手工提权：

````
```sql
UPDATE sys_user SET role = 'ADMIN' WHERE username = '你的账号';
```
````

刷新页面（或重新登录）后生效 —— 前端 profile 来自 `/api/v1/auth/me`。
