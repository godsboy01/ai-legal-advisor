# T-0004 ChatService 多表写加事务

**通道**：标准（依据：改动 2 个文件、涉及事务边界与运行语义；不碰接口契约 / 表结构 / 鉴权，但超过「≤2 文件」门槛）
**状态**：已完成
**创建**：2026-11-19
**开工 commit**：`68893d8`

## 目标

`ChatService` 一次问答要在 `chat_message` 写 2 条、在 `chat_session` 改 2 次，目前无事务，中途失败会留下「用户消息在、会话时间没更新」或「助手消息在、会话时间没更新」的中间态（DW-005）。改为**两段短事务**：

- 事务 A：用户消息 insert + 会话标题/updated_at update
- 事务 B：助手消息 insert + 会话 updated_at update

LLM / RAG 调用**留在事务外**。LLM 失败时仍保留用户消息 + 落一条 `FAILED` 助手消息（现有前端行为不变），失败记录由独立事务提交。

## 非目标

- 不改表结构、不改接口路径 / 响应体 / SSE 事件序列（`citations / delta / done / error` 不动）
- 不引入跨 service 事务：「删会话 + 材料解绑」在 `ChatController:74-78` 编排，跨 `ChatService` 与 `FileService`，需要另立任务（已记 `DW-009`）
- 不改 `FileService.upload` 先落盘后写库的补偿逻辑（已记 `DW-011`）
- 不补 web / DB 层自动化测试（见 Q3，另记 `DW-010`）
- 不重构 `ChatService` 的 8 依赖手写构造器（standards 例外 E，保留现状）
- 不改 `StreamGenerationGuard` 的互斥/取消语义，只补「异常时释放」（见 D1）
- 不动前端

## 关键背景（PM 调研结论）

1. **不能直接给 `sendMessage` 加 `@Transactional`**（最省事的写法，且会写进 diff 骗过 grep）：`ChatService.java:130-149` 的 try 里包含 `ragFacade.retrieve`（`:132`）与 `llmGateway.chat`（`:136`）。整方法一个事务意味着：① LLM 网络调用全程持有数据库连接并锁住 `chat_session` 行（Hikari 默认 10 连接，同步接口跑在 Tomcat 线程上，并发几条就能把池占满）；② `catch (Exception)` 里写 `FAILED` 消息后再抛 `BusinessException`（RuntimeException，默认回滚）→ **用户消息和失败记录一起回滚，用户输入从历史里消失**。
2. **`@Transactional` 加在 `private saveUserMessage` / `saveAssistantMessage` 上无效**：同类自调用（`ChatService.java:131,140,145,243,260,303`）不走 Spring 代理，注解静默失效，verify.sh 也照样绿。必须把事务方法放到**被注入的独立 bean** 的 public 方法上（推荐 `ChatPersistenceService`），或改用 `TransactionTemplate`（代码库 0 处，不推荐）。
3. **这两个私有方法被同步 + 流式两条路径共用**：`sendMessage` 用 131/140，`streamMessage` 用 166，`runStreamTask` 用 243/260，`finishCancelled` 用 303。抽 bean 会自然覆盖流式路径；只为同步路径改造就得复制一份私有方法，两条路径立刻分叉。
4. **流式路径的顺序是硬约束**：`streamMessage` 先 `saveUserMessage`（`:166`）再 `chatStreamExecutor.execute`（`:179`）；异步任务里 `SessionPromptAssembler.assemble` 会**读 `chat_message` 历史**拼上下文（`SessionPromptAssembler.java:42-46`）。若把「落库 + 提交异步任务」包进同一事务，异步线程在提交前读历史 → **本轮用户消息读不到，模型上下文少一轮且顺序错乱**。所以事务 A 必须在此之前提交（事务方法返回即提交）。
5. **失败语义是现状契约**：LLM 失败 → 用户消息保留 + `FAILED` 助手消息 + HTTP 500（`ChatService.java:143-146`）；流式失败 → `error` 事件带 messageId（`:260-270`）。两条路径的 `saveAssistantMessage` 都必须在事务里成对写两张表，但不能把外层异常处理吞进事务。
6. **同一文件还有一处多表写**：`deleteSession`（`:105-111`）删 `chat_message` + 删 `chat_session`，同样无事务；但 Controller 随后又调 `fileService.unbindSession`（`ChatController.java:78`），完全原子化需要跨 service，超出本任务（DW-009）。依赖方向是 `FileService` → `ChatService`（`FileService.java:48`），`ChatService` 不依赖 `FileService`，项目也未开 `spring.main.allow-circular-references`（Boot 4 默认 false）。所以**只有**把 `unbindSession` 搬进 `ChatService` 才会形成 `ChatService → FileService → ChatService` 循环并启动失败——本任务不做，只给 `deleteSession` 加 1 行 `@Transactional`（覆盖 chat 两张表）。
7. **相邻的坑（本次一并补，理由见 D1）**：`streamMessage` 在 `tryBegin`（`:161`）之后、`chatStreamExecutor.execute` 的 try 之前直接 `saveUserMessage`（`:166`）。该方法抛异常时 `streamGenerationGuard.end()` 不会被调用 → 会话永久处于「正在生成」，之后所有发送都 409，直到重启。抽事务后「提交失败」落进同一窗口，风险变高。
8. **无自动化事务测试基建**：H2（`application-test.yml`）`spring.sql.init.mode: never`，`schema.sql` 含 `CREATE DATABASE` / `ENGINE=InnoDB` 无法直接跑；项目 0 处 Mockito（standards 9.2）。事务回滚只能靠代码路径审查 + grep，同源欠账见 `DW-008` / `DW-010`。
9. 两个方法的行数/调用点已核对（HEAD `68893d8`），本轮无人占用 `src/`（`git status` 干净）。

