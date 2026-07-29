# 02 · 本地 MySQL 环境

## 一、总览

### 1.1 目标

确认本机已安装 MySQL，并能启动服务、查询版本，为后续 Spring Boot 数据源配置做准备。

### 1.2 适用场景

- macOS + Homebrew 安装的 MySQL
- 项目后端依赖：`mysql-connector-j`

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

## 五、与本项目的衔接

配置文件：`src/main/resources/application.properties`

后续典型数据源示例：

```properties
spring.datasource.url=jdbc:mysql://localhost:3306/ai_legal_advisor?useSSL=false&serverTimezone=UTC&characterEncoding=utf8
spring.datasource.username=root
spring.datasource.password=your_password
```

> 数据库名、账号密码按本机实际修改；首次使用需先 `CREATE DATABASE`。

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
| 业务库创建与数据源落地 | ⏳ 未开始 |
