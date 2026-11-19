# AiLegalAdvisor 代码规范（初稿·从代码反推）

> **版本 v1.0 · 2026-11-19 已冻结。**
> 生成方式：扫描仓库既有代码反推，每条附 `文件:行` 证据；10 项代码内部不一致已于 v1.0 逐条裁决（见文末「裁决记录」）。
> 用法：开发 agent 必须遵守。要改规范，先进 `docs/agile/团队手册.md` 的「流程迭代规则」，不要就地改。
>
> 覆盖范围：`src/main/java/com/winston/ailegaladvisor/`（106 个 java 文件）、`src/main/resources/`、`frontend/src/`、`src/test/`、`git log`。
> 正文 **39 条** + 例外条款；文末「裁决记录」10 项不计入条数。

## 一、后端分层与包结构

### 1.1 按业务域分包，域内固定 controller / service / mapper / entity / dto 五件套
**证据**：`src/main/java/com/winston/ailegaladvisor/modules/file/controller/FileController.java:1`、`modules/file/service/FileService.java:1`、`modules/file/mapper/UserFileMapper.java:1`、`modules/file/dto/FileResponse.java:1`
**做法**：新增业务先建 `modules.<域>/{controller,service,mapper,entity,dto}`，不按技术层全局平铺。现有域：`auth / chat / file / knowledge / llmconfig / oplog / user`。

### 1.2 controller 只做四件事：接参、取当前用户、限流、调 service 并包 Result
**证据**：`src/main/java/com/winston/ailegaladvisor/modules/file/controller/FileController.java:46-53`、`modules/chat/controller/ChatController.java:74-80`
**做法**：controller 内部不出现 SQL、不注入 `*Mapper`（全仓 controller 无一个 import Mapper）。依赖注入默认 `@RequiredArgsConstructor` + `private final`（`FileController.java:37-41`；例外见「待裁决 E」）。业务判断留在 service。

### 1.3 service 承担业务校验与状态流转，失败一律抛业务异常
**证据**：`src/main/java/com/winston/ailegaladvisor/modules/chat/service/ChatService.java:377-383`、`modules/auth/service/AuthService.java:39-43`、`modules/file/service/FileService.java:158-183`
**做法**：典型顺序＝「存在性/归属校验 → 参数校验 → 落库 → 转 DTO」。校验失败 `throw new BusinessException(...)`，不返回 `null`/`false`；DTO 转换用私有 `toXxxResponse` 方法逐个 set（`AuthService.java:102-112`）。

### 1.4 外部能力只出现在 `integration.*`，业务模块只认门面接口
**证据**：`src/main/java/com/winston/ailegaladvisor/integration/storage/FileStorage.java:10-21`、`integration/llm/LlmGateway.java:19-37`、`integration/storage/LocalFileStorage.java:26-30`、`modules/chat/service/ChatService.java:8-13,56-61`
**做法**：业务注接口（`FileStorage`、`LlmGateway`、`RagFacade`），实现类在集成层按配置切换（`@ConditionalOnProperty(prefix="app.storage", name="type", havingValue="local")`）。业务不直接 new/调用厂商 SDK。

### 1.5 `common.*` 放跨模块基础设施，`config.*` 放 Spring 装配
**证据**：`src/main/java/com/winston/ailegaladvisor/common/result/Result.java:1`、`common/security/SecurityUtils.java:1`、`config/SecurityConfig.java:25-28`、`config/AsyncConfig.java:21,35`
**做法**：统一响应、异常、限流、MDC、当前用户工具在 `common.*`；Filter/线程池/CORS/Security/OpenAPI 等在 `config.*`；JWT 实现单独放 `security.*`。

## 二、接口契约

### 2.1 所有 JSON 接口返回 `Result<T>`，用静态工厂构造
**证据**：`src/main/java/com/winston/ailegaladvisor/common/result/Result.java:15-35`、`modules/file/controller/FileController.java:52,61,69,86`
**做法**：`Result.ok(data)` / `Result.ok()` / `Result.fail(ResultCode)`；字段固定 `code / message / data`，`code=0` 表示成功。controller 方法签名一律 `Result<XxxResponse>` 或 `Result<List<...>>`。

### 2.2 路径 `/api/v1/<资源复数>`，动作用子路径；HTTP 方法按语义用
**证据**：`src/main/java/com/winston/ailegaladvisor/modules/auth/controller/AuthController.java:29,38,47`、`modules/chat/controller/ChatController.java:46,73,84,92,109,130`、`modules/llmconfig/controller/LlmProviderController.java:35,75,85,94,102`
**做法**：查询 `@GetMapping`、新建/触发 `@PostMapping`、全量更新 `@PutMapping`、删除 `@DeleteMapping`。非 CRUD 动作用子路径动词：`/{id}/messages/stream`、`/{id}/messages/cancel`、`/{id}/default`、`/test`、`/rechunk`。

