# AGENTS.en.md

> English copy of [AGENTS.md](AGENTS.md). If the two files disagree, the Chinese `AGENTS.md` wins.
> Record **facts** and **judgments that verify cannot yet enforce**. If this file conflicts with code, trust the code and fix the docs.
> Do not add prose for a constraint that can be a type, boundary, test, or script.

## What this is

AiLegalAdvisor: a Spring Boot 4.1 + Vue 3 + MyBatis-Plus + MySQL + LangChain4j monolith.
LLM / RAG / storage live only in `integration.*`. Business modules depend on facades.

When changing code: tighten boundaries first, then `verify.sh` and tests, then collect evidence from the real artifact. Keep this file short. If the same correction appears twice, add a check or change a boundary.

## Interaction protocol

After receiving a user utterance, decide intent first:

1. **Under-specified, ambiguous reference, or non-unique scope / done criteria**: stop and ask the user. Do not invent key premises.
2. **Intent is decidable**: restate it in professional terms first, covering at least goal, scope, constraints, and done criteria, then continue.

## Environment and commands

| Item | Requirement | Notes |
|---|---|---|
| JDK | 17+ | `verify.sh` auto-detects it. On Windows use `.\mvnw.cmd` |
| Node | 22.18+ or 24.12+ | Frontend is in `frontend/` |
| MySQL | DB `ai_legal_advisor` | Needed only to run the app; tests use H2 |
| RAG | `127.0.0.1:8001` | Backend still starts if RAG is down; retrieval falls back to keywords |

Schema: `src/main/resources/db/schema.sql`. Incremental scripts in the same directory: `schema_vN_*.sql`.

```bash
./scripts/verify.sh              # backend tests + frontend type-check + frontend build
./scripts/verify.sh --backend
./scripts/verify.sh --frontend
./scripts/verify.sh --fast       # skip frontend build
python scripts/eval_live.py      # live consult eval; backend must be up; smoke by default

./mvnw spring-boot:run
cd frontend && npm run dev       # `/api` proxies to :8080
```

Windows full-stack order: RAG → backend → frontend.

```powershell
.\notebooks\rag_service\start_rag_windows.ps1
.\mvnw.cmd spring-boot:run
cd frontend; npm run dev
```

- On Windows, run `verify.sh` with **Git Bash**. WSL / `WindowsApps` bash fails on CRLF.
- API docs: `http://localhost:8080/swagger-ui.html` (dev only)
- Frontend port comes from `frontend/vite.config.ts`. Default CORS origins come from `CORS_ALLOWED_ORIGINS` / `application-dev.yml`
- RAG health: `http://127.0.0.1:8001/health`

## Architecture boundaries

| Path | What lives here | Allowed dependencies |
|---|---|---|
| `modules/<domain>/` | controller / service / mapper / entity / dto | `common.*`, `LlmGateway` / `RagFacade` / `FileStorage` |
| `integration.*` | LLM / RAG / storage implementations | Must not depend on `modules.*`; read business data through `LlmProviderCatalog` / `LawChunkSource` |
| `common.*` | Unified response, exceptions, rate limit, MDC, `SecurityUtils` | Must not depend on business modules |
| `frontend/src/` | Pages and API wrappers | Calls `/api` only |
| `notebooks/rag_service/` | Local vector service | Bind `127.0.0.1` by default |

Copy the neighboring module’s existing style for new work. Details: [docs/agile/standards.md](docs/agile/standards.md).

## Current baseline (2026-12-26)

| Item | Status |
|---|---|
| Backend tests | Trust the latest `verify.sh` run. The test profile loads `schema-h2.sql` |
| Frontend type-check / build | Pass with 0 errors; chunk >500kB warning can be ignored |
| RAG | If RAG starts first, backend logs should show `backend=chroma`; full upsert lengthens startup |
| Smoke | Passed locally on 2026-12-26: login → streaming question → citation drawer → file upload. This is not a per-commit gate |

A red `verify.sh` is a new problem. Do not weaken strict options, skip tests, or change assertions to make it green.

## Read these first

| File | Role |
|---|---|
| [docs/agile/交接书.md](docs/agile/交接书.md) | Handoff notes |
| [docs/agile/standards.md](docs/agile/standards.md) | Coding standards; read before changing code |
| [docs/agile/团队手册.md](docs/agile/团队手册.md) | Three-role workflow |
| [docs/agile/BOARD.md](docs/agile/BOARD.md) | Task board (PM writes this) |
| [docs/agile/ledger.md](docs/agile/ledger.md) | Out-of-scope ledger |
| [docs/eval/README.md](docs/eval/README.md) | Consult-path harness, test set, regression set |

## Done criteria

1. Matching `./scripts/verify.sh` scope exits 0, and this change has a non-empty `git diff`.
2. One task, one commit: `feat(T-0001): one sentence`.
3. Add evidence by change type. If you cannot run a check, write `BLOCKED` and why. Do not write “should work.”

| Change | Minimum evidence |
|---|---|
| Docs only | Diff is enough |
| Backend logic | `verify.sh --backend` |
| Frontend page | `verify.sh --frontend`, and walk the changed flow in the running app |
| API / auth | Real HTTP status; prefer MockMvc when tests exist |
| RAG | `/health`, plus `backend=` in backend logs |

A verbal “fixed” does not count as done.

## Hard rules

1. Out-of-scope findings go to `docs/agile/ledger.md`. Do not fix them in place.
2. Do not touch `target/`, `logs/`, `uploads/`, `data/`, `frontend/dist`, `frontend/node_modules`.
3. Schema changes must update both `schema.sql` and a new `schema_vN_*.sql`.
4. New config needs a default and an environment-variable override.
5. Split multi-step work into verifiable units and run the matching check after each step.

## Banned patterns

| Pattern | Do this instead |
|---|---|
| Weakening checks just to make them green | Fix the code; if the rule is wrong, change it in its own commit and say why |
| Business modules calling a vendor SDK or assembling HTTP JSON | Inject only `LlmGateway` / `RagFacade` / `FileStorage` |
| Same-class call to a `@Transactional` method | Put transactional methods on a public method of a separate bean |
| Knowledge-base writes or user management that only check login | `SecurityUtils.requireAdmin()` |
