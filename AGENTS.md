# AGENTS.md

> 给 AI agent 的入口文件。人类请看 [README.md](README.md)。
>
> 本文件记录**事实**，不写愿景。与代码冲突时以代码为准，并顺手修正本文件。

## 这是什么

AiLegalAdvisor —— AI 法律顾问。Spring Boot 4.1 + Vue3 + MyBatis-Plus + MySQL + LangChain4j 的单体应用。
AI 能力（LLM / RAG / 存储）全部隔离在 `integration.*`，业务模块只依赖门面接口。

## 环境

| 项 | 要求 | 注意 |
|---|---|---|
| JDK | 17+ | **本机默认 `java` 是 11，直接跑 `./mvnw` 会报 `JAVA_HOME is not defined correctly`**。`verify.sh` 已自动探测，别手动 export |
| Node | 22.18+ 或 24.12+ | 前端 `frontend/` |
| MySQL | 本地，库名 `ai_legal_advisor` | 只在 `spring-boot:run` 时需要；跑测试不需要（走 H2） |

## 命令（唯一权威版本）

```bash
./scripts/verify.sh              # 健康检查：后端测试 + 前端类型检查 + 前端构建
./scripts/verify.sh --backend    # 只跑后端（约 3 秒）
./scripts/verify.sh --frontend   # 只跑前端（约 5 秒）
./scripts/verify.sh --fast       # 后端测试 + 前端类型检查，不做构建

./mvnw spring-boot:run           # 启动后端（需 MySQL，先执行 db/schema.sql）
cd frontend && npm run dev       # 启动前端（/api 代理到 :8080）
```

API 文档：`http://localhost:8080/swagger-ui.html`（仅 dev 开启）

## 当前基线状态（2026-11-19 实测）

| 项 | 状态 |
|---|---|
| 后端 | 3 个测试全绿 |
| 前端类型检查 | ✅ 0 错误（T-0000 已修掉 14 个 TS2532） |
| 前端构建 | ✅ 可通过（有 chunk >500kB 警告，忽略） |
| 启动测试噪音 | `AiLegalAdvisorApplicationTests` 在 H2 里没有 `law_chunk` 表，日志有 WARN，属预期 |

> **`./scripts/verify.sh` 现在是全绿的。** 如果它红了，那是新引入的问题，不要习惯性忽略——这个红灯曾经因为「反正就那 14 个错」而失去意义过。

## 规范与流程

| 文件 | 作用 |
|---|---|
| [docs/agile/交接书.md](docs/agile/交接书.md) | **新接手先读这个**：这套流程为什么这么设计、当前状态、换设备的开工步骤 |
| [docs/agile/standards.md](docs/agile/standards.md) | 代码规范（从既有代码反推），**改代码前必读** |
| [docs/agile/团队手册.md](docs/agile/团队手册.md) | 三角色协作流程、角色卡、任务书模板 |
| [docs/agile/BOARD.md](docs/agile/BOARD.md) | 任务看板（只有 PM 写） |
| [docs/agile/ledger.md](docs/agile/ledger.md) | 挂起账本 |

## 硬规则（对任何 agent 都适用）

1. **「做完了」只认两个信号**：`./scripts/verify.sh` 退出码为 0，且 `git diff` 非空。
2. **一个任务一个 commit**，diff 只包含本任务内容；格式 `feat(T-0001): 一句话`。
3. **发现任务范围外的问题，写进 `docs/agile/ledger.md`，就地修是大忌**。
4. **不要动**：`target/`、`logs/`、`uploads/`、`data/`、`frontend/dist`、`frontend/node_modules`。
5. 改数据库结构必须同时更新 `db/schema.sql` **和**一个 `db/schema_vN_*.sql` 增量脚本。
6. 新配置项必须有合理默认值，并能被环境变量覆盖（见 `application.yml` 的写法）。

## 目录速查

```text
src/main/java/com/winston/ailegaladvisor/
  common/       统一响应、异常、限流、MDC
  config/       Security、CORS、线程池、TraceId
  security/     JWT
  integration/  llm（多厂商）/ rag（检索）/ storage（文件）
  modules/      auth / chat / file / knowledge / llmconfig / oplog / user
frontend/src/   api / components / router / stores / utils / views
docs/agile/     敏捷协作产物
studyShow/      迭代学习笔记与 bug 复盘（22 篇，很有价值）
scripts/        verify.sh
```
