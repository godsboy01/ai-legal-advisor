# AiLegalAdvisor

AI 法律顾问后端服务，基于 Spring Boot 构建，面向法律咨询相关场景提供 Web API 能力。

> 当前仓库为项目骨架，业务功能仍在建设中。

## 技术栈

| 技术 | 版本 / 说明 |
|------|-------------|
| Java | 17 |
| Spring Boot | 4.1.0 |
| 构建工具 | Maven |
| Web | Spring WebMVC |
| 数据库 | MySQL（`mysql-connector-j`） |
| 其他 | Lombok、Spring Boot DevTools |

## 环境要求

- JDK 17+
- Maven 3.8+（也可直接使用项目自带的 `./mvnw`）
- 本地 MySQL（推荐通过 Homebrew 安装）

## 快速开始

### 1. 启动 MySQL

```bash
brew services start mysql
```

常用命令：

```bash
brew services stop mysql
brew services restart mysql
brew services list
```

### 2. 配置应用（多环境）

| 文件 | 用途 |
|------|------|
| `application.yml` | 公共配置；默认激活 `dev` |
| `application-dev.yml` | 本地开发（MySQL、SQL 日志、CORS） |
| `application-test.yml` | 单元测试（H2 内存库） |

本地数据源可改 `application-dev.yml`，或用环境变量覆盖：`DB_HOST` / `DB_PORT` / `DB_NAME` / `DB_USERNAME` / `DB_PASSWORD`。

### 3. 启动项目

```bash
# 默认 spring.profiles.default=dev
./mvnw spring-boot:run

# 显式指定环境
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
```

或在 IDE 中运行主类：

```text
com.winston.ailegaladvisor.AiLegalAdvisorApplication
```

启动成功后，默认访问地址一般为：`http://localhost:8080`

### 4. 运行测试

```bash
# 测试类已 @ActiveProfiles("test")，使用 H2，无需本机 MySQL
./mvnw test
```

## 项目结构

```text
AiLegalAdvisor/
├── src/main/java/com/winston/ailegaladvisor/
│   └── AiLegalAdvisorApplication.java   # 启动入口
├── src/main/resources/
│   ├── application.yml                  # 公共配置
│   ├── application-dev.yml              # 开发环境
│   └── application-test.yml             # 测试环境
├── src/test/java/                       # 单元 / 集成测试
├── pom.xml                              # Maven 依赖与构建配置
└── mvnw / mvnw.cmd                      # Maven Wrapper
```

## 坐标信息

- **GroupId**：`com.winston`
- **ArtifactId**：`AiLegalAdvisor`
- **Version**：`0.0.1-SNAPSHOT`
- **Package**：`com.winston.ailegaladvisor`

## 后续规划

- 完善 MySQL 数据模型与持久层
- 提供法律咨询相关 REST API
- 接入 AI 能力，支持智能问答 / 文书辅助等场景

## License

内部项目，暂未指定开源协议。
