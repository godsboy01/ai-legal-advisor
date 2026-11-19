# T-0003 知识库写操作加 ADMIN 校验

**通道**：标准（依据：鉴权行为变更 + 涉及 4 个文件，超出小改门槛）
**状态**：已完成
**创建**：2026-11-19
**开工 commit**：`e085177`

## 目标

法律文献知识库是**全站共享数据**，当前任何登录用户都能上传/删除。改为写操作（上传、删除、重切）一律要求 ADMIN，读操作（分类、列表、详情）仍对所有登录用户开放——普通用户仍能浏览法规、对话时仍能引用。

## 非目标

- 不改接口路径、不引入 `@PreAuthorize`（本项目统一手写 `SecurityUtils` 判断，见 standards 7.3）
- 不做「上传者只能删自己的」这种更细的权限模型——现在要的是「只有管理员能改」
- 不改检索、切片、RAG 任何逻辑
- 不写集成测试（项目当前无 web 层测试基建，另立任务）

## 验收标准 DoD

| # | 标准 | 怎么验 |
|---|---|---|
| 1 | `upload` / `delete` / `rechunk` 三个写方法都调用 `SecurityUtils.requireAdmin()` | `grep -n "requireAdmin" LawKnowledgeController.java` 输出 3 处 |
| 2 | `categories` / `list` / `detail` 三个读方法仍为 `requireLoginUser()` | 同上，输出 3 处 |
| 3 | 服务层不再有「userId 为空才拦」的残留逻辑与过期注释 | `LawKnowledgeService.delete` 签名与注释已清理 |
| 4 | 前端非 ADMIN 看不到上传区、重切、删除按钮，并显示只读提示 | 代码检查 + 人眼确认 |
| 5 | 管理员怎么来：文档里给可执行的提权 SQL | `db/README.md` 新增一节 |
| 6 | `./scripts/verify.sh` 退出码 0 | 命令 |

> DoD-1/2 用 grep 而非真跑接口，是因为项目没有 web 层测试，起 MySQL 跑 curl 的代价高于收益。**这条限制记进 ledger，将来补集成测试时一并解决。**

## 影响面

| 文件 | 改动 |
|---|---|
| `modules/knowledge/controller/LawKnowledgeController.java` | upload / delete 改 `requireAdmin()` |
| `modules/knowledge/service/LawKnowledgeService.java` | `delete(Long userId, Long id)` → `delete(Long id)`，删掉过期注释 |
| `frontend/src/views/LawLibraryView.vue` | 上传区 / 重切 / 删除按 `userStore.isAdmin` 显隐 + 只读提示 |
| `src/main/resources/db/README.md` | 新增「如何设置管理员」 |

**表**：无（`sys_user.role` 已有，默认 `USER`）
**接口**：路径不变；`upload` / `delete` 对 USER 从 200 变 **403**
**配置**：无

## 关键背景（PM 调研结论）

1. `rechunk` **已经是** `requireAdmin()`，本次只是补齐 upload / delete，不是新机制。
2. `LawKnowledgeService.delete` 目前只判断 `userId == null`，**没有归属校验**——所以把 controller 改成 admin 后，传谁的 id 都不影响删除结果，参数已经退化，应清理。
3. `upload` 仍会把 `doc.setUserId(adminId)` 记为上传者，保留。
4. **全站没有任何 ADMIN 账号**：注册固定 `setRole("USER")`，schema 默认也是 USER。所以本次改动后若不提供提权手段，知识库功能将对所有人关闭 —— 这是必须一并交付的第 5 条 DoD。
5. 前端 `useUserStore` 已有现成的 `isAdmin` computed，直接用，不要另造。

## 已定的默认决策（甲方未逐条确认，按默认执行，可一句话推翻）

| # | 决策 | 选择 | 理由 |
|---|---|---|---|
| D1 | 前端怎么处理 | **隐藏写入口 + 显示只读提示**，不靠"点了报 403" | 现有 UI 让普通用户看得见所有按钮、点了才报错，体验差且误导 |
| D2 | ADMIN 账号怎么产生 | **文档化 SQL 手工提权**，代码不自动提权 | 自动提权（首个注册用户变 ADMIN）是安全隐患，不做 |
| D3 | 前端隐藏算不算安全边界 | **不算**，安全只以后端为准 | 隐藏只是体验优化；持久化的 profile 可能过期 |

## 风险与回滚

- 风险：现有演示账号是 USER，改动后无法上传文献 → **必须先执行提权 SQL**。任务书已含此条，`db/README.md` 也会写。
- 风险：若前端 `isAdmin` 因 profile 未刷新而误判，只影响按钮显隐，后端仍拦得住。
- 回滚：`git revert <commit>`，无数据变更。

## 执行记录

| 时间 | 事件 |
|---|---|
| 2026-11-19 23:25 | PM 调研完成（鉴权现状、service 语义、ADMIN 账号缺失），写任务书；判定标准通道 |
| 2026-11-19 23:33 | dev 交付 4 文件，`verify.sh` 三项 PASS |
| 2026-11-19 23:38 | 独立 verify agent 复核：六条 DoD 全部有证据，结论 PASS；额外发现 `LawLibraryView.vue:217` 空表文案「暂无文献，请先上传」对非管理员仍显示，与只读模式矛盾 |
| 2026-11-19 23:41 | PM 判定该文案属本任务「前端显隐自洽」范畴（1 行、零风险），就地补正为空态条件文案，复跑 `verify.sh` 仍 3/3 PASS |
| 2026-11-19 23:42 | 状态 → 已完成；BOARD 更新；提交 `feat(T-0003)` |

### DoD 达成情况

| # | 标准 | 结果 | 证据 |
|---|---|---|---|
| 1 | 三个写方法均 `requireAdmin()` | ✅ | `grep -c requireAdmin` = 3（:70 upload / :78 rechunk / :86 delete） |
| 2 | 三个读方法仍 `requireLoginUser()` | ✅ | `grep -c requireLoginUser` = 3（:42 / :51 / :59） |
| 3 | service 残留逻辑与注释已清 | ✅ | `delete(Long id)`；null 校验与过期注释已删 |
| 4 | 非 ADMIN 看不到写入口 + 只读提示 | ✅ | 上传卡片 / 重切 / 删除三处同一条件；空表文案也已按角色区分 |
| 5 | 提权 SQL 可执行且有文档 | ✅ | `db/README.md` 新节；表名列名与 `schema.sql:21-32` 一致 |
| 6 | `verify.sh` 退出码 0 | ✅ | 3/3 PASS |

### 遗留（已记 ledger，不在本任务修）

- 项目无 web 层测试，DoD-1/2 靠 grep 证据而非真实 403 响应 → `DW-008`
- `db/README.md` 用四反引号包裹 sql 代码块，渲染时块内会显示字面 fence 标记（可读，但不够干净）
