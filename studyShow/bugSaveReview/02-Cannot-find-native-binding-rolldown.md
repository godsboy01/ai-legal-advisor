# 02 · Cannot find native binding（rolldown）

## 一、总览

### 1.1 现象

在 `frontend` 目录执行 `npm run dev` 时启动失败，核心报错：

```text
Error: Cannot find native binding. npm has a bug related to optional dependencies
...
cause: Error: Cannot find module '@rolldown/binding-darwin-arm64'
```

后续还可能连带出现（依赖安装不完整时）：

```text
Error: Cannot find package '.../node_modules/ohash/index.js'
imported from vite-plugin-inspect
```

### 1.2 影响范围


| 项   | 说明                                |
| --- | --------------------------------- |
| 端   | 前端（Vue3 + Vite 8）                 |
| 工具链 | Vite 8 底层依赖 **rolldown**（含平台原生绑定） |
| 运行时 | **开发服无法启动**                       |
| 严重度 | 高（阻塞本地前端开发）                       |


### 1.3 一句话结论

Vite 8 需要对应平台的 rolldown 原生包；Node 版本过低 + npm optional deps 安装异常会导致绑定缺失。用 **nvm 切换到 Node 22**，清理后重装依赖即可。

---



## 二、复现



### 2.1 触发条件

1. 使用较新的 `create-vue` 脚手架（Vite **8.x**）
2. 本机 Node 仍为 **v20.x**（项目 `package.json` 的 `engines` 要求 `^22.18.0 || >=24.12.0`）
3. `node_modules` 中缺少 `@rolldown/binding-darwin-arm64`（Apple Silicon）
4. 执行：

```bash
cd frontend
npm run dev
```



### 2.2 环境对照（出问题2当时）


| 项    | 值                                |
| ---- | -------------------------------- |
| Node | v20.13.1（过低）                     |
| 架构   | darwin arm64                     |
| Vite | ^8.1.5                           |
| 缺失包  | `@rolldown/binding-darwin-arm64` |


---



## 三、定位过程



### 3.1 类型：依赖 / 环境排查


| 步骤  | 动作                                 | 结果                                                           |
| --- | ---------------------------------- | ------------------------------------------------------------ |
| 1   | 阅读报错栈                              | 明确是 rolldown 找不到原生 binding                                   |
| 2   | 检查 `node_modules/@rolldown`        | ❌ 无 `binding-darwin-arm64`                                   |
| 3   | 对照 `package.json` → `engines.node` | 要求 Node 22+，本机为 20                                           |
| 4   | 确认 npm optional dependencies 已知问题  | 与报错提示的 [npm#4828](https://github.com/npm/cli/issues/4828) 一致 |




### 3.2 根因说明

1. **Vite 8** 使用 **rolldown**，依赖按平台安装的可选原生包
2. **Node 20** 不满足脚手架声明的引擎要求，容易装出不完整依赖树
3. npm 对 optional dependencies 偶发漏装，需要删锁文件 / `node_modules` 后用正确 Node 重装

---



## 四、修复步骤



### 4.1 类型：升级 Node（nvm）

```bash
export NVM_DIR="$HOME/.nvm"
. "$NVM_DIR/nvm.sh"

nvm install 22
nvm alias default 22
nvm use 22

node -v   # 预期：v22.x.x
npm -v
```

> 新开终端后若仍是旧版本，再执行一次 `nvm use 22`（或确认 shell 已加载 nvm）。



### 4.2 类型：清理并重装前端依赖

```bash
cd frontend
rm -rf node_modules package-lock.json
npm install
```

确认原生绑定已出现：

```bash
ls node_modules/@rolldown
# 应能看到 binding-darwin-arm64（Apple Silicon）
```



### 4.3 类型：补齐连带缺失包（如有）

若启动仍报 `ohash` 找不到（`vite-plugin-vue-devtools` → `vite-plugin-inspect`）：

```bash
npm install ohash --save-dev
```

---



## 五、验证



### 5.1 类型：类型检查

```bash
cd frontend
npm run type-check
```

**预期**：通过。

### 5.2 类型：开发服

```bash
npm run dev
```

**预期**：

```text
VITE v8.x.x  ready in xxx ms
➜  Local:   http://localhost:5173/
```

> 若出现 `No match found for location with path "/"`，是因为路由表暂时为空，与本次 binding 问题无关。

---



## 六、复盘



### 6.1 为什么容易再犯

1. 脚手架已升级到 Vite 8 / Node 22，本机仍停留在 Node 20
2. 只跑 `npm install` 不检查 `@rolldown/binding-*` 是否装上
3. 换 Node 版本后未清理 `node_modules` / lockfile，旧依赖残留



### 6.2 预防建议


| 建议          | 做法                                                 |
| ----------- | -------------------------------------------------- |
| 对齐 engines  | 新建前端后先看 `package.json` 的 `engines.node`，用 nvm 对齐   |
| 装完检查原生包     | `ls node_modules/@rolldown`，确认有当前平台 binding        |
| 换 Node 后必重装 | 切换主版本后删除 `node_modules` + lockfile 再 `npm install` |
| 默认 Node     | `nvm alias default 22`，减少新终端回退到旧版本                 |




### 6.3 关联文档

- 学习笔记：[01 脚手架搭建](../01脚手架搭建.md)
- 相关文件：`frontend/package.json`、`frontend/vite.config.ts`
- 同类前置问题：[01 Cannot find module App.vue](./01-Cannot-find-module-App.vue.md)

---



## 七、状态


| 项                 | 状态                                                       |
| ----------------- | -------------------------------------------------------- |
| 问题修复              | ✅ 已完成                                                    |
| Node 升级到 22       | ✅ 已完成（nvm default → 22）                                  |
| 依赖重装 / binding 就绪 | ✅ 已验证                                                    |
| 开发服可启动            | ✅ 已验证（[http://localhost:5173/）](http://localhost:5173/）) |
| 笔记归档              | ✅ 本文                                                     |


