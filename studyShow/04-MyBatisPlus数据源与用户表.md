# 04 · MyBatis-Plus 数据源与用户表

## 一、总览

### 1.1 目标

把后端接到本地 MySQL：建库建表、配置数据源、用 **MyBatis-Plus** 完成最小用户增查联调。

### 1.2 技术选型

| 项 | 选择 | 说明 |
|----|------|------|
| 数据库 | MySQL 9.x（本机 Homebrew） | 库名 `ai_legal_advisor` |
| ORM | MyBatis-Plus | 国内主流；本项目为 Spring Boot 4 |
| 依赖 | `mybatis-plus-spring-boot4-starter` + `mybatis-plus-jsqlparser` | 版本 3.5.17 |
| 配置格式 | `application.yml` | 由 properties 迁移而来 |
| 测试表 | `sys_user` | 避免 MySQL 保留字 `user` |

### 1.3 完成后结构

```text
src/main/java/com/winston/ailegaladvisor/
├── AiLegalAdvisorApplication.java   # @MapperScan
├── entity/User.java
├── mapper/UserMapper.java           # BaseMapper<User>
└── controller/UserController.java   # /api/users
src/main/resources/
├── application.yml
└── db/schema.sql
```

---

## 二、依赖

### 2.1 类型：Maven

在 `pom.xml` 增加（已有 `mysql-connector-j`）：

```xml
<dependency>
  <groupId>com.baomidou</groupId>
  <artifactId>mybatis-plus-spring-boot4-starter</artifactId>
  <version>3.5.17</version>
</dependency>
<dependency>
  <groupId>com.baomidou</groupId>
  <artifactId>mybatis-plus-jsqlparser</artifactId>
  <version>3.5.17</version>
</dependency>
```

> Spring Boot 4 要用 `mybatis-plus-spring-boot4-starter`，不是 boot2/boot3 那个坐标。

---

## 三、建库建表

### 3.1 类型：SQL 脚本

文件：`src/main/resources/db/schema.sql`

```bash
mysql --protocol=TCP -h127.0.0.1 -P3306 -uroot -p123456 < src/main/resources/db/schema.sql
```

**预期**：存在库 `ai_legal_advisor`、表 `sys_user`（字段含 `id/username/password/nickname/created_at/updated_at`）。

> MyBatis-Plus **不会自动建表**（不像 JPA 的 `ddl-auto`），表结构以 SQL 为准。

---

## 四、配置（YAML）

### 4.1 类型：数据源 + MP

文件：`src/main/resources/application.yml`

要点：

- `spring.datasource.*` 指向本地库
- `mybatis-plus.configuration.map-underscore-to-camel-case=true`：下划线列 ↔ 驼峰字段
- `id-type: auto`：数据库自增主键

properties → yml 只是格式迁移，键名层级对应即可。

---

## 五、代码分层

### 5.1 类型：实体

`User` + `@TableName("sys_user")` + `@TableId(type = IdType.AUTO)`。

### 5.2 类型：Mapper

```java
@Mapper
public interface UserMapper extends BaseMapper<User> {
}
```

启动类：

```java
@MapperScan("com.winston.ailegaladvisor.mapper")
```

### 5.3 类型：测试接口

| 方法 | 路径 | 作用 |
|------|------|------|
| GET | `/api/users` | 列表 |
| POST | `/api/users` | 新建（body: username/password/nickname） |

本阶段直接注入 `UserMapper`，未单独拆 Service（脚手架最小闭环）。

---

## 六、启动与验证

### 6.1 类型：JDK

本项目 Spring Boot 4.1 需要 **JDK 17+**。本机若默认是 Java 11，需指定：

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@23/libexec/openjdk.jdk/Contents/Home
export PATH="$JAVA_HOME/bin:$PATH"
./mvnw spring-boot:run
```

相关踩坑见 [Bug 04](./bugSaveReview/04-JAVA_HOME-and-JDK-version.md)。

### 6.2 类型：接口验证

```bash
curl -s -X POST http://localhost:8080/api/users \
  -H 'Content-Type: application/json' \
  -d '{"username":"demo","password":"123456","nickname":"测试用户"}'

curl -s http://localhost:8080/api/users
```

---

## 七、与 JPA 的对比（选型附记）

| | MyBatis-Plus | Spring Data JPA |
|--|--------------|-----------------|
| 国内流行度 | 很高 | 常见于国际教程 |
| 建表 | 手写 SQL | 可用 `ddl-auto` |
| SQL 控制 | 强 | 复杂 SQL 相对弱 |
| 本项目 | ✅ 已采用 | 未使用 |

---

## 八、本章进度清单

| 项 | 状态 |
|----|------|
| MyBatis-Plus 依赖 | ✅ |
| schema.sql 建库建表 | ✅ |
| application.yml 数据源 | ✅ |
| User / Mapper / Controller | ✅ |
| 增查接口联调 | ✅ |
