# 06 · Iter-0 工程规范补齐

## 一、总览

### 1.1 目标

把脚手架补成「能高效联调」的基线：统一响应、校验、全局异常、跨域、接口文档；前端 axios + Vite 代理 + 基础目录。

### 1.2 完成后能力

| 能力 | 说明 |
|------|------|
| 统一响应 | `{ code, message, data }`，成功 `code=0` |
| 参数校验 | `@Valid` + validation 注解 |
| 全局异常 | 业务 / 校验 / 未知异常统一 JSON |
| 跨域 | 允许 `http://localhost:5173` |
| API 文档 | Swagger UI（springdoc） |
| 前端联调 | `/api` 代理到 `8080`，首页可测用户接口 |

---

## 二、后端依赖

```xml
spring-boot-starter-validation
springdoc-openapi-starter-webmvc-ui  <!-- 3.0.3，适配 Boot 4 -->
hutool-all                           <!-- 5.8.38，常用工具库 -->
```

---

## 三、包结构

```text
com.winston.ailegaladvisor
├── common
│   ├── result      # Result / ResultCode
│   └── exception   # BusinessException / GlobalExceptionHandler
├── config          # CorsConfig / OpenApiConfig
└── modules.user
    ├── controller / service / mapper / entity / dto
```

---

## 四、前端依赖与目录

| 依赖 | 用途 |
|------|------|
| `axios` | HTTP |
| `@vueuse/core` | 组合式工具（后续页面可用） |

```text
frontend/src
├── api/user.ts
├── utils/request.ts
├── views/HomeView.vue
├── components/
└── router/   # / → HomeView
```

`vite.config.ts` 代理：

```ts
server: {
  proxy: { '/api': { target: 'http://localhost:8080', changeOrigin: true } }
}
```

---

## 五、常用地址

| 地址 | 说明 |
|------|------|
| http://localhost:8080/api/users | 用户接口 |
| http://localhost:8080/swagger-ui.html | 接口文档 |
| http://localhost:5173/ | 前端联调页 |

启动后端记得 JDK 17+：

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@23/libexec/openjdk.jdk/Contents/Home
./mvnw spring-boot:run
```

---

## 六、验收清单

| 项 | 状态 |
|----|------|
| Result 包装列表/创建 | ✅ |
| 空用户名返回 400 统一结构 | ✅ |
| Swagger 可打开 | ✅ |
| 前端代理 + Home 页 | ✅ |
| 模块化包结构 | ✅ |

## 七、下一步

进入 **Iter-1 账号体系**（Security + JWT + 登录注册页）。详见 [05 系统迭代计划](./05系统迭代计划.md)。
