# 挂起账本

> 开发 / 验证过程中发现的、**不属于当前任务**的问题。
> **禁止就地修**。就地修会污染 diff，导致「这次到底改了什么」说不清，出事也没法单独回滚。
>
> 写入者：开发、验证。读取者：PM（每次拆新任务前扫一遍）。
> P0 / P1 优先排期，P2 攒够一批再一起做。

| ID | 发现于 | 严重度 | 描述 | 位置 | 状态 |
|---|---|---|---|---|---|
| DW-001 | 初始化 | P1 | `README.md` 仍写着「当前仓库为项目骨架，业务功能仍在建设中」，与实际的 Iter-5 + RAG P1 严重不符 | `README.md:5` | 待排期 |
| DW-002 | 初始化 | P2 | `AiLegalAdvisorApplicationTests` 在 H2 下未加载 schema，启动日志刷 `law_chunk` 表不存在的 WARN | `src/test/java/.../AiLegalAdvisorApplicationTests.java` | 待排期 |
| DW-003 | 初始化 | P2 | `ChatView.vue` 1267 行，会话/SSE/材料/引用/模型切换全在一个文件，后续加功能成本递增 | `frontend/src/views/ChatView.vue` | 待排期 |
| DW-004 | standards v1.0 | P1 | 知识库上传/删除/重切只要登录即可，无 ADMIN 校验；全站共享数据任何人可删 | `modules/knowledge/controller/LawKnowledgeController.java:70,86-88` | 已排期(T-0003) |
| DW-005 | standards v1.0 | P1 | `ChatService.sendMessage` 一次请求写 `chat_message` + `chat_session` 未加事务，中途失败留中间态 | `modules/chat/service/ChatService.java:123-150` | 已排期(T-0004) |
| DW-006 | standards v1.0 | P2 | 集成层反向依赖业务实体：`integration.llm` / `integration.rag` import `modules.*.entity`、`mapper`，与「集成层可复用」自述矛盾 | `integration/llm/LlmProviderRegistry.java:8-9`、`integration/rag/KnowledgeRagStore.java:6-7` | 待排期 |
| DW-007 | standards v1.0 | P2 | `AuthController.me` 用 `@AuthenticationPrincipal`，其余 controller 统一走 `SecurityUtils.requireLoginUser()` | `modules/auth/controller/AuthController.java:56` | 待排期 |
| DW-008 | T-0003 | P2 | 项目无 web 层测试，鉴权类 DoD 只能靠 `grep` 证据，无法真实验证 403 响应（需引入 `spring-security-test` + MockMvc） | `src/test/` | 待排期（下次鉴权变更前优先） |

## 严重度定义

| 级别 | 含义 |
|---|---|
| P0 | 阻塞主流程 / 数据或安全问题 |
| P1 | 影响正确性或可维护性，应在 3 个任务内消化 |
| P2 | 体验、整洁度、技术债，攒批处理 |

## 状态定义

`待排期` → `已排期(T-xxxx)` → `已关闭`

关闭时必须写明由哪个任务、哪个 commit 修掉的。