## 验收标准 DoD

| # | 标准 | 怎么验 |
|---|---|---|
| 1 | 新增独立 bean `ChatPersistenceService`，`@Transactional` 标在 **public** 方法 `saveUserMessage` / `saveAssistantMessage` 上；类注释写明「为什么单独一个 bean（自调用不走代理）」，防止后人把它合并回去 | `grep -n -B2 "@Transactional" src/main/java/com/winston/ailegaladvisor/modules/chat/service/ChatPersistenceService.java` → 2 处，均紧跟 public 方法签名 |
| 2 | `ChatService` 不再自己写多表：`chatMessageMapper.insert` 与 `chatSessionMapper.updateById` 在 `ChatService.java` 中 0 处 | `grep -n "chatMessageMapper.insert\|chatSessionMapper.updateById" src/main/java/com/winston/ailegaladvisor/modules/chat/service/ChatService.java` → 无输出 |
| 3 | 事务内不含 LLM / RAG：新 bean 里 0 处 `llmGateway` / `ragFacade`；`ChatService` 的 `sed -n '123,150p'` 范围内无 `@Transactional` | `grep -n "llmGateway\|ragFacade" ChatPersistenceService.java` → 无输出；`grep -n "@Transactional" ChatService.java` → 仅 `deleteSession` 一处（Q2=A 时） |
| 4 | 流式顺序：`chatStreamExecutor.execute` 在「用户消息事务方法返回之后」；`streamMessage` 中 `saveUserMessage` 或 `execute` 抛异常时 `streamGenerationGuard.end(sessionId)` 一定被执行 | 读 `ChatService.streamMessage` diff；确认 try/catch 结构覆盖 :166 与 :179 |
| 5 | 失败语义不变：`sendMessage` 的 `catch (Exception)` 仍以独立事务落 `FAILED` 助手消息、随后抛 `BusinessException(INTERNAL_ERROR, ...)`；用户消息保留 | 读 diff 的 catch 分支 + 对照 `ChatService.java:141-149` 原语义；说明事务 A 已先提交 |
| 6 | （Q2=A）`deleteSession` 加 `@Transactional`，两表删除同事务 | `grep -n -A3 "@Transactional" ChatService.java` → 出现 `public void deleteSession` |
| 7 | `./scripts/verify.sh` 全量退出码 0 | `./scripts/verify.sh; echo $?` → `0` |

> DoD-1/2/3/6 用 grep 证据，因为本任务不引入测试基建（Q3）。DoD-4/5 是本次最容易写错的地方，verify agent 需读 diff 判断，不能只看注解在不在。

## 影响面

| 文件 | 改动 |
|---|---|
| **新增** `src/main/java/com/winston/ailegaladvisor/modules/chat/service/ChatPersistenceService.java` | 承载两段短事务：`saveUserMessage`（user 组）、`saveAssistantMessage`（assistant 组）；标题从首条消息派生的逻辑随方法迁移，只此一份 |
| `src/main/java/com/winston/ailegaladvisor/modules/chat/service/ChatService.java` | 7 处调用改为委托（:131,140,145,166,243,260,303）；`streamMessage` 补 guard 释放；`deleteSession` 加 `@Transactional`（Q2=A）；删掉已迁走的私有方法 |

**表**：无 schema 变更（结构不动，只是写库边界变化）
**接口**：无变更（路径、响应、SSE 事件不变；仅失败时的库内一致性变化）
**配置**：无