### 2.3 请求体 DTO 用 jakarta.validation 注解 + `@Valid`，message 写中文
**证据**：`src/main/java/com/winston/ailegaladvisor/modules/auth/dto/RegisterRequest.java:13-22`、`modules/chat/dto/SendMessageRequest.java:13-15`、`modules/llmconfig/dto/LlmProviderUpsertRequest.java:10-32`、`modules/auth/controller/AuthController.java:39`
**做法**：`@NotBlank(message="用户名不能为空")`、`@Size(max=..., message="...")`；controller 参数写 `@Valid @RequestBody XxxRequest`。DTO 只标 `@Data`，**不写 `@Schema`**（全仓 0 处）。

### 2.4 Swagger：类上 `@Tag`，方法上 `@Operation`，需鉴权的类上 `@SecurityRequirement`
**证据**：`src/main/java/com/winston/ailegaladvisor/modules/auth/controller/AuthController.java:27,37,54`、`modules/file/controller/FileController.java:33-34`、`config/OpenApiConfig.java:23-29`
**做法**：`@Tag(name="认证")` 用中文模块名；`@Operation(summary="登录")` 一句话；受保护接口标 `@SecurityRequirement(name="bearerAuth")`：整类都要登录就写类上（`FileController.java:34`），只有个别方法要登录才写方法上（`AuthController.java:54`）。Bearer 方案在 `OpenApiConfig` 里定义。

### 2.5 每个接口方法标 `@OpLog(module=..., action=...)`，只读接口 `recordParams=false`
**证据**：`src/main/java/com/winston/ailegaladvisor/modules/oplog/annotation/OpLog.java:12-30`、`modules/file/controller/FileController.java:43,55,64,72,80`、`modules/chat/controller/ChatController.java:54,82,128`
**做法**：`module` 用中文业务模块名（"材料文件"、"咨询会话"），`action` 用动词短语（"上传"、"列表"）。查询/列表/元数据类显式 `recordParams = false`，避免请求参数进库。

### 2.6 文件下载与流式接口是 `Result` 的两个例外
**证据**：`src/main/java/com/winston/ailegaladvisor/modules/file/controller/FileController.java:74-78`、`modules/file/service/FileService.java:126-131`、`modules/chat/controller/ChatController.java:109-123`、`modules/chat/service/ChatService.java:214-217,230-232,244-249,262-266`
**做法**：二进制走 `ResponseEntity<Resource>` + `Content-Disposition: attachment; filename*=UTF-8''<urlencoded>`；SSE 走 `@PostMapping(produces=TEXT_EVENT_STREAM_VALUE)` 返回 `SseEmitter`，事件名固定 `citations / delta / done / error`，`done` 的 data 带 `messageId`、`status`。

## 三、异常与错误

### 3.1 业务失败抛 `BusinessException`，错误码取自 `ResultCode` 枚举
**证据**：`src/main/java/com/winston/ailegaladvisor/common/exception/BusinessException.java:14-25`、`common/result/ResultCode.java:13-20`、`modules/auth/service/AuthService.java:42,69,71`、`modules/chat/service/ChatService.java:128`
**做法**：优先 `new BusinessException(ResultCode.NOT_FOUND.getCode(), "会话不存在")`（码复用 + 中文人话 message）；语义完全一致时可只传枚举（`new BusinessException(ResultCode.UNAUTHORIZED)`）。不新造数字码。

### 3.2 全局处理器把业务码映射成 HTTP 状态
**证据**：`src/main/java/com/winston/ailegaladvisor/common/exception/GlobalExceptionHandler.java:25-42`
**做法**：`400/401/403/404/409/429` 一一对应；`>=500` → 500；其他未知码回落 HTTP 200（body 仍带非 0 code）。异常本身打 `log.warn("业务异常: code={}, message={}")`。

### 3.3 状态码语义：401 未登录、403 无权限、404 不存在或非本人资源、409 冲突、429 限流、400 参数
**证据**：`common/security/SecurityUtils.java:17-32`（401/403）、`modules/auth/service/AuthService.java:69-71`（401 密码错、403 禁用）、`modules/chat/service/ChatService.java:162`（409 并发生成）、`modules/chat/service/ChatService.java:380`（404 会话不存在）、`modules/file/service/FileService.java:190`（404 他人文件，不暴露存在性）、`common/ratelimit/RateLimitService.java:34`（429）
**做法**：资源归属不匹配时也返回 404 而非 403；状态冲突（同名用户、同会话并发流）用 409；限流用 429 + "请求过于频繁，请稍后再试"。

