# 13 · 波次 B · LangChain4j 用法加深

> 承接 [10 系统加固方案](./10-系统加固方案.md) 第四节；在波次 A 稳流式生命周期之后，把「每次 new 模型 / 手写拼 Prompt / 上下文失控」收掉。

## 一、做了什么

| 项 | 落地 |
|----|------|
| Model 单例 | `LlmModelConfig` → `LlmModelBeans`（ChatModel + StreamingChatModel） |
| 客户端复用 | `LangChain4jLlmClient` 注入 Beans，禁止请求内 builder |
| 上下文组装 | `SessionPromptAssembler`：DB 真相 + `MessageWindowChatMemory` 条数窗 |
| 字符预算 | `maxContextChars` 从新到旧裁剪最旧轮次 |
| 输入上限 | `maxUserChars`（Service 校验，超限 400） |
| 输出上限 | `maxTokens` 写入模型 Builder |

**暂未做（方案里标可选）**：AI Services `@AiService` / `TokenStream`；自定义 MySQL `ChatMemoryStore`（当前每轮从 DB 重建即可）。

## 二、关键文件

```text
integration/llm/LlmModelConfig.java      # 单例初始化
integration/llm/LlmModelBeans.java       # 持有两个 Model
integration/llm/LlmProperties.java       # max-* 配置项
integration/llm/LangChain4jLlmClient.java
modules/chat/support/SessionPromptAssembler.java
modules/chat/service/ChatService.java    # 校验 + 调用 Assembler
application.yml                          # max-user-chars 等默认值
```

## 三、配置（`app.llm`）

| 键 | 默认 | 含义 |
|----|------|------|
| `max-user-chars` | 8000 | 单条用户输入上限 |
| `max-history-messages` | 20 | Memory 条数窗口 |
| `max-context-chars` | 16000 | 送模上下文总字符预算 |
| `max-tokens` | 2048 | 模型输出上限 |

## 四、验收对照

- 启动日志出现：`【学习】LLM Model 单例初始化完成`（有 Key 时）或「跳过…使用 Mock」
- 发送超过 `max-user-chars` → 400「消息过长…」
- 超长历史会话：Assembler 丢最旧，请求体不会无限膨胀

## 五、和波次 A / C 的关系

- A：停得住、不双发、线程有界  
- **B（本波）**：模型复用、上下文可控、费用与超时风险下降  
- C：限流、MDC、生产密钥分层  

下一波按方案第五节推进即可。
