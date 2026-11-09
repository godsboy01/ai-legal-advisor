# AiLegalAdvisor 学习笔记

本目录按「操作类型」记录项目搭建与开发过程，采用 **总分结构 + 分步操作**，方便日后复习。

> 最近更新：2026-09-03 — 定稿本地 BGE + Chroma（不上 Milvus，见 22）。

## 文档索引

| 序号 | 文档 | 类型 | 说明 |
|------|------|------|------|
| 01 | [脚手架搭建](./01脚手架搭建.md) | 工程初始化 | Spring Boot 后端 + Vue3 前端脚手架 |
| 02 | [本地 MySQL 环境](./02本地MySQL环境.md) | 环境准备 | 检查 / 启停 / 建库建表 / 数据源衔接 |
| 03 | [本地 Git 推送到 Gitee](./03本地Git推送到Gitee.md) | 版本管理 | 建仓、提交、SSH 远端、首次 push |
| 04 | [MyBatis-Plus 数据源与用户表](./04-MyBatisPlus数据源与用户表.md) | 后端数据访问 | MP 依赖、YAML 配置、`sys_user`、测试接口 |
| 05 | [系统迭代计划](./05系统迭代计划.md) | 规划 | Iter-0～5：规范 → 登录 → 会话 → 流式 LLM → 上传 → RAG |
| 06 | [Iter-0 工程规范补齐](./06-Iter0工程规范补齐.md) | 工程规范 | Result、校验、异常、CORS、Swagger、axios 代理 |
| 07 | [Iter-1 账号体系 JWT](./07-Iter1账号体系JWT.md) | 认证鉴权 | Security、注册登录、前端守卫与持久化 |
| 08 | [Iter-2/3 会话与流式 LLM](./08-Iter2与Iter3会话流式LLM.md) | 核心业务 | 多会话、SSE、LangChain4j / Mock |
| 09 | [操作日志与文件日志](./09-操作日志与文件日志.md) | 可观测性 | `@OpLog` 落库、logback 滚动文件 |
| 10 | [系统加固方案](./10-系统加固方案.md) | 规划 | 流式取消/互斥、LangChain4j 加深、限流合规 |
| 11 | [波次A架构思想与实践](./11-波次A架构思想与实践.md) | 架构学习 | 互斥/取消/有界池：思想、好处、验收 |
| 12 | [流式对话代码地图](./12-流式对话代码地图.md) | 代码导读 | 打字机/SSE 前后端文件位置 + 阅读顺序 |
| 13 | [波次B-LangChain4j加深](./13-波次B-LangChain4j加深.md) | 加固落地 | Model 单例、Memory 窗口、字符/Token 上限 |
| 14 | [波次C-安全限流与可观测](./14-波次C-安全限流与可观测.md) | 加固落地 | 429 限流、MDC、prod 密钥分层 |
| 15 | [Iter4材料上传核心技术拆解](./15-Iter4材料上传核心技术拆解.md) | 技术学习 | multipart、存储抽象、权限、与对话衔接 |
| 16 | [Iter5法规RAG](./16-Iter5法规RAG.md) | 核心业务 | 知识库检索、Prompt 注入、引用展示（已无内置语料） |
| 17 | [法律文献知识库](./17-法律文献知识库.md) | 核心业务 | 分类上传、切片入库、管理页、对话引用 |
| 18 | [工作同步-知识库与RAG](./18-工作同步-知识库与RAG.md) | 日结同步 | 2026-08-04 功能清单、配置、验收与踩坑索引 |
| 19 | [LLM工作台多厂商](./19-LLM工作台多厂商.md) | 核心业务 | 全局厂商配置、Key 加密、聊天切换模型 |
| 20 | [RAG切片与匹配及优化方案](./20-RAG切片与匹配及优化方案.md) | 技术学习 | P1 法条切/混合检索已落地；P2/P3 方案 |
| 21 | [ChromaDB与Embedding入门及项目接入思路](./21-ChromaDB与Embedding入门及项目接入思路.md) | 技术学习 | Notebook 练习、本地 ST 模型、与 Java RAG 接入路线 |
| 22 | [本地BGE与Chroma接入方案](./22-本地BGE与Milvus接入方案.md) | 规划 | 云端 LLM + 本地 BGE + **Chroma**（Milvus 暂缓）；落地步骤 |

## Bug 复盘

Bug 解决全过程单独归档，持续更新：

👉 [bugSaveReview 索引](./bugSaveReview/README.md)

| 序号 | 文档 | 类型 | 状态 |
|------|------|------|------|
| 01 | [Cannot find module App.vue](./bugSaveReview/01-Cannot-find-module-App.vue.md) | TS / Vue 类型声明 | ✅ 已修复 |
| 02 | [Cannot find native binding（rolldown）](./bugSaveReview/02-Cannot-find-native-binding-rolldown.md) | Node / Vite8 / 原生依赖 | ✅ 已修复 |
| 03 | [Gitee 推送 404](./bugSaveReview/03-Gitee-push-404.md) | Git / 远程仓库路径 | ✅ 已修复 |
| 04 | [JAVA_HOME 与 JDK 版本](./bugSaveReview/04-JAVA_HOME-and-JDK-version.md) | 后端构建环境 | ✅ 已修复 |
| 05 | [切片向量化失败（DeepSeek）](./bugSaveReview/05-embedding-vectorize-fail-deepseek.md) | RAG / Embedding | ✅ 已修复 |
| 06 | [RAG 关键词误召回](./bugSaveReview/06-rag-lexical-false-hit.md) | RAG / 检索 | ✅ 已修复 |

## 阅读约定

- **总**：每篇开头先给目标与技术选型（Bug 篇则为现象 + 结论）
- **分**：按类型拆步骤，每步含命令、关键代码、预期结果
- **补充**：文末记录踩坑与注意事项 / 复盘预防

> - 正常操作流程 → 追加 `05xxx.md` …
> - Bug 修复过程 → 追加到 `bugSaveReview/`，并更新两边索引