### 3.4 参数校验错误由全局处理器聚合成一条消息
**证据**：`src/main/java/com/winston/ailegaladvisor/common/exception/GlobalExceptionHandler.java:44-58,79-81`
**做法**：捕获 `MethodArgumentNotValidException` / `BindException`，把 `FieldError` 映射成 `字段: 消息`，多字段用 `"; "` 连接；请求体解析失败返回"请求体格式错误"。

### 3.5 兜底异常返回 500 + "系统繁忙"，未认证访问由 EntryPoint 手写 JSON
**证据**：`src/main/java/com/winston/ailegaladvisor/common/exception/GlobalExceptionHandler.java:73-77`、`security/RestAuthenticationEntryPoint.java:27-30`
**做法**：`@ExceptionHandler(Exception.class)` 打 `log.error("未处理异常", ex)` 并回 `ResultCode.INTERNAL_ERROR`；Spring Security 层的 401 不进 `@RestControllerAdvice`，在 `RestAuthenticationEntryPoint` 里 `JSONUtil.toJsonStr(Result.fail(...))` 直接写响应（`SecurityConfig.java:38` 注册）。

## 四、配置

### 4.1 `application.yml` 只放公共配置，环境差异拆 `application-{dev,prod,test}.yml`
**证据**：`src/main/resources/application.yml:1-6`、`application-dev.yml:1-4`、`application-prod.yml:1-6`、`application-test.yml:1-2`
**做法**：公共项（`spring.application.name`、`server.port`、`mybatis-plus`、`springdoc`、`app.*` 默认值）留在 `application.yml`；`spring.profiles.default: dev`。每个环境文件首行用一句注释说明该环境特征。

### 4.2 可覆盖项写 `${ENV_VAR:默认值}`；dev 给可用默认，prod 对密钥/库密码不给默认
**证据**：`src/main/resources/application-dev.yml:9-12,27`、`application-prod.yml:10-12,29-32`、`application.yml:44,64-71`
**做法**：`password: ${DB_PASSWORD:123456}`（dev 可跑）、`password: ${DB_PASSWORD}`（prod 缺失即启动失败）；数值/开关同样可覆盖：`${RATE_LIMIT_STREAM_PER_USER:10}`、`${RAG_ENABLED:true}`。

### 4.3 敏感信息只从环境变量读，落库密钥必须加密且对外只回掩码
**证据**：`src/main/resources/application-prod.yml:1-2,35-36`、`application-test.yml:26`、`src/main/java/com/winston/ailegaladvisor/integration/llm/LlmKeyCipher.java:34-51,74-86`、`modules/llmconfig/service/LlmProviderService.java:231`
**做法**：prod 注释明写"密钥 / 库密码只走环境变量，仓库内禁止明文"；LLM API Key 存 `api_key_enc`（AES-GCM，列名 `LlmProvider.java:30-31`），响应回 `apiKeyMasked`（`mask()` 只留前 3 后 4）。测试 profile 用固定假 secret。

### 4.4 业务参数统一挂 `app.*`，用 `@ConfigurationProperties` + `@Component` 承载并给字段默认值
**证据**：`src/main/java/com/winston/ailegaladvisor/integration/llm/LlmProperties.java:12-25`、`integration/storage/StorageProperties.java:15-25`、`security/JwtProperties.java:10-16`、`config/RateLimitProperties.java:11-21`、`integration/rag/RagProperties.java:10-21`
**做法**：`@Data @Component @ConfigurationProperties(prefix="app.llm")`，每个字段带默认值并与 yml 同值；避免 `@Value` 散落（例外：`config/CorsConfig.java:22-23` 用 `@Value("${app.cors.allowed-origins:...}")` 取单值）。

## 五、持久化

### 5.1 实体：`@Data` + `@TableName("表名")` + `@TableId(type=IdType.AUTO)`，多词列显式 `@TableField`
**证据**：`src/main/java/com/winston/ailegaladvisor/modules/user/entity/User.java:14-36`、`modules/llmconfig/entity/LlmProvider.java:14-47`、`modules/knowledge/entity/LawDocument.java:14-49`
**做法**：单字段名（`username`、`title`）靠 `map-underscore-to-camel-case: true`（`application.yml:19`），多词列写 `@TableField("created_at")` / `@TableField("is_default")`；表名统一小写下划线；实体不实现序列化、不放业务方法。

