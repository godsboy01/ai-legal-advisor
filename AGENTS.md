# AGENTS.md

> 给 AI agent 的入口文件。人类请看 [README.md](README.md)。英文副本：[AGENTS.en.md](AGENTS.en.md)。
>
> 本文件只记**事实**和 **verify 拦不住的判断**。与代码冲突时以代码为准，并修正本文件。
> 能写成类型、边界、测试或脚本的约束，不要再往这里加散文。

## 这是什么

AiLegalAdvisor：Spring Boot 4.1 + Vue3 + MyBatis-Plus + MySQL + LangChain4j 单体应用。
LLM / RAG / 存储只放在 `integration.*`，业务模块只依赖门面。

改代码时先收紧边界，再靠 `verify.sh` 和测试，再对真实产物取证。本文件保持短。同一处纠正出现第二次，补检查或改边界。

## 交互协议

接到用户语句后先做意图判定：

1. **语义不足、指代不明、范围或完成标准无法唯一确定**：停止执行，向用户提问澄清。禁止自行补全关键前提。
2. **意图可判定**：先用专业术语复述一遍，至少覆盖目标、范围、约束、完成标准，再继续后续动作。

## 环境与命令

| 项 | 要求 | 注意 |
|---|---|---|
| JDK | 17+ | `verify.sh` 自动探测。Windows 用 `.\mvnw.cmd` |
| Node | 22.18+ 或 24.12+ | 前端在 `frontend/` |
| MySQL | 库名 `ai_legal_advisor` | 只在起服务时需要；测试走 H2 |
| RAG | `127.0.0.1:8001` | 未启动时后端仍可起，检索降级为关键词 |

Schema：`src/main/resources/db/schema.sql`，增量脚本同目录 `schema_vN_*.sql`。

```bash
./scripts/verify.sh              # 后端测试 + 前端类型检查 + 前端构建
./scripts/verify.sh --backend
./scripts/verify.sh --frontend
./scripts/verify.sh --fast       # 不做前端构建
python scripts/eval_live.py      # 现场咨询评测，需后端已起；默认 smoke

./mvnw spring-boot:run
cd frontend && npm run dev       # /api 代理到 :8080
```

Windows 联调顺序：RAG → 后端 → 前端。

```powershell
.\notebooks\rag_service\start_rag_windows.ps1
.\mvnw.cmd spring-boot:run
cd frontend; npm run dev
```

- Windows 上用 **Git Bash** 跑 `verify.sh`。WSL/`WindowsApps` 的 bash 会因 CRLF 失败。
- API 文档：`http://localhost:8080/swagger-ui.html`（仅 dev）
- 前端端口以 `frontend/vite.config.ts` 为准；CORS 默认来源以 `CORS_ALLOWED_ORIGINS` / `application-dev.yml` 为准
- RAG 健康检查：`http://127.0.0.1:8001/health`

## 架构边界

| 路径 | 放什么 | 允许依赖 |
|---|---|---|
| `modules/<域>/` | controller / service / mapper / entity / dto | `common.*`、`LlmGateway` / `RagFacade` / `FileStorage` |
| `integration.*` | LLM / RAG / 存储实现 | 禁止依赖 `modules.*`；业务数据经 `LlmProviderCatalog` / `LawChunkSource` 端口读取 |
| `common.*` | 统一响应、异常、限流、MDC、`SecurityUtils` | 不依赖业务模块 |
| `frontend/src/` | 页面与 API 封装 | 只打 `/api` |
| `notebooks/rag_service/` | 本地向量服务 | 默认只绑 `127.0.0.1` |

新增业务复制邻近模块的现有写法。细节见 [docs/agile/standards.md](docs/agile/standards.md)。

## 当前基线（2026-12-26）

| 项 | 状态 |
|---|---|
| 后端测试 | 以 `verify.sh` 实测为准；测试 profile 加载 `schema-h2.sql` |
| 前端类型检查 / 构建 | 0 错误可通过；chunk >500kB 警告可忽略 |
| RAG | 先起 RAG 时，后端日志应为 `backend=chroma`；全量 upsert 会拉长启动 |
| 冒烟 | 2026-12-26 本机已跑通：登录 → 流式提问 → 引用抽屉 → 上传材料。这不是每次提交的门禁 |

`verify.sh` 红了就是新问题。禁止为了变绿去关严格选项、跳过测试或改断言。

## 先读这些

| 文件 | 作用 |
|---|---|
| [docs/agile/交接书.md](docs/agile/交接书.md) | 接手说明 |
| [docs/agile/standards.md](docs/agile/standards.md) | 代码规范，改代码前必读 |
| [docs/agile/团队手册.md](docs/agile/团队手册.md) | 三角色流程 |
| [docs/agile/BOARD.md](docs/agile/BOARD.md) | 任务看板（只有 PM 写） |
| [docs/agile/ledger.md](docs/agile/ledger.md) | 范围外问题账本 |
| [docs/eval/README.md](docs/eval/README.md) | 咨询主链路验证仪、测试集、回归集 |

## 完成标准

1. `./scripts/verify.sh` 对应范围退出码为 0，且本次 `git diff` 非空。
2. 一个任务一个 commit，格式 `feat(T-0001): 一句话`。
3. 按改动追加证据；跑不了就写 `BLOCKED` 和原因，禁止写「应该可以」。

| 改动 | 最少证据 |
|---|---|
| 纯文档 | diff 即可 |
| 后端逻辑 | `verify.sh --backend` |
| 前端页面 | `verify.sh --frontend`，并在运行中的应用走完改过的流程 |
| 接口 / 鉴权 | 真实 HTTP 状态；能跑测试时以 MockMvc 为准 |
| RAG | `/health`，以及后端日志里的 `backend=` |

口头「已修复」不算完成。

## 硬规则

1. 范围外问题写入 `docs/agile/ledger.md`，禁止就地修。
2. 不要动：`target/`、`logs/`、`uploads/`、`data/`、`frontend/dist`、`frontend/node_modules`。
3. 改表结构必须同时更新 `schema.sql` 和一个新的 `schema_vN_*.sql`。
4. 新配置项必须有默认值，并能被环境变量覆盖。
5. 多步改动拆成可验证小步，每步先跑对应检查。

## 禁止的写法

| 写法 | 改用 |
|---|---|
| 为了让检查变绿而放宽检查 | 修代码；规则真错了就单开变更并说明 |
| 业务模块直接调厂商 SDK，或自己拼 HTTP JSON | 只注入 `LlmGateway` / `RagFacade` / `FileStorage` |
| 同类内部调用带 `@Transactional` 的方法 | 事务方法放在独立 bean 的 public 方法上 |
| 知识库写操作或用户管理只做登录校验 | `SecurityUtils.requireAdmin()` |
