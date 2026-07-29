# 01 · Cannot find module './App.vue'

## 一、总览

### 1.1 现象

在 `frontend/src/main.ts` 中导入 Vue 单文件组件时报错：

```text
Cannot find module './App.vue' or its corresponding type declarations.
```

### 1.2 影响范围

| 项 | 说明 |
|----|------|
| 端 | 前端（Vue3 + Vite + TypeScript） |
| 文件 | `frontend/src/main.ts`（同类 `*.vue` 导入都会受影响） |
| 运行时 | 通常不影响 Vite 开发服实际运行，主要是 **IDE / tsc 类型检查** 报红 |
| 严重度 | 中（阻碍类型检查与编辑体验） |

### 1.3 一句话结论

TypeScript 默认不认识 `.vue` 模块；需在 `env.d.ts` 中补充 `declare module '*.vue'`。

---

## 二、复现

### 2.1 触发条件

1. 使用 `create-vue` 创建 TS 项目
2. 在 `main.ts` 中写：`import App from './App.vue'`
3. IDE（Cursor / VS Code）或类型检查对 `.vue` 报「找不到模块」

### 2.2 相关代码位置

```ts
// frontend/src/main.ts
import App from './App.vue'
import router from './router'
```

---

## 三、定位过程

### 3.1 类型：依赖 / 声明排查

| 步骤 | 动作 | 结果 |
|------|------|------|
| 1 | 确认 `App.vue` 文件是否存在 | ✅ 存在，不是路径写错 |
| 2 | 查看 `vite/client` 类型是否自带 `*.vue` 声明 | ❌ 新版 Vite 客户端类型 **不再** 提供该声明 |
| 3 | 检查项目是否有 `declare module '*.vue'` | ❌ 缺失或声明不完整 |
| 4 | 运行 `npm run type-check`（vue-tsc）辅助确认 | 用于验证修复前后差异 |

### 3.2 根因说明

- `.vue` 不是 TypeScript 原生模块格式
- 必须由项目侧（通常是 `env.d.ts` / `vite-env.d.ts`）声明：`*.vue` 默认导出为 Vue 组件
- 仅引用 `/// <reference types="vite/client" />` **不够**（新版不再内置该声明）

---

## 四、修复步骤

### 4.1 类型：补充模块声明

编辑 `frontend/env.d.ts`，保证包含：

```ts
/// <reference types="vite/client" />

declare module '*.vue' {
  import type { DefineComponent } from 'vue'
  const component: DefineComponent<Record<string, unknown>, Record<string, unknown>, unknown>
  export default component
}
```

### 4.2 类型：清理重复声明（若有）

若同时存在 `src/vite-env.d.ts` 与根目录 `env.d.ts` 且内容冲突/重复，保留一处标准声明即可，避免重复定义干扰 IDE。

本案例处理：删除多余的 `src/vite-env.d.ts`，统一以 `frontend/env.d.ts` 为准。

---

## 五、验证

### 5.1 类型：命令验证

```bash
cd frontend
npm run type-check
```

**预期**：通过，无 `Cannot find module '*.vue'` 相关错误。

### 5.2 类型：IDE 验证

- `main.ts` 中 `import App from './App.vue'` 红线消失
- 其它 `.vue` 导入同样正常

---

## 六、复盘

### 6.1 为什么容易再犯

1. 脚手架版本升级后，默认类型声明行为可能变化
2. 开发者习惯「Vite 会帮我搞定 `.vue`」，忽略了显式 `declare module`
3. 多个 `*.d.ts` 并存时，容易改错文件或声明冲突

### 6.2 预防建议

| 建议 | 做法 |
|------|------|
| 新建 Vue+TS 项目后立刻检查 | 打开 `env.d.ts`，确认有 `declare module '*.vue'` |
| 类型检查纳入习惯 | 改完依赖/脚手架后跑一次 `npm run type-check` |
| 声明文件单一来源 | 项目内只保留一处 Vue 模块声明 |

### 6.3 关联文档

- 学习笔记：[01 脚手架搭建](../01脚手架搭建.md)
- 修复文件：`frontend/env.d.ts`
- 报错文件：`frontend/src/main.ts`

---

## 七、状态

| 项 | 状态 |
|----|------|
| 问题修复 | ✅ 已完成 |
| 类型检查通过 | ✅ 已验证 |
| 笔记归档 | ✅ 本文 |
