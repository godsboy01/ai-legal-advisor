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

### 2. 配置应用

编辑 `src/main/resources/application.properties`，按需补充数据源等信息，例如：

```properties
spring.application.name=AiLegalAdvisor

spring.datasource.url=jdbc:mysql://localhost:3306/ai_legal_advisor?useSSL=false&serverTimezone=UTC&characterEncoding=utf8
spring.datasource.username=root
spring.datasource.password=your_password
```

### 3. 启动项目

```bash
./mvnw spring-boot:run
```

或在 IDE 中运行主类：

```text
com.winston.ailegaladvisor.AiLegalAdvisorApplication
```

启动成功后，默认访问地址一般为：`http://localhost:8080`

### 4. 运行测试

```bash
./mvnw test
```

## 项目结构

```text
AiLegalAdvisor/
├── src/main/java/com/winston/ailegaladvisor/
│   └── AiLegalAdvisorApplication.java   # 启动入口
├── src/main/resources/
│   └── application.properties           # 应用配置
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
