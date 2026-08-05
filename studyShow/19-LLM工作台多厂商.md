# 19 · LLM 工作台（多厂商全局配置 + 对话切换）

> 管理员维护多家 OpenAI 兼容厂商；聊天页可选模型。用户级 BYOK（Phase B）已预留表，本期未接。

## 一、做了什么

| 项 | 落地 |
|----|------|
| 表 | `schema_v7_llm_provider.sql`：`llm_provider` + 预留 `user_llm_preference` |
| 加密 | `LlmKeyCipher` AES-GCM；`app.llm.crypto-key` |
| 工作台 API | CRUD / 设默认 / 连通测试（ADMIN）；options / presets（登录用户） |
| 调用 | `LlmGateway` + `OpenAiCompatClientFactory` 按 provider 缓存客户端 |
| 对话 | `SendMessageRequest.providerId`；前端模型下拉 |
| 兜底 | 库无启用项 → `app.llm` yml/环境变量；再无 → Mock |
| 前端 | `/workbench`（ADMIN）；Chat 侧栏入口 + 输入区模型选择 |

## 二、链路

```text
ADMIN 工作台保存厂商（Key 加密落库）
  → 聊天 options 列出启用项
  → stream 带 providerId
  → LlmProviderRegistry.resolve
  → OpenAiCompatClientFactory 缓存 Model
  → 流式 delta
```

## 三、本地建表

```bash
mysql -u root -p ai_legal_advisor < src/main/resources/db/schema_v7_llm_provider.sql
```

将某用户设为管理员（示例）：

```sql
UPDATE sys_user SET role = 'ADMIN' WHERE username = '你的用户名';
```

## 四、如何配通义千问

1. 开通阿里云百炼 / DashScope，拿到 API Key  
2. 工作台选厂商「通义千问」  
3. Base URL：`https://dashscope.aliyuncs.com/compatible-mode`（系统会补 `/v1`）  
4. 模型：如 `qwen-plus`  
5. 测试连通 → 启用 → 聊天页切换  

DeepSeek / Moonshot / OpenAI 同理（OpenAI 兼容）。

## 五、配置

```yaml
app:
  llm:
    crypto-key: ${LLM_CRYPTO_KEY:${JWT_SECRET:}}
    # 以下仍为无库配置时的兜底
    base-url: ...
    api-key: ...
    model: ...
```

## 六、验收

1. ADMIN 可新增 DeepSeek + 千问并测试  
2. USER 打不开 `/workbench`，但可选已启用模型  
3. 切换模型后日志可见不同 `model=`  
4. 响应与 OpLog 无明文 apiKey  

## 七、Phase B 预留

- 表 `user_llm_preference` 已建，未接 API  
- 后续可加 `user_llm_credential` 实现 BYOK  