### 5.2 状态、角色、类型以字符串列存，不用枚举列/位标记
**证据**：`src/main/java/com/winston/ailegaladvisor/modules/file/service/FileService.java:84,98,136,189`、`modules/chat/service/ChatService.java:306,327-329,365`、`modules/auth/service/AuthService.java:53`、`src/main/resources/db/schema.sql:131`
**做法**：`status` 取 `ACTIVE / DELETED`，消息状态取 `SUCCESS / FAILED / CANCELLED`，`role` 取 `USER / ADMIN`。时间列不用 MyBatis 自动填充，由 service 赋 `LocalDateTime.now()`；枚举只用于稳定的领域分类（`modules/knowledge/domain/LawCategory.java:9-40`）。

### 5.3 Mapper 只声明 `@Mapper extends BaseMapper<T>`，项目无 XML、无自定义 SQL
**证据**：`src/main/java/com/winston/ailegaladvisor/modules/user/mapper/UserMapper.java:10-11`、`modules/knowledge/mapper/LawChunkMapper.java:7-8`、`modules/oplog/mapper/OperationLogMapper.java:1`
**做法**：`@Mapper public interface XxxMapper extends BaseMapper<Xxx> {}`，空接口体；`src/main/resources` 下只有 yml / logback / db 脚本，没有 mapper XML。

### 5.4 查询一律用 `LambdaQueryWrapper` + 方法引用，限量用 `.last("LIMIT n")`
**证据**：`src/main/java/com/winston/ailegaladvisor/modules/auth/service/AuthService.java:39-40,83`、`modules/file/service/FileService.java:96-103,153-155`、`modules/oplog/service/OperationLogService.java:39-45`、`modules/chat/support/SessionPromptAssembler.java:42-46`
**做法**：`new LambdaQueryWrapper<X>()` 链式 `.eq(X::getUserId, userId)`、`.orderByDesc(X::getId)`；条件可选时先建 wrapper 再 if 追加；更新用 `LambdaUpdateWrapper` + `.set(...)`。项目未接分页插件，取最近 N 条写 `.last("LIMIT " + n)`。

### 5.5 表结构脚本：`db/schema.sql` 全量 + `db/schema_vN_*.sql` 增量 + README 说明
**证据**：`src/main/resources/db/schema.sql:1-16,21-32`、`src/main/resources/db/schema_v8_law_chunk_article.sql:1-10`、`src/main/resources/db/README.md:3-6`
**做法**：新环境只跑 `schema.sql`（`CREATE DATABASE IF NOT EXISTS ... utf8mb4`、`CREATE TABLE IF NOT EXISTS`，每列带 `COMMENT`，末尾 `COMMENT='表说明'`）；存量升级另写 `schema_vN_<主题>.sql`（`ALTER TABLE ... ADD COLUMN`），并在 `db/README.md` 的表格里登记用途。

## 六、日志与可观测

### 6.1 类级 `@Slf4j`，参数化占位符，级别按"成功 info / 可恢复 warn / 异常 error / 细节 debug"
**证据**：`src/main/java/com/winston/ailegaladvisor/modules/file/service/FileService.java:40,88,141`、`modules/chat/service/ChatService.java:50,134,144,258`、`common/ratelimit/RateLimitService.java:16,33`
**做法**：`log.info("材料上传成功 fileId={} sessionId={} size={}", ...)`，禁止字符串拼接；删除物理文件失败等不阻断主流程的用 `log.warn`；调模型失败用 `log.error(..., ex)`；全仓无 `System.out.print`。

### 6.2 MDC 三键固定：`traceId` / `userId` / `sessionId`，异步线程必须 `MdcUtils.wrap`
**证据**：`src/main/java/com/winston/ailegaladvisor/common/mdc/MdcKeys.java:9-12`、`common/mdc/MdcUtils.java:16-35,58-68`、`modules/chat/controller/ChatController.java:99-104`、`modules/chat/service/ChatService.java:179-180`、`security/JwtAuthenticationFilter.java:52`
**做法**：键名从 `MdcKeys` 常量取，不写裸字符串；请求线程里 `MdcUtils.putSessionId(id)` 后用 `try { ... } finally { MDC.remove(MdcKeys.SESSION_ID); }`；提交异步任务用 `chatStreamExecutor.execute(MdcUtils.wrap(() -> ...))` 拷贝上下文。

### 6.3 入口过滤器注入 traceId，并回写响应头；logback 按 profile 分 appender
**证据**：`src/main/java/com/winston/ailegaladvisor/config/TraceIdFilter.java:23-44`、`src/main/resources/logback-spring.xml:6-7,30-57`
**做法**：`@Order(Ordered.HIGHEST_PRECEDENCE)` + `OncePerRequestFilter`，优先复用请求头 `X-Trace-Id`，否则 UUID（去横线），`finally` 里 `MDC.clear()`；pattern 固定打印 `[traceId=%X{traceId} userId=%X{userId} sessionId=%X{sessionId}]`；dev 有 CONSOLE+FILE 且本包 DEBUG，test 只 CONSOLE 且 WARN，prod INFO。

