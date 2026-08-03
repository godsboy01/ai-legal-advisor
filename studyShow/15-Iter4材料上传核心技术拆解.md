# 15 · Iter-4 材料上传：核心技术拆解（学习笔记）

> 对应 [05 系统迭代计划](./05系统迭代计划.md) Iter-4。  
> **本文先讲「要掌握什么」**，代码落地可对照本文逐步实现。上传是「用户侧内容」入口，也是后续 Iter-5 RAG / 合同分析的前置。

---

## 一、Iter-4 要解决什么

当前能力：用户能**打字咨询**，模型只看到文字历史。

缺口：法律场景里用户往往有**合同 PDF、聊天截图、证据照片**——这些才是分析对象。

```text
Iter-2/3：文本进会话 ──► LLM
Iter-4  ：文件挂会话 ──►（可选）抽文本 ──► 再进 LLM
Iter-5  ：法规库检索 ──► 与材料/问题一起进 LLM
```

**产品验收一句话：**  
「我能把合同挂到当前会话，列表可见、仅本人可访问；后续提问时系统知道这份材料属于哪次咨询。」

---

## 二、技术全景（先建立地图）

```text
浏览器 Element Plus Upload
        │  multipart/form-data
        ▼
Spring MultipartFile 接收
        │  校验类型/大小/归属
        ▼
StoragePort（存储抽象）
   ├─ 简化：本地 uploads/ + 相对路径
   └─ 进阶：MinIO / 阿里云 OSS
        │
        ▼
MySQL user_file（元数据：谁的、挂哪个会话、原名、MIME、大小、存储键）
        │
        ▼（可选增强）
TextExtractor（PDF/纯文本抽取）→ 摘要进 Prompt / 或落 extracted_text
```

你要掌握的不是「调一个 Upload 组件」，而是下面 **7 块积木**。

---

## 三、核心技术拆解（建议按序学）

### 3.1 HTTP 文件上传协议：`multipart/form-data`

**思想：** 文件不是 JSON 字符串，而是表单里的二进制 part。

| 对比 | 普通发消息 | 上传文件 |
|------|------------|----------|
| Content-Type | `application/json` | `multipart/form-data; boundary=...` |
| 前端 | `JSON.stringify` | `FormData` + `file` 字段 |
| 后端 | `@RequestBody` | `@RequestParam("file") MultipartFile` |

**要掌握：**

1. 为什么不能把大 PDF 当 Base64 塞进现有 SSE JSON（体积、内存、超时）  
2. `FormData.append('file', file)` 与 `append('sessionId', id)` 如何共存  
3. axios / fetch 上传时**不要**手动设 `Content-Type`（让浏览器带 boundary）

**和本项目关系：** 现有 `streamMessage` 走 JSON；上传必须**新接口**，不要硬塞进 SSE。

---

### 3.2 Spring 文件接收：`MultipartFile` + 上传限制

**思想：** 框架先把 part 落到临时区，业务再决定存哪、存多久。

**配置要点（application.yml）：**

```yaml
spring:
  servlet:
    multipart:
      max-file-size: 10MB      # 单文件
      max-request-size: 12MB   # 整次请求
```

**Controller 形态（概念）：**

```text
POST /api/v1/files
  - file: MultipartFile
  - sessionId: Long（可选，挂咨询会话）
→ 校验 → 存盘/OSS → 写 user_file → 返回 FileResponse
```

**要掌握：**

1. `MultipartFile.getOriginalFilename()` / `getContentType()` / `getSize()` / `getInputStream()`  
2. 空文件、无扩展名、伪装 MIME（只信扩展名不够，需白名单 + 魔数可选）  
3. 全局异常：超限时 Spring 抛 `MaxUploadSizeExceededException`，要在 `GlobalExceptionHandler` 映射成友好 400  

---

### 3.3 安全与校验（法律产品必做）

**思想：** 上传面是攻击面——恶意文件、越权下载、路径穿越。

| 风险 | 做法 |
|------|------|
| 任意类型上传 | 白名单：`pdf` / `png` / `jpg` / `jpeg` / `txt`（前期可再窄） |
| 超大文件拖垮盘 | 大小上限 + 用户配额（可选：每用户总容量） |
| `../../etc/passwd` 式路径 | **禁止**用原始文件名当存储路径；用 `UUID + 后缀` |
| 越权看别人的合同 | 所有下载/列表：`user_id = 当前用户`；会话挂载要 `requireOwnedSession` |
| 病毒/木马 | 学习项目可暂缓；生产需扫描或只存对象存储 + 不执行 |

**和现有能力衔接：**

