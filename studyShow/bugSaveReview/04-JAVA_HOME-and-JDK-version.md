# 04 · JAVA_HOME 未配置 / JDK 版本过低

## 一、总览

### 1.1 现象

执行 `./mvnw` 时失败：

```text
The JAVA_HOME environment variable is not defined correctly,
this environment variable is needed to run this program.
```

或本机 `java -version` 显示 **11**，而项目 `pom.xml` 声明 Java 17，且 Spring Boot **4.1** 需要更高版本 JDK，无法正常编译运行。

### 1.2 影响范围

| 项 | 说明 |
|----|------|
| 端 | 后端构建 / 启动 |
| 工具 | Maven Wrapper（`./mvnw`） |
| 严重度 | 高（阻塞后端启动） |

### 1.3 一句话结论

给终端设置可用的 **JDK 17+**（本机可用 Homebrew OpenJDK 23 或 IDEA 自带 JBR 21），并正确导出 `JAVA_HOME`。

---

## 二、复现

### 2.1 触发条件

1. 项目：Spring Boot 4.1.0，`java.version=17`
2. 系统默认 Java 为 11，或未设置 `JAVA_HOME`
3. 执行：

```bash
./mvnw -DskipTests package
# 或
./mvnw spring-boot:run
```

### 2.2 本机探测结果（示例）

| 路径 | 版本 |
|------|------|
| `/usr/libexec/java_home` 默认 | 11（Microsoft OpenJDK） |
| `/opt/homebrew/opt/openjdk@23` | 23.0.2 ✅ |
| IntelliJ IDEA 内置 JBR | 21 ✅ |

---

## 三、定位过程

### 3.1 类型：环境排查

| 步骤 | 动作 | 结果 |
|------|------|------|
| 1 | `echo $JAVA_HOME` | 空或不正确 |
| 2 | `java -version` | 11.x，低于项目要求 |
| 3 | `/usr/libexec/java_home -V` | 仅列出 11 |
| 4 | 查找 Homebrew / IDEA JDK | 找到 23 / 21 |

### 3.2 根因说明

- Maven Wrapper 依赖 `JAVA_HOME` 指向完整 JDK
- Spring Boot 4 不能用 Java 11 跑
- macOS 上「命令行默认 Java」与「IDE 用的 JDK」经常不是同一个

---

## 四、修复步骤

### 4.1 类型：临时切换（当前终端）

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@23/libexec/openjdk.jdk/Contents/Home
export PATH="$JAVA_HOME/bin:$PATH"
java -version
./mvnw -DskipTests package
./mvnw spring-boot:run
```

也可用 IDEA JBR：

```bash
export JAVA_HOME="/Applications/IntelliJ IDEA.app/Contents/jbr/Contents/Home"
```

### 4.2 类型：长期默认（可选）

在 `~/.zshrc` 中写入上述 `export JAVA_HOME=...` 与 `PATH`，然后：

```bash
source ~/.zshrc
```

或安装并 `brew link` 合适的 OpenJDK，再用 `/usr/libexec/java_home` 管理。

---

## 五、验证

```bash
java -version          # 17+
./mvnw -DskipTests package
# 启动后
curl -s http://localhost:8080/api/users
```

**预期**：打包成功；应用能连上 MySQL 并响应接口。

---

## 六、复盘

### 6.1 为什么容易再犯

1. IDEA 能跑，终端不能跑（两套 JDK）
2. 只装了旧的 JDK 11，未装 17+
3. 换机器 / 新开终端后 `JAVA_HOME` 丢失

### 6.2 预防建议

| 建议 | 做法 |
|------|------|
| 对齐文档 | README / 学习笔记写明推荐 `JAVA_HOME` |
| 终端自检 | 跑后端前先 `java -version` |
| IDE 同步 | IDEA Project SDK 也选 17+ |

### 6.3 关联文档

- 学习笔记：[04 MyBatis-Plus 数据源与用户表](../04-MyBatisPlus数据源与用户表.md)
- 学习笔记：[01 脚手架搭建](../01脚手架搭建.md)

---

## 七、状态

| 项 | 状态 |
|----|------|
| 问题修复 | ✅ 已用 JDK 23 验证 |
| 后端启动 + 接口 | ✅ 已验证 |
| 笔记归档 | ✅ 本文 |
