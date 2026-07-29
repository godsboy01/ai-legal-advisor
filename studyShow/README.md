# AiLegalAdvisor 学习笔记

本目录按「操作类型」记录项目搭建与开发过程，采用 **总分结构 + 分步操作**，方便日后复习。

## 文档索引


| 序号  | 文档                              | 类型    | 说明                          |
| --- | ------------------------------- | ----- | --------------------------- |
| 01  | [脚手架搭建](./01脚手架搭建.md)           | 工程初始化 | Spring Boot 后端 + Vue3 前端脚手架 |
| 02  | [本地 MySQL 环境](./02本地MySQL环境.md) | 环境准备  | 检查 / 启动 / 版本查询              |


## Bug 复盘

Bug 解决全过程单独归档，持续更新：

👉 [bugSaveReview 索引](./bugSaveReview/README.md)


| 序号  | 文档                                                                                                | 类型                  | 状态    |
| --- | ------------------------------------------------------------------------------------------------- | ------------------- | ----- |
| 01  | [Cannot find module App.vue](./bugSaveReview/01-Cannot-find-module-App.vue.md)                    | TS / Vue 类型声明       | ✅ 已修复 |
| 02  | [Cannot find native binding（rolldown）](./bugSaveReview/02-Cannot-find-native-binding-rolldown.md) | Node / Vite8 / 原生依赖 | ✅ 已修复 |




## 阅读约定

- **总**：每篇开头先给目标与技术选型（Bug 篇则为现象 + 结论）
- **分**：按类型拆步骤，每步含命令、关键代码、预期结果
- **补充**：文末记录踩坑与注意事项 / 复盘预防

> - 正常操作流程 → 追加 `03xxx.md`、`04xxx.md` …
> - Bug 修复过程 → 追加到 `bugSaveReview/`，并更新两边索引