## 已定默认决策（甲方未逐条确认也按此执行，一句话可推翻）

| # | 决策 | 选择 | 理由 |
|---|---|---|---|
| D1 | `streamMessage` 的 guard 泄漏 | **本次补 try/catch 释放**：`saveUserMessage` / `execute` 失败时 `streamGenerationGuard.end(sessionId)` 后再抛 | 事务提交失败是本次新增的失败点，落进同一个无人释放的窗口；不补等于用事务修了一个洞、又开了一个更持久的洞（会话永久 409）。改动 3 行，属本任务范畴 |
| D2 | 事务载体 | **独立 `@Service` bean**（`ChatPersistenceService`），不用 `TransactionTemplate` | 代码库已有 7 处 `@Transactional` 声明式写法（standards 5.x 未列 `TransactionTemplate`），保持一致；且 bean 边界让「事务到哪结束」在代码里一眼可见 |
| D3 | 事务传播/隔离 | 全部默认（`REQUIRED`，库默认隔离级别），不写 `rollbackFor` | 项目异常全是 RuntimeException（`BusinessException extends RuntimeException`），默认即回滚；加参数反而暗示「有特殊回滚需求」 |
| D4 | 会话 `updated_at` 的第二次更新 | **保留** | `listSessions` 按 `updated_at` 排序（`ChatService.java:85`），助手消息落库时刷新时间是现有排序语义，删掉会让「刚答完的会话」排到后面 |
| D5 | 删会话的跨 service 原子性 | **不纳入**：不把 `fileService.unbindSession` 搬进 `ChatService`，也不在 Controller 上加事务 | `FileService` 已依赖 `ChatService`（`FileService.java:48`），反向依赖会成环且 Boot 默认禁止循环引用，启动即失败；Controller 层开事务违反 standards 1.2。整条链路留 `DW-009` |

## 风险与回滚

- 风险：事务注解因 private / 自调用静默失效 → DoD-1 要求独立 bean + public 方法，DoD-2 要求调用点全部迁移，两处一起才成立。
- 风险：把 LLM 调用圈进事务（长事务 + 连接池耗尽 + 失败全回滚）→ DoD-3 明确禁止，任务书关键背景 1 已写明原因。
- 风险：流式上下文少一轮 → 关键背景 4 + DoD-4；dev 不得把「落库 + 提交异步任务」合并进一个事务。
- 风险：失败语义变化导致前端失败气泡 / 用户输入消失 → Q1 默认 A 保持现状。
- 回滚：`git revert <commit>`。无表结构变更、无数据迁移；已落库的历史消息不受影响。

## 待确认

> **已确认（2026-11-19 23:36）：Q1=A / Q2=A / Q3=A。** 以下选项保留备查。

### Q1 事务边界与失败语义（核心）

**Q1** LLM 调用失败时，用户那条消息该不该留下？
- A. **两段短事务**（推荐）：事务 A 用户消息+会话更新、事务 B 助手消息+会话更新，LLM/RAG 在事务外；失败时用户消息保留 + 落 `FAILED` 助手消息，再抛 500。——推荐理由：与现有前端行为一致（用户看得见自己问了什么、失败原因在助手气泡里），事务不跨网络调用，连接占用最短。
- B. **整方法一个事务**：失败全回滚，用户消息也不留。——代价：LLM 调用被圈进事务（长事务、锁 `chat_session`、可能耗尽连接池）；失败后用户输入消失，前端需要另改文案；且 `FAILED` 记录也会被回滚（除非再开 `REQUIRES_NEW`），等于失败原因无处可查。

> 回复：`确认`（=A）或 `Q1=B`。

### Q2 改动范围

**Q2** 同一对持久化方法被同步与流式两条路径共用，`deleteSession` 也是同文件的多表写，要不要一起收？
- A. **一起收**（推荐）：抽 bean 同时覆盖同步 `sendMessage` 与流式 `streamMessage`（不复制代码），并给 `deleteSession` 加 `@Transactional`（1 行）。改动仍只有 2 个文件。——推荐理由：共用方法不覆盖流式就等于留一半同类缺陷；`deleteSession` 1 行、零契约变化。跨 service 的「删会话+材料解绑」仍不碰，记 `DW-009`。
- B. **只做同步 `sendMessage`**：流式路径与 `deleteSession` 保持现状。——代价：需要保留一份私有方法（两条路径分叉，以后改消息落库要改两处），且流式失败仍会留中间态；`deleteSession` 留债记 ledger。

> 回复：`确认`（=A）或 `Q2=B`。

### Q3 验证深度

