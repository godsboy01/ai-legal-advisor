# AiLegalAdvisor

[中文](README.md) | [English](README.en.md)

AiLegalAdvisor is a monolithic AI legal assistant built with Spring Boot 4.1, Vue 3, MyBatis-Plus, MySQL, and LangChain4j. It provides authentication, streaming legal consultation, file upload, statute RAG, and multi-vendor LLM configuration.

Answers are for general reference only. They are not formal legal advice or attorney representation.

## Features

- Registration, login, and JWT authentication
- Streaming legal consultation with session history
- On-demand RAG: skip retrieval for chitchat; attach citations after a legal answer and persist them
- Statute knowledge base upload, chunking, and retrieval; falls back to keyword search if the local vector service is down
- Session file upload
- LLM workbench for DeepSeek, Qwen, Moonshot, OpenAI, and local OpenAI-compatible endpoints

## Stack

| Item | Version / notes |
|------|-----------------|
| Java | 17 |
| Spring Boot | 4.1.0 |
| Frontend | Vue 3 + TypeScript + Element Plus (`frontend/`) |
| Database | MySQL (`mysql-connector-j`) |
| AI | LangChain4j; local RAG uses BGE-M3 + Chroma (`notebooks/rag_service/`) |

## Requirements

- JDK 17+
- Node 22.18+ or 24.12+
- Local MySQL database `ai_legal_advisor` (needed to run the app; tests use H2)
- Optional: local RAG service at `http://127.0.0.1:8001`

## Quick start

### 1. Initialize the database

Run `src/main/resources/db/schema.sql`. For existing databases, apply incremental `schema_vN_*.sql` scripts in the same directory.

### 2. Configure the application

| File | Purpose |
|------|---------|
| `application.yml` | Shared config; `dev` is active by default |
| `application-dev.yml` | Local development (MySQL, SQL logs, CORS, RAG) |
| `application-test.yml` | Unit tests (H2 in-memory database) |

Override the datasource with `DB_HOST` / `DB_PORT` / `DB_NAME` / `DB_USERNAME` / `DB_PASSWORD`.

Set LLM API keys through environment variables or the admin workbench. Do not commit real secrets.

### 3. Start

```bash
# Optional: start RAG first; otherwise retrieval falls back to keywords
# See notebooks/rag_service/README.md

./mvnw spring-boot:run
cd frontend && npm ci && npm run dev
```

On Windows, use `.\mvnw.cmd`. Start RAG with `.\notebooks\rag_service\start_rag_windows.ps1`.

- Backend: `http://localhost:8080`
- Frontend: port comes from `frontend/vite.config.ts`, default `http://localhost:5173`
- API docs (dev only): `http://localhost:8080/swagger-ui.html`

### 4. Health check and tests

```bash
./scripts/verify.sh
./mvnw test
```

On Windows, run `verify.sh` with Git Bash.

## Project layout

```text
AiLegalAdvisor/
├── src/main/java/com/winston/ailegaladvisor/   # backend
├── src/main/resources/db/                      # schema
├── frontend/                                   # Vue frontend
├── notebooks/rag_service/                      # local BGE + Chroma
├── scripts/verify.sh                           # health check
└── docs/agile/                                 # collaboration process
```

Agent entry: [AGENTS.en.md](AGENTS.en.md). Collaboration notes: [docs/agile/交接书.md](docs/agile/交接书.md).

## License

This project is licensed under the [MIT License](LICENSE).
