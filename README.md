# AiLegalAdvisor

[中文](README.md) | [English](README.en.md)

AI 法律顾问。基于 Spring Boot 4.1、Vue 3、MyBatis-Plus、MySQL 与 LangChain4j 的单体应用，提供登录鉴权、流式咨询、材料上传、法规知识库 RAG，以及多厂商 LLM 配置。

本项目输出仅供一般性参考，不构成正式法律意见或律师代理。

## 功能

- 注册 / 登录与 JWT 鉴权
- 流式法律咨询、会话历史
- 按需 RAG：闲聊跳过检索，法律问题在回答完成后给出参考依据并落库
- 法规知识库上传、切片与检索；本地向量服务不可用时降级为关键词检索
- 会话材料上传
- LLM 工作台：DeepSeek / 通义千问 / Moonshot / OpenAI，以及本地 OpenAI 兼容端点

## 技术栈

| 技术 | 版本 / 说明 |
|------|-------------|
| Java | 17 |
| Spring Boot | 4.1.0 |
| 前端 | Vue 3 + TypeScript + Element Plus（`frontend/`） |
| 数据库 | MySQL（`mysql-connector-j`） |
| AI | LangChain4j；本地 RAG 为 BGE-M3 + Chroma（`notebooks/rag_service/`） |

## 环境要求

- JDK 17+
- Node 22.18+ 或 24.12+
- 本地 MySQL，库名 `ai_legal_advisor`（起服务时需要；测试走 H2）
- 可选：本地 RAG 服务，默认 `http://127.0.0.1:8001`

## 快速开始

### 1. 初始化数据库

执行 `src/main/resources/db/schema.sql`。存量库按同目录 `schema_vN_*.sql` 增量升级。

### 2. 配置应用

| 文件 | 用途 |
|------|------|
| `application.yml` | 公共配置；默认激活 `dev` |
| `application-dev.yml` | 本地开发（MySQL、SQL 日志、CORS、RAG） |
| `application-test.yml` | 单元测试（H2 内存库） |

数据源可用环境变量覆盖：`DB_HOST` / `DB_PORT` / `DB_NAME` / `DB_USERNAME` / `DB_PASSWORD`。

LLM API Key 通过环境变量或管理端工作台配置，不要把真实密钥提交进仓库。

### 3. 启动

```bash
# 可选：先起 RAG，否则检索降级为关键词
# 见 notebooks/rag_service/README.md

./mvnw spring-boot:run
cd frontend && npm ci && npm run dev
```

Windows 可用 `.\mvnw.cmd`，RAG 可用 `.\notebooks\rag_service\start_rag_windows.ps1`。

- 后端：`http://localhost:8080`
- 前端：端口以 `frontend/vite.config.ts` 为准，默认 `http://localhost:5173`
- API 文档（仅 dev）：`http://localhost:8080/swagger-ui.html`

### 4. 健康检查与测试

```bash
./scripts/verify.sh
./mvnw test
python scripts/eval_live.py      # 需后端已启动，默认 smoke
```

Windows 请用 Git Bash 跑 `verify.sh`。咨询主链路的验证仪、测试集与回归集见 [docs/eval/README.md](docs/eval/README.md)。

## 项目结构

```text
AiLegalAdvisor/
├── src/main/java/com/winston/ailegaladvisor/   # 后端
├── src/main/resources/db/                      # schema
├── frontend/                                   # Vue 前端
├── notebooks/rag_service/                      # 本地 BGE + Chroma
├── scripts/verify.sh                           # 健康检查
├── scripts/eval_live.py                        # 现场咨询评测
├── docs/eval/                                  # 测试集 / 回归集 / 材料
└── docs/agile/                                 # 协作流程
```

Agent 入口见 [AGENTS.md](AGENTS.md)。协作流程见 [docs/agile/交接书.md](docs/agile/交接书.md)。

## License

本项目基于 [MIT License](LICENSE) 开源。