- 鉴权：已有 JWT，上传接口必须 `authenticated`  
- 会话归属：复用 `ChatService.requireOwnedSession` 同一套思想  
- 限流：可对 `POST /files` 做每用户每分钟次数限制（波次 C 的 RateLimit 可扩展）

---

### 3.4 存储抽象：`StoragePort`（本地 → OSS）

**思想：** 业务只认「存进去拿到 storageKey，用 key 再取出来」；磁盘还是云，可替换。

```text
interface FileStorage {
  StoredObject store(InputStream in, String suffix, String contentType);
  InputStream open(String storageKey);
  void delete(String storageKey);
}
```

| 阶段 | 实现 | 学习收益 |
|------|------|----------|
| 简化版（Iter-4 必做） | 本地目录 `uploads/{yyyy/MM}/{uuid}.pdf` | 理解路径、权限、.gitignore |
| 进阶版 | MinIO / 阿里云 OSS | 理解对象存储、预签名 URL、公网/私有桶 |

**要掌握：**

1. **元数据在 DB，字节在存储**：库里不存 BLOB（除非极小 demo）  
2. `.gitignore` 忽略 `uploads/`，仓库不进用户合同  
3. 生产密钥：OSS AccessKey 只走环境变量（对齐波次 C 的 prod 习惯）

---

### 3.5 数据模型：`user_file` 表

**思想：** 文件是一等业务实体，和「消息」分开；通过 `session_id` 可选关联。

建议字段（落地时写成 `schema_v5_file.sql`）：

| 字段 | 含义 |
|------|------|
| `id` | 主键 |
| `user_id` | 归属用户（强约束） |
| `session_id` | 可选，挂到某次咨询 |
| `original_name` | 用户看到的原名 |
| `content_type` | MIME |
| `size_bytes` | 大小 |
| `storage_key` | 存储侧唯一键（路径或 object key） |
| `sha256` | 可选，去重/完整性 |
| `status` | `ACTIVE` / `DELETED` |
| `created_at` | 时间 |

**关系：**

```text
sys_user 1───* user_file *───? chat_session
                    │
                    └──（后续）extracted_text / 向量切片
```

**要掌握：** 删除会话时文件怎么办？三种策略选一种并写进文档：

1. 会话删、文件保留（可再挂别的会话）  
2. 会话删、仅解绑 `session_id=null`  
3. 会话删、级联删文件（简单，但可能误伤）  

学习项目推荐：**先解绑，提供单独删文件接口**。

---

### 3.6 下载与预览：流式写出 + 权限

**思想：** 下载也是受保护资源，不能用「知道 UUID 就能匿名下」。

```text
GET /api/v1/files/{id}/content
  → 校验登录 + user_id
  → FileStorage.open(key)
  → response OutputStream 写回
  → Content-Disposition: attachment; filename="..."
```

**要掌握：**

1. `Resource` / `InputStreamResource` 与 `produces`  
2. 中文文件名：`URLEncoder` / RFC 5987 `filename*`  
3. 预览 PDF：前端可用新窗口打开带 Token 的 URL，或 blob URL（axios arraybuffer）  
4. **不要**把本地绝对路径拼进静态资源目录直接暴露（易越权）

---

### 3.7 与对话链路的衔接（为 Iter-5 铺路）

**思想：** Iter-4 最小闭环只需「存 + 挂 + 列表」；「让模型读到文件」是下一小步。

| 阶段 | 能力 | 技术点 |
|------|------|--------|
| 4.0 必做 | 上传、列表、删除、挂 session | Multipart + Storage + 表 |
| 4.1 增强 | PDF/TXT 抽文本，提问时拼进 Prompt | PDFBox / 纯文本读取；注意 `maxContextChars` |
| 4.2 增强 | 图片 OCR（可选） | 第三方 OCR；成本高，可后置 |
| 5.x | 材料切片进向量库 | 与法规 RAG 同一套 Embedding |

**和现有 `SessionPromptAssembler` 的关系：**

```text
assemble(sessionId)
  = 历史 SUCCESS 消息（已有）
  +（可选）本会话 ACTIVE 文件的 extracted_text 摘要
```

摘要也要截断，避免一份 50 页合同撑爆上下文（波次 B 已有字符预算思想）。

---

## 四、前端技术点（Element Plus Upload）

**要掌握：**

1. `<el-upload :http-request="customUpload">` 自定义请求（便于带 JWT）  
2. `before-upload`：前端先拦类型/大小（后端仍要再验）  
3. 上传进度：`on-progress`（体验）  
4. 会话维度：当前 `activeSessionId` 为空时——要么禁止上传，要么先懒建会话（与「首条消息才建会话」产品规则对齐）  
5. 列表：文件名、大小、上传时间、删除；点击预览/下载  

