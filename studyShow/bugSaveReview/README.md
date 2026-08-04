# Bug 复盘笔记（bugSaveReview）

本目录专门记录 **Bug 发现 → 排查 → 修复 → 验证 → 复盘** 的全过程，采用与 `studyShow` 一致的 **总分结构**，方便日后检索同类问题。

> 最近更新：2026-08-04 — 新增 05 Embedding 降级、06 RAG 关键词误召回。

## 文档索引

| 序号 | 文档 | 类型 | 状态 |
|------|------|------|------|
| 01 | [Cannot find module App.vue](./01-Cannot-find-module-App.vue.md) | TypeScript / Vue 类型声明 | ✅ 已修复 |
| 02 | [Cannot find native binding（rolldown）](./02-Cannot-find-native-binding-rolldown.md) | Node / Vite8 / 原生依赖 | ✅ 已修复 |
| 03 | [Gitee 推送 404](./03-Gitee-push-404.md) | Git / 远程仓库路径 | ✅ 已修复 |
| 04 | [JAVA_HOME 与 JDK 版本](./04-JAVA_HOME-and-JDK-version.md) | 后端构建环境 | ✅ 已修复 |
| 05 | [切片向量化失败（DeepSeek）](./05-embedding-vectorize-fail-deepseek.md) | RAG / Embedding 降级 | ✅ 已修复 |
| 06 | [RAG 关键词误召回](./06-rag-lexical-false-hit.md) | RAG / 检索相关性 | ✅ 已修复 |

## 阅读约定（总分格式）

每篇 Bug 笔记统一结构：

1. **总览**：现象、影响范围、结论一句话  
2. **分步过程**：复现 → 定位 → 修复 → 验证  
3. **复盘**：根因、易再犯点、预防建议  
4. **关联**：相关文件 / 学习笔记链接  

## 命名规则

```text
序号-简短英文或中文现象.md
例如：01-Cannot-find-module-App.vue.md
```

> 后续每解决一个 Bug，在此目录新增一篇，并同步更新本索引表与 [../README.md](../README.md)。