### 6.4 操作日志走 AOP + 异步落库，参数脱敏并附 traceId
**证据**：`src/main/java/com/winston/ailegaladvisor/modules/oplog/aspect/OpLogAspect.java:54-95,45-50,190-196`、`modules/oplog/service/OperationLogService.java:29-36`、`config/AsyncConfig.java:21-30`
**做法**：`@Around("@annotation(opLog)")` 记录 module/action/method/path/ip/user/costMs/success/errorMsg；`password`、`apiKey` 用正则替换为 `***`，对话正文只存前 200 字摘要，整体截断 2000 字；`recordParams=false` 时只记 `traceId=...`；落库方法标 `@Async("opLogExecutor")`。

## 七、鉴权

### 7.1 SecurityConfig：STATELESS + 关 CSRF + 白名单 + `anyRequest().authenticated()`
**证据**：`src/main/java/com/winston/ailegaladvisor/config/SecurityConfig.java:34-52`
**做法**：`csrf(AbstractHttpConfigurer::disable)`、`sessionCreationPolicy(STATELESS)`、JWT 过滤器 `addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)`；白名单为 `/api/v1/auth/register`、`/api/v1/auth/login`、`/v3/api-docs/**`、`/swagger-ui/**`、OPTIONS、`DispatcherType.ASYNC/ERROR`。

### 7.2 用户身份只从 JWT principal 取，不从请求参数/路径取 userId
**证据**：`src/main/java/com/winston/ailegaladvisor/security/JwtAuthenticationFilter.java:39-58`、`modules/file/controller/FileController.java:49-52`、`modules/chat/controller/ChatController.java:118-122`
**做法**：controller 里 `LoginUserDetails user = SecurityUtils.requireLoginUser();` 后把 `user.getId()` 传给 service；JWT 无效时清空上下文并 `MDC.remove(MdcKeys.USER_ID)`，不抛异常到业务（由 EntryPoint 出 401）。全部接口的 `userId` 参数都由 principal 提供，无一来自 query/body。

### 7.3 管理员入口调 `SecurityUtils.requireAdmin()`，角色按字符串忽略大小写判断
**证据**：`src/main/java/com/winston/ailegaladvisor/common/security/SecurityUtils.java:25-32`、`modules/llmconfig/controller/LlmProviderController.java:61,69,79,87,96,104`、`security/LoginUserDetails.java:30,36`
**做法**：`"ADMIN".equalsIgnoreCase(user.getRole())`，不匹配抛 `BusinessException(FORBIDDEN, "需要管理员权限")`；普通接口用 `requireLoginUser()`（未登录抛 401）。Spring Security 侧 Authority 统一加 `ROLE_` 前缀（目前未用 `@PreAuthorize`，全部手写判断）。

## 八、前端

### 8.1 `src/api/<域>.ts` 一后端模块一文件，导出 interface + `fetchXxx/createXxx/deleteXxx`，视图不直连 axios
**证据**：`frontend/src/api/auth.ts:30-40`、`frontend/src/api/file.ts:16-39`、`frontend/src/api/knowledge.ts:40-81`、`frontend/src/views/ChatView.vue:15-37`
**做法**：`export function fetchFiles() { return getData(request.get<ApiResult<UserFile[]>>('/api/v1/files')) }`；类型 `export interface`，函数返回 `Promise<T>`（已由 `getData` 拆包）。除 `utils/request.ts` 的 axios 与 `api/chat.ts` 的 SSE `fetch` 外，`frontend/src`（含 `.vue`）没有第三处 HTTP 调用。

### 8.2 `utils/request.ts` 是唯一 axios 实例：请求注入 Bearer，响应统一提示与 401 跳转
**证据**：`frontend/src/utils/request.ts:10-14,36-70,90-93`
**做法**：`ApiResult<T>{code,message,data}` 与后端 `Result` 对齐；请求拦截从持久化 store 读 token 写 `Authorization: Bearer`；响应拦截：body.code≠0 时 401 走登出跳转、其余 `ElMessage.error`，HTTP 层 429 用 `ElMessage.warning`，其他用 `ElMessage.error`；业务数据一律经 `getData(promise)` 取出。

### 8.3 视图 `XxxView.vue` + 共用壳 `AppPageShell.vue`，路由与守卫集中管理
**证据**：`frontend/src/views/HomeView.vue:50-80`、`frontend/src/components/AppPageShell.vue:5-8,47-49`、`frontend/src/router/index.ts:12-49,52-67`
**做法**：页面组件名 `XxxView.vue`，用 `<AppPageShell title subtitle><el-card>…</el-card></AppPageShell>` 包裹；共用壳用 `defineProps` + `<slot />`。路由集中在 `router/index.ts`，`meta` 用 `requiresAuth / requiresAdmin / public`，`beforeEach` 里读 `useUserStore()` 做重定向（含 `query.redirect`）。视图在 router 中静态 import（未用懒加载）。

### 8.4 状态用 Pinia setup store + persistedstate，SSE 用 fetch + ReadableStream
**证据**：`frontend/src/stores/user.ts:12-71`、`frontend/src/main.ts:12-21`、`frontend/src/api/chat.ts:74-82,103-124,133-158`
**做法**：`defineStore('user', () => { const token = ref('') ... return {...} }, { persist: { key: 'ai-legal-advisor-user', pick: ['token','profile'] } })`；持久化 key 与 `request.ts:16` 的 `USER_STORAGE_KEY` 必须一致。流式接口用 `fetch` + `response.body.getReader()` 自己拆 `\n\n` 帧（axios 不适合），并用 `StreamConflictError / StreamRateLimitError / StreamAbortedError` 区分 409/429/中断。

### 8.5 受守卫的下标访问用 `!` 断言，不用 `?.`
**证据**：`frontend/tsconfig.app.json:8`（`noUncheckedIndexedAccess: true`）、`frontend/src/views/ChatView.vue:353-355`
**做法**：`ref<T[]>` 的下标访问在编译期类型是 `T | undefined`。当同一作用域已有 `index >= 0` 或 `length > 0` 守卫时，写 `messages.value[index]!.content = x`；**不要改成 `?.`**——`?.` 用在赋值左侧时会静默变成 no-op，改变运行时行为（T-0000 的教训）。没有守卫的访问必须先补守卫，禁止直接断言。

## 九、测试

### 9.1 测试放 `src/test/java`，包名与被测一致；上下文测试 `XxxApplicationTests`，单测 `XxxTest`
**证据**：`src/test/java/com/winston/ailegaladvisor/AiLegalAdvisorApplicationTests.java:1,7-13`、`src/test/java/com/winston/ailegaladvisor/modules/knowledge/support/LawArticleChunkerTest.java:1,14-16`
**做法**：目录镜像主代码包结构；纯逻辑单测直接 new 被测对象（`new LawArticleChunker(new TextChunker())`），不启 Spring；方法名英文 `shouldXxxAndYyy`，可读文档见类注释。

### 9.2 启 Spring 的测试固定 `@SpringBootTest` + `@ActiveProfiles("test")`；断言用 JUnit5 静态导入
**证据**：`src/test/java/com/winston/ailegaladvisor/AiLegalAdvisorApplicationTests.java:7-13`、`src/test/java/com/winston/ailegaladvisor/modules/knowledge/support/LawArticleChunkerTest.java:7-9,28-37`、`src/main/resources/application-test.yml:4-10,26`
**做法**：test profile 指向 H2（`MODE=MySQL`）并 `spring.sql.init.mode: never`，保证测试不依赖本机 MySQL；断言 `import static org.junit.jupiter.api.Assertions.assertEquals/assertTrue/assertFalse`，不使用 AssertJ/Mockito（当前 0 处）。

## 十、Git

### 10.1 提交信息 `type: 中文一句话`，type 用 feat / fix / docs
**证据**：`git log --oneline -30` 中 `1a34f8d docs: 同步 BGE+Chroma 接入方案与学习笔记`、`45c255d fix: 修复会话切换时消息与材料列表的请求竞态`、`d5f332f feat: 接入本地 BGE+Chroma 向量检索（memory/chroma 双后端）`
**做法**：`feat:` 新功能、`fix:` 缺陷修复、`docs:` 文档/笔记；冒号后接中文陈述句，一句话说明"改了什么"，不写句号。不相关的改动不混在同一条提交里（仓库历史基本一提交一主题）。

---

## 裁决记录（v1.0 已定案）

> 以下每项在代码里曾存在**两种写法**。v1.0 已逐条裁决，**裁决结论为准**；下方各小节的证据保留备查。
>
> 代码尚未改到位的项已登记任务，见「是否要改代码」列。