**Q3** 本任务要不要为了「证明事务真的回滚」而补自动化测试？
- A. **不补，另立任务**（推荐）：本任务 DoD 用 grep + 代码路径审查 + `verify.sh`；「事务回滚无自动化验证」记 `DW-010`。——推荐理由：H2 的 schema init 是关的、`schema.sql` 含 MySQL 专有语法，要跑通得新增测试 schema + 假 `LlmGateway`，大概率引入 Mockito（standards 9.2 现为 0 处），超出「≤半天」且风险高于收益。
- B. **本任务内补**：新增 H2 测试 schema + `@SpringBootTest` 用假 `LlmGateway` 让 `chat` 抛异常，断言 `FAILED` 消息存在、会话 `updated_at` 一致。——代价：预估把 2 个文件的任务扩到 4-5 个文件并可能超半天；如果要 mock 就与 standards 9.2 冲突，需先改规范。

> 回复：`确认`（=A）或 `Q3=B`。

## 执行记录

| 时间 | 事件 |
|---|---|
| 2026-11-19 23:33 | PM 调研完成：读完 ChatService / ChatController / FileService / LlmGateway / SessionPromptAssembler / StreamGenerationGuard / pom / application*.yml；确认「直接加 @Transactional 会圈进 LLM 且失败全回滚」「私有方法注解失效」「流式异步读历史依赖事务提前提交」三个坑；写任务书，判标准通道，列 3 个疑问 |
| 2026-11-19 23:36 | 甲方确认 **Q1=A / Q2=A / Q3=A**；状态 → 开发中，派 dev（开工 commit `68893d8`） |
| 2026-11-19 23:37 | dev 交付 2 文件：新增 `ChatPersistenceService`（两个 public `@Transactional` 方法），`ChatService` 7 处调用改委托、删原私有方法、`deleteSession` 加 `@Transactional`、`streamMessage` 补 guard 释放 |
| 2026-11-19 23:38 | PM 复跑 `./scripts/verify.sh` → 退出码 0，3 项 PASS；DoD-1/2/3/6 的 grep 证据逐条核对通过；派独立 verify（只给任务书 + diff + 仓库，未传 dev 自述） |
| 2026-11-19 23:38 | 独立 verify 结论 **PASS**：DoD-1~7 全部有证据，额外检查 a–g 无异常（代理边界、LLM 不在事务内、流式提交顺序、guard 只 end 一次、失败语义、无范围外改动、Controller 顺序未变）；`verify.sh` 独立复跑 PASS |
| 2026-11-19 23:39 | 状态 → 已完成；BOARD 更新；提交 `feat(T-0004)` |

### DoD 达成情况

| # | 标准 | 结果 | 证据 |
|---|---|---|---|
| 1 | 独立 bean 的 public 方法上有 2 处 `@Transactional`，类注释说明原因 | ✅ | `ChatPersistenceService.java:39-40`（saveUserMessage）、`:64-65`（saveAssistantMessage）；`:20-27` 类注释 |
| 2 | `ChatService` 不再自己多表写 | ✅ | `grep "chatMessageMapper.insert\|chatSessionMapper.updateById"` 无输出；剩余 mapper 用法只有查询/删除 + `createSession` 单表 insert |
| 3 | 事务方法内无 LLM/RAG；`sendMessage`/`streamMessage` 无事务注解 | ✅ | 新 bean 内 `llmGateway\|ragFacade` 0 处；`ChatService` 唯一 `@Transactional` 在 `:110`（deleteSession） |
| 4 | 流式：事务 A 提交后才 `execute`；提交前失败必 end guard | ✅ | `ChatService.java:177`（A 返回）早于 `:189`（execute）；`:191-198` 两个失败出口均先 end 再抛；异步接手后由 `runStreamTask` finally 收尾 |
| 5 | 失败语义不变 | ✅ | `:137` A 提交 → `:138` RAG → `:142` LLM；`:147-148` BusinessException 原样 rethrow；`:149-153` FAILED 走独立事务后抛 INTERNAL_ERROR |
| 6 | `deleteSession` 两表删除同事务 | ✅ | `ChatService.java:110-111`；`:114` 删消息、`:116` 删会话 |
| 7 | `./scripts/verify.sh` 退出码 0 | ✅ | PM 与 verify 各复跑一次，均 3/3 PASS、退出码 0 |

### 验证额外发现

- 无范围外问题需登记；verify 仅提醒新增文件仍是 untracked，提交时必须 `git add`（已在 commit 中处理）。
- 跨 service 的「删会话 + 材料解绑」未纳入（D5），`DW-009` 保持待排期；事务回滚无自动化验证 → `DW-010`；材料上传孤儿文件 → `DW-011`。