**产品规则建议（与现有 Chat 一致）：**

- 空白「新对话」未落库前：上传按钮禁用，或提示「先发一条消息 / 先创建会话」  
- 已有 `sessionId`：上传自动 `sessionId=当前会话`

---

## 五、模块与包结构建议（对齐本仓库）

```text
modules/file/
  controller/FileController.java
  service/FileService.java
  entity/UserFile.java
  mapper/UserFileMapper.java
  dto/FileResponse.java
integration/storage/
  FileStorage.java          # 接口
  LocalFileStorage.java     # 本地实现
  StorageProperties.java    # app.storage.*
```

配置示例：

```yaml
app:
  storage:
    type: local
    local-dir: ${STORAGE_LOCAL_DIR:uploads}
    max-file-size-mb: 10
    allowed-content-types:
      - application/pdf
      - image/png
      - image/jpeg
      - text/plain
```

---

## 六、接口草案（落地对照表）

| 方法 | 路径 | 说明 |
|------|------|------|
| POST | `/api/v1/files` | 上传（multipart）；可选 `sessionId` |
| GET | `/api/v1/files` | 我的文件列表；可选 `?sessionId=` |
| GET | `/api/v1/files/{id}` | 元数据 |
| GET | `/api/v1/files/{id}/content` | 下载/预览流 |
| DELETE | `/api/v1/files/{id}` | 逻辑删或硬删 |
| PATCH | `/api/v1/files/{id}/bind` | 绑定/换绑 session（可选） |

全部需登录；全部校验 `user_id`。

---

## 七、学习路径（建议 2～3 天）

| 顺序 | 学什么 | 怎么验收自己学会了 |
|------|--------|-------------------|
| Day1 上午 | multipart + MultipartFile + 大小限制 | Postman 上传 pdf 成功，超限有提示 |
| Day1 下午 | 本地 Storage + `user_file` 表 | 磁盘有文件、库有行、路径无中文乱码 |
| Day2 上午 | 鉴权与越权 | 用户 A 无法下用户 B 的 `fileId` |
| Day2 下午 | 前端 Upload + 列表 | Chat 页能挂当前会话 |
| Day3（可选） | PDF 抽文本进 Prompt | 「根据上传合同」回答明显用到正文片段 |

---

## 八、和已有加固的关系

| 已有能力 | Iter-4 怎么用 |
|----------|----------------|
| JWT | 上传/下载必须带 Token |
| OpLog | 记「上传文件」但**不要**把文件二进制写进 params；只记 fileId/原名/大小 |
| 限流 | 防刷上传配额 |
| MDC | `userId` + 可选 `fileId` 便于排查 |
| maxContextChars | 抽文本后进 Prompt 必须截断 |
| .gitignore / prod | `uploads/` 不进仓库；OSS 密钥环境变量 |

---

## 九、明确先不做（避免分心）

- 一上来上微服务拆「文件服务」  
- 未做权限就用 Nginx 直接暴露 uploads 目录  
- 无语料时同步开 Iter-5 向量库  
- 完整在线 Word 预览 / 协同编辑  
- 把整份合同 Base64 塞进每条 SSE 请求  

---

## 十、验收清单（实现完成后勾）

- [x] 登录用户可上传白名单类型文件（≤10MB）  
- [x] 元数据进 `user_file`，字节在 `uploads/`（`FileStorage` 本地实现）  
- [x] 可按 `sessionId` 过滤列表  
- [x] 仅本人可下载/删除  
- [x] 超限、非法类型返回明确 400  
- [x] Chat 页「上传材料」+ 会话文件条  

> 代码已落地（本地存储）。阿里云 OSS：实现 `FileStorage` 的 OSS 版并设 `app.storage.type=oss` 即可，业务层不用改。

## 十一、一句话记忆

> **Iter-4 = 受控的 multipart 入口 + 存储抽象 + 带归属的元数据表 +（可选）抽文本进已有 Prompt 管道。**  
> 先保证「文件安全地属于某用户/某会话」，再谈「模型读得懂文件」。

### 落地代码速查

| 角色 | 路径 |
|------|------|
| 表 | `db/schema_v5_file.sql` |
| 存储接口 | `integration/storage/FileStorage.java` |
| 本地实现 | `integration/storage/LocalFileStorage.java` |
| 业务 | `modules/file/service/FileService.java` |
| API | `modules/file/controller/FileController.java` |
| 前端 | `frontend/src/api/file.ts`、`ChatView.vue` |