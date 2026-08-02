# 08 · Iter-2/3 咨询会话与流式 LLM

## 一、总览

### 1.1 目标

- **Iter-2**：多会话咨询、消息落库、非流式回复  
- **Iter-3**：SSE 流式输出；支持 OpenAI 兼容大模型；无 Key 时 Mock  

### 1.2 数据表

- `chat_session`：用户会话  
- `chat_message`：消息（`role` / `content` / `status`）  

脚本：`src/main/resources/db/schema_v3_chat.sql`

---

## 二、后端接口

| 方法 | 路径 | 说明 |
|------|------|------|
| GET | `/api/v1/sessions` | 会话列表 |
| POST | `/api/v1/sessions` | 新建会话 |
| GET | `/api/v1/sessions/{id}/messages` | 历史消息 |
| POST | `/api/v1/sessions/{id}/messages` | 非流式发送 |
| POST | `/api/v1/sessions/{id}/messages/stream` | SSE 流式发送 |

LLM 集成：`integration.llm`（`RoutingLlmClient` → Mock / `LangChain4jLlmClient`）。

---

## 三、配置真实模型

```bash
# 推荐：DeepSeek 专用变量（见 application-dev.yml）
export DEEPSEEK_API_KEY=sk-xxx
# 兼容旧变量：LLM_API_KEY / LLM_BASE_URL / LLM_MODEL
./mvnw spring-boot:run                         # 默认 profile=dev
```

未设置 Key 时自动 Mock 流式回复。DeepSeek 依赖为 `langchain4j` + `langchain4j-open-ai`（OpenAI 兼容，无单独 deepseek 包）。

多环境配置：`application.yml`（公共）+ `application-dev.yml`（MySQL + DeepSeek）+ `application-test.yml`（H2）。

---

## 四、前端

- 主页面：`/` → `ChatView`（左侧会话 + 右侧对话）  
- Markdown：`markdown-it` 渲染助手回复  
- 流式：`fetch` + `ReadableStream` 消费 SSE  

---

## 五、验收

| 项 | 状态 |
|----|------|
| 建表 chat_session / chat_message | ✅ |
| 注册登录后可多会话 | ✅ |
| Mock 流式打字机效果 | ✅ |
| 失败消息 status=FAILED | ✅ |
| 前后端编译 / type-check | ✅ |

## 六、会话生命周期（产品壳）

| 行为 | 规则 |
|------|------|
| 新对话 | 仅切换空白态，**不落库** |
| 首条消息 | 此时才 `POST /sessions`，再建消息 |
| 删除 | `DELETE /api/v1/sessions/{id}` 硬删除会话+消息 |
| UI | DeepSeek 风格外壳：侧栏可完全隐藏（主区汉堡展开）、历史可删、空态欢迎、底部居中输入 |
| LLM | **LangChain4j** `OpenAiChatModel` / `OpenAiStreamingChatModel`（DeepSeek 等 OpenAI 兼容） |

## 七、LangChain4j 接入要点

- 依赖：`dev.langchain4j:langchain4j-open-ai`
- 有 `LLM_API_KEY` → `LangChain4jLlmClient`；否则 Mock
- `base-url` 会规范化为带 `/v1`（如 `https://api.deepseek.com/v1`）
- 业务仍只依赖 `LlmClient`，便于后续接 RAG / Tools

## 八、踩坑：SSE 完成后 Access Denied

现象：助手消息已落库、流式内容也返回了，但后端报 `AuthorizationDeniedException`，并伴随 `response is already committed`。

原因：Spring Security 6+ 默认也会拦截 `DispatcherType.ASYNC`；`SseEmitter.complete()` 触发异步分发时请求里已没有 JWT。

处理：在 `SecurityConfig` 中放行异步/错误分发：

```java
.dispatcherTypeMatchers(DispatcherType.ASYNC, DispatcherType.ERROR).permitAll()
```

## 九、流式输出体验要点

- 后端：`delta` 用 `TEXT_PLAIN` 推送；响应头关闭缓冲（`X-Accel-Buffering: no`）  
- 前端：`fetch` + `ReadableStream` 解析 SSE；`streamingContent` 独立渲染打字机效果  
- Vite 代理需 `timeout/proxyTimeout: 0`，否则 SSE 会被缓冲成“一次性出字”  
- 发送中不要因 `activeSessionId` 变化触发 `loadMessages`，否则会冲掉流式气泡  

## 十、下一步

- **Iter-4**：材料上传。见 [05 系统迭代计划](./05系统迭代计划.md)。
