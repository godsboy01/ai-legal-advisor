# 07 · Iter-1 账号体系（JWT）

## 一、总览

### 1.1 目标

完成注册 / 登录 / 当前用户查询；业务接口需 Bearer Token；前端登录注册页 + 路由守卫 + Pinia 持久化。

### 1.2 关键能力


| 能力   | 说明                                      |
| ---- | --------------------------------------- |
| 注册   | `POST /api/v1/auth/register`，密码 BCrypt  |
| 登录   | `POST /api/v1/auth/login`，返回 JWT        |
| 当前用户 | `GET /api/v1/auth/me`                   |
| 鉴权   | 除认证与 Swagger 外均需登录                      |
| 前端   | `/login` `/register`，token 持久化，401 跳转登录 |


---

## 二、后端依赖

```xml
spring-boot-starter-security
jjwt-api / jjwt-impl / jjwt-jackson  <!-- 0.12.6 -->
```

---

## 三、表结构变更

`sys_user` 增加：

- `status`：1 启用 / 0 禁用  
- `role`：默认 `USER`  
- `password` 扩为 255，存 BCrypt

脚本：

- 全量：`src/main/resources/db/schema.sql`  
- 存量升级：`src/main/resources/db/schema_v2_auth.sql`

> Iter-0 明文密码用户：首次用正确明文登录时会自动升级为 BCrypt（如 `çç/123456`）。

---



## 四、前端要点


| 项   | 位置                                               |
| --- | ------------------------------------------------ |
| 持久化 | `pinia-plugin-persistedstate` + `stores/user.ts` |
| 请求头 | `utils/request.ts` 自动带 `Authorization`           |
| 守卫  | `router/index.ts`：`requiresAuth`                 |


---



## 五、联调步骤

```bash
# 后端
export JAVA_HOME=/opt/homebrew/opt/openjdk@23/libexec/openjdk.jdk/Contents/Home
./mvnw spring-boot:run

# 前端
cd frontend && nvm use 22 && npm run dev
```

浏览器：[http://localhost:5173/login](http://localhost:5173/login)

Swagger：[http://localhost:8080/swagger-ui.html](http://localhost:8080/swagger-ui.html) （Authorize 填 Bearer token）

---



## 六、验收


| 项                             | 状态  |
| ----------------------------- | --- |
| 无 token 访问 `/api/users` → 401 | ✅   |
| 注册 + 登录拿 token                | ✅   |
| `/api/v1/auth/me`             | ✅   |
| 带 token 访问用户列表                | ✅   |
| 前端 type-check                 | ✅   |




## 七、下一步

**Iter-2**：咨询会话（非流式）。见 [05 系统迭代计划](./05系统迭代计划.md)。