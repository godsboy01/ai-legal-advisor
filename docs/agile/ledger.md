# 挂起账本

> 开发 / 验证过程中发现的、**不属于当前任务**的问题。
> **禁止就地修**。就地修会污染 diff，导致「这次到底改了什么」说不清，出事也没法单独回滚。
>
> 写入者：开发、验证。读取者：PM（每次拆新任务前扫一遍）。
> P0 / P1 优先排期，P2 攒够一批再一起做。

| ID | 发现于 | 严重度 | 描述 | 位置 | 状态 |
|---|---|---|---|---|---|
| DW-001 | 初始化 | P1 | `README.md` 仍写着「当前仓库为项目骨架，业务功能仍在建设中」，与实际的 Iter-5 + RAG P1 严重不符 | `README.md:5` | 已关闭(2026-12-26, README 已按现状改写) |
| DW-002 | 初始化 | P2 | `AiLegalAdvisorApplicationTests` 在 H2 下未加载 schema，启动日志刷 `law_chunk` 表不存在的 WARN | `src/test/java/.../AiLegalAdvisorApplicationTests.java` | 已关闭(2026-12-26, 测试 profile 加载 `schema-h2.sql`) |
| DW-003 | 初始化 | P2 | `ChatView.vue` 1267 行，会话/SSE/材料/引用/模型切换全在一个文件，后续加功能成本递增 | `frontend/src/views/ChatView.vue` | 已关闭(2026-12-26, 抽出 `useChatPage` / `ChatSidebar` / `CitationDrawer`) |
| DW-004 | standards v1.0 | P1 | 知识库上传/删除/重切只要登录即可，无 ADMIN 校验；全站共享数据任何人可删 | `modules/knowledge/controller/LawKnowledgeController.java:70,86-88` | 已关闭(T-0003, commit `feat(T-0003)`) |
| DW-005 | standards v1.0 | P1 | `ChatService.sendMessage` 一次请求写 `chat_message` + `chat_session` 未加事务，中途失败留中间态 | `modules/chat/service/ChatService.java:123-150` | 已关闭(T-0004, commit `feat(T-0004)`) |
| DW-006 | standards v1.0 | P2 | 集成层反向依赖业务实体：`integration.llm` / `integration.rag` import `modules.*.entity`、`mapper`，与「集成层可复用」自述矛盾 | `integration/llm/LlmProviderRegistry.java:8-9`、`integration/rag/KnowledgeRagStore.java:6-7` | 已关闭(2026-12-26, `LlmProviderCatalog` / `LawChunkSource` 端口) |
| DW-007 | standards v1.0 | P2 | `AuthController.me` 用 `@AuthenticationPrincipal`，其余 controller 统一走 `SecurityUtils.requireLoginUser()` | `modules/auth/controller/AuthController.java:56` | 已关闭(2026-12-26, `me` 改为 `requireLoginUser()`) |
| DW-008 | T-0003 | P2 | 项目无 web 层测试，鉴权类 DoD 只能靠 `grep` 证据，无法真实验证 403 响应（需引入 `spring-security-test` + MockMvc） | `src/test/` | 已关闭(2026-12-26, `LawKnowledgeAuthTests` 覆盖知识库删除 401/403/200) |
| DW-009 | T-0004 | P2 | 删除会话跨 service 无事务：Controller 先删 `chat_message`/`chat_session` 再解绑 `user_file`，任一步失败留不一致（T-0004 只覆盖 chat 两张表）。**注意不可把 `unbindSession` 移入 `ChatService`**：`FileService` 已依赖 `ChatService`，反向依赖会成环（Boot 默认禁循环引用） | `modules/chat/controller/ChatController.java:74-78` | 已关闭(2026-12-26, `SessionDeletionService` 同事务删会话并解绑) |
| DW-010 | T-0004 | P2 | 无 DB 层事务测试基建：H2 下 `sql.init.mode=never`、`schema.sql` 含 MySQL 专有语法、无 Mockito，事务回滚只能靠代码审查 + grep（与 DW-008 同源） | `src/test/` | 已关闭(2026-12-26, H2 schema + `ChatPersistenceRollbackTests`) |
| DW-011 | T-0004 | P2 | 材料上传先落盘后写库，`userFileMapper.insert` 失败会留孤儿文件，无清理/补偿（standards 裁决 I 的要求未落地） | `modules/file/service/FileService.java:50-90` | 已关闭(2026-12-26, insert 失败删除已落盘对象) |
| DW-012 | 进度看板 | P1 | `/api/users` 仅要求登录，任意 USER 可列全站用户并创建账号 | `modules/user/controller/UserController.java` | 已关闭(2026-12-26, `requireAdmin()` + MockMvc 401/403/200) |
| DW-013 | P1-1 | P2 | 当前知识库 437 条 ACTIVE 切片中含「押金」的为 0 条；「房东到期不退押金」只能召回民法典租赁相邻条款。需另传含押金约定的文献后才能验收 Hit@3 含押金条文 | `law_chunk` / 知识库语料 | 待排期 |

## 严重度定义

| 级别 | 含义 |
|---|---|
| P0 | 阻塞主流程 / 数据或安全问题 |
| P1 | 影响正确性或可维护性，应在 3 个任务内消化 |
| P2 | 体验、整洁度、技术债，攒批处理 |

## 状态定义

`待排期` → `已排期(T-xxxx)` → `已关闭`

关闭时必须写明由哪个任务、哪个 commit 修掉的。
