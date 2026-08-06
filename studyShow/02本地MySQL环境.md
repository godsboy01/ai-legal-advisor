# 02 · 本地 MySQL 环境

## 一、总览

### 1.1 目标

确认本机已安装 MySQL，并能启动服务、查询版本；落地业务库 `ai_legal_advisor` 与 Spring Boot 数据源（MyBatis-Plus）。

### 1.2 适用场景

- macOS + Homebrew 安装的 MySQL
- 项目后端依赖：`mysql-connector-j` + `mybatis-plus-spring-boot4-starter`

---

## 二、检查是否已安装

### 2.1 类型：环境探测

```bash
which mysql
mysql --version
```

**预期**：能打印可执行路径与版本号。若 `command not found`，需先安装（Homebrew 示例）：

```bash
brew install mysql
```

---

## 三、启停服务（Homebrew）

### 3.1 类型：服务管理

```bash
brew services start mysql      # 启动
brew services stop mysql       # 停止
brew services restart mysql    # 重启
brew services list             # 查看服务状态
```

**预期**：`brew services list` 中 MySQL 状态为 `started`。

---

## 四、查询版本

### 4.1 类型：版本确认

**命令行：**

```bash
mysql --version
```

**进入 MySQL 后执行 SQL：**

```sql
SELECT VERSION();
```

或：

```sql
SHOW VARIABLES LIKE 'version';
```

---

## 五、业务库与数据源落地

### 5.1 类型：建库建表

脚本位置：`src/main/resources/db/schema.sql`（**全量建表**：用户 / 会话 / 日志 / 材料 / 知识库 / LLM）

```bash
mysql -uroot -p123456 < src/main/resources/db/schema.sql
```

存量增量脚本说明见 `src/main/resources/db/README.md`。

会创建：

- 数据库：`ai_legal_advisor`
- 表：`sys_user`（测试用用户表）

### 5.2 类型：Spring Boot 数据源

配置文件：`src/main/resources/application.yml`

```yaml
spring:
  datasource:
    url: jdbc:mysql://localhost:3306/ai_legal_advisor?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&allowPublicKeyRetrieval=true&useSSL=false
    username: root
    password: 123456
    driver-class-name: com.mysql.cj.jdbc.Driver

mybatis-plus:
  configuration:
    map-underscore-to-camel-case: true
  global-config:
    db-config:
      id-type: auto
```

访问层：MyBatis-Plus（`User` + `UserMapper` + `UserController`）。完整步骤见 [04 MyBatis-Plus 数据源与用户表](./04-MyBatisPlus数据源与用户表.md)。

测试接口：

- `GET /api/users`
- `POST /api/users`

> 配置已从 `application.properties` 迁移为 `application.yml`（内容等价，层级写法）。

---

## 六、英语提问对照（学习附记）

| 口语 / 不完整说法 | 更自然的英文 |
|------------------|--------------|
| check code of mysql's version | How do I check the MySQL version? |
| enable local mysql service | How do I start the local MySQL service? |

---

## 七、本章进度清单

| 项 | 状态 |
|----|------|
| 本机 MySQL 安装检查 | ✅ 已做过探测 |
| 服务启停命令 | ✅ 已记录 |
| 业务库创建与数据源落地 | ✅ 已完成（MyBatis-Plus + `sys_user`） |