| 项 | 裁决（v1.0 生效） | 理由 | 代码要改？ |
|---|---|---|---|
| **A** 取当前用户 | 统一 `SecurityUtils.requireLoginUser()`；`@AuthenticationPrincipal` 停用 | 显式判空、401 路径统一；注解在 principal 为 null 时行为依赖框架 | 存量 1 处，机会式清理（DW-007） |
| **B** 参数校验失败状态码 | 统一 **HTTP 400**（`ResponseEntity.status(BAD_REQUEST)`），不再走 HTTP 200 + body code=400 | 否则网关/监控统计 4xx 会漏计；前端已按 `code≠0` 处理，不受影响 | **T-0001**（后端行为变更） |
| **C** `@OpLog` 覆盖率 | 所有对外接口必须标；只读接口显式 `recordParams=false` | 现缺口在 OperationLogController / UserController，日志有断点 | **T-0002**（纯增量、低风险） |
| **D** API 前缀 | 新接口一律 `/api/v1/**`；`/api/users` 认定为遗留，新增不得模仿 | 改它要同步前端，收益低于成本 | 不改 |
| **E** 依赖注入 | 默认 `@RequiredArgsConstructor`；需 `@Qualifier` 或有构造逻辑时手写构造器，**必须在字段上注释原因** | ChatService / LlmKeyCipher 有技术理由，应写成例外条款而非随意 | 不改 |
| **F** 集成层边界 | 允许 `integration.*` 依赖 `modules.*` 的 **entity / mapper**；**禁止**依赖 service / controller | 彻底解耦需抽 domain 层，成本高；先划红线防扩散 | 架构债 P2（DW-006） |
| **G** 知识库鉴权 | 写操作（上传 / 删除 / 重切）必须 `requireAdmin()` | 全站共享数据任何登录用户可删，与 LLM 工作台不一致 | **T-0003（P1）** |
| **H** 删除语义 | 审计对象（文件、文献、切片）软删 `status=DELETED`；用户私产（会话、消息）物理删 | 两类数据生命周期不同，混用才是不一致的根源 | 不改 |
| **I** 事务边界 | 同一请求内多表写必须 `@Transactional`；先落盘再写库不进事务，须有清理或补偿 | 现 ChatService 中途失败会留「用户消息在、助手消息不在」的中间态 | **T-0004（P1）** |
| **J** 提交信息 | `type(T-xxxx): 中文`，type ∈ feat / fix / docs / chore / refactor / test | 三种写法并存，取最严格的一种 | 不改（新提交起生效） |

### A. 取当前用户：`@AuthenticationPrincipal` vs `SecurityUtils`
- 写法 1：`src/main/java/com/winston/ailegaladvisor/modules/auth/controller/AuthController.java:56` — `me(@AuthenticationPrincipal LoginUserDetails principal)`
- 写法 2：`modules/chat/controller/ChatController.java:58`、`modules/file/controller/FileController.java:49`、`modules/knowledge/controller/LawKnowledgeController.java:42` — `SecurityUtils.requireLoginUser()`
- 影响：7 个 controller 中只有 `AuthController` 的 1 个方法用注解；`@AuthenticationPrincipal` 依赖 Security 过滤器链已放行，`requireLoginUser()` 则在方法内再显式判空并抛 401（多一层防御），两种写法的错误处理路径不同。

### B. 参数校验失败的 HTTP 状态：200 vs 400
- 写法 1：`common/exception/GlobalExceptionHandler.java:44-58` — `handleMethodArgumentNotValid` 返回 `Result`（默认 HTTP 200，body `code=400`）
- 写法 2：`common/exception/GlobalExceptionHandler.java:25-30` — `BusinessException(400)` 返回 `ResponseEntity`（HTTP 400），同类还有 `:66-71` 上传超限
- 影响：前端 `frontend/src/utils/request.ts:44-70` 两条分支都得处理；网关/监控按 HTTP 状态统计 4xx 会漏计校验失败。

### C. `@OpLog` 覆盖率：全量标注 vs 漏标
- 写法 1：`modules/file/controller/FileController.java:43,55,64,72,80` — 每个方法都标
- 写法 2：`modules/oplog/controller/OperationLogController.java:30-32`、`modules/user/controller/UserController.java:32-41` — 未标注
- 影响：操作日志有断点，无法声称"所有接口都留痕"。

### D. API 版本前缀：`/api/v1/**` vs `/api/**`
- 写法 1：`modules/auth/controller/AuthController.java:29`、`modules/chat/controller/ChatController.java:46` — `/api/v1/...`
- 写法 2：`modules/user/controller/UserController.java:26` — `/api/users`，前端对应 `frontend/src/api/user.ts:18`
- 影响：`/api/users` 是脚手架遗留，未随其他模块升版。

### E. 依赖注入：`@RequiredArgsConstructor` vs 手写构造器
- 写法 1：`modules/file/service/FileService.java:40-43`、`modules/llmconfig/service/LlmProviderService.java:36-44`（全仓 29 处 `@RequiredArgsConstructor`）
- 写法 2：`modules/chat/service/ChatService.java:63-80`（8 个依赖手写构造器，因需要 `@Qualifier("chatStreamExecutor")`）、`integration/llm/LlmKeyCipher.java:30-32`（单依赖也手写）
- 影响：新人不知道默认用哪种；`ChatService` 的写法有技术理由，可作为"例外条款"的来源。

### F. 集成层边界：自述"只放 AI 能力" vs 实际反向依赖业务实体
- 写法 1（项目自述）：`项目介绍书.md:121` — "AI 独立集成层：LLM、RAG、存储均放在 `integration.*`，换厂商少改业务代码"
- 写法 2（代码事实）：`integration/llm/LlmProviderRegistry.java:8-9` import `modules.llmconfig.entity.LlmProvider` / `mapper.LlmProviderMapper`；`integration/rag/KnowledgeRagStore.java:6-7` import `modules.knowledge.entity.LawChunkRecord` / `mapper.LawChunkMapper`
- 影响：集成层反向依赖业务模块，无法单独抽出成为可复用组件；也导致 `integration` 的改动会牵动业务表结构。

### G. 管理接口鉴权强度：`requireAdmin()` vs 仅 `requireLoginUser()`
- 写法 1：`modules/llmconfig/controller/LlmProviderController.java:61,69,79,87,96,104` — 全部 `SecurityUtils.requireAdmin()`
- 写法 2：`modules/knowledge/controller/LawKnowledgeController.java:70,86-88` — 删除/上传只要登录；`modules/knowledge/service/LawKnowledgeService.java:192-195` 注释"学习项目：登录用户可管理知识库；后续可加管理员角色"
- 影响：知识库是全站共享数据，任何普通用户可删除，风险等级与 LLM 工作台不一致。

### H. 删除语义：软删 vs 硬删
- 写法 1：`modules/file/service/FileService.java:134-137`（`status=DELETED`）、`modules/knowledge/service/LawKnowledgeService.java:196-198`（文献软删）、`:245-253`（切片软删）
- 写法 2：`modules/chat/service/ChatService.java:105-111` — 消息 `delete(wrapper)` + 会话 `deleteById` 物理删除
- 影响：审计与数据恢复策略无法统一；会话删了以后材料如何追溯也没有统一口径（材料只解绑，见 `FileService.java:149-156`）。

### I. 事务边界：部分 service 标 `@Transactional` vs 多表写入无事务
- 写法 1：`modules/knowledge/service/LawKnowledgeService.java:88,166,189`、`modules/llmconfig/service/LlmProviderService.java:87,109,125,132` — 写方法标 `@Transactional`
- 写法 2：`modules/chat/service/ChatService.java:123-150,323-375` — 一次请求写 `chat_message` + `chat_session`，未加事务；`modules/file/service/FileService.java:50-90` 先落盘再写库，也不在事务内
- 影响：中途失败会留下"用户消息已落库、助手消息未落库"的中间态；需要甲方明确事务边界规则（含跨存储操作能否进事务）。

### J. 提交信息格式：`type: 中文` vs 无前缀 vs 带任务号
- 写法 1：`git log` 中 `1a34f8d docs: …`、`45c255d fix: …`、`d5f332f feat: …` 为主流
- 写法 2：`7e5ea3d new`、`894c907 第二次调整 引入数据库，修改配置文件格式 更新学习内容`、`cdf9cf0 测试push` — 无 type 前缀
- 写法 3（团队规则）：`AGENTS.md` 硬规则写 `feat(T-0001): 一句话`
- 影响：三种写法并存；v1.0 已裁决见上表 J 项，新提交一律带任务号。

---

## 例外条款

以下情况**允许偏离**正文条款，但必须留下痕迹：

| 场景 | 允许的偏离 | 必须做 |
|---|---|---|
| 需要 `@Qualifier` 或构造期逻辑 | 手写构造器代替 `@RequiredArgsConstructor` | 在字段或构造器上注释一句原因（参考 `ChatService.java:56-61` 的 `@Qualifier("chatStreamExecutor")`） |
| `integration.*` 需要读业务表的 entity / mapper | 依赖 `modules.*.entity` / `modules.*.mapper` | 禁止依赖 `modules.*.service` / `controller`；新增此类依赖时记 `ledger.md` |
| 二进制下载、SSE 流式 | 不返回 `Result<T>` | 按 2.6 的既定形态实现 |

## 规范变更记录

| 版本 | 日期 | 变更 |
|---|---|---|
| v1.0 | 2026-11-19 | 从代码反推得到 39 条；10 项内部不一致完成裁决（A–J），新增 8.5、例外条款；B/G/I 转为任务 T-0001 / T-0003 / T-0004，C 转为 T-0002 |
