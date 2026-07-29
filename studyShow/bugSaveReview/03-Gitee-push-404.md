# 03 · Gitee 推送 404（仓库不存在 / 路径写错）

## 一、总览

### 1.1 现象

本地已有 commit，执行 `git push -u origin main` 失败：

```text
[session-...] Auth error: 404 not found!
fatal: Could not read from remote repository.

Please make sure you have the correct access rights
and the repository exists.
```

### 1.2 影响范围

| 项 | 说明 |
|----|------|
| 端 | 版本管理 / Gitee 远程 |
| 影响 | 无法首次推送代码 |
| 严重度 | 中（阻塞远程备份与协作） |

### 1.3 一句话结论

SSH 认证其实已通过；**404 表示远程仓库路径不存在或仓库名写错**。先在 Gitee 建空仓，再用正确地址（本项目为 `ai-legal-advisor`）推送。

---

## 二、复现

### 2.1 触发条件

1. 本地 `git init` / 已有 commit
2. `git remote add origin git@gitee.com:用户名/错误仓库名.git`
3. Gitee 上尚未创建对应仓库，或仓库名不一致（如本地写 `AiLegalAdvisor`，线上是 `ai-legal-advisor`）
4. `git push -u origin main`

### 2.2 本项目实际地址

正确仓库：

```text
https://gitee.com/zwd0730/ai-legal-advisor.git
# SSH
git@gitee.com:zwd0730/ai-legal-advisor.git
```

---

## 三、定位过程

### 3.1 类型：认证 vs 仓库

| 步骤 | 动作 | 结果 |
|------|------|------|
| 1 | `ssh -T git@gitee.com` | ✅ 显示 Hi zwd0730，认证成功 |
| 2 | 访问错误路径仓库页 | ❌ 404 |
| 3 | 对照 Gitee 页面给出的克隆地址 | 仓库名是 `ai-legal-advisor`，不是 `AiLegalAdvisor` |

### 3.2 根因说明

Gitee 对「仓库不存在」常表现为 push 时的 **404**，容易误判成「没权限 / SSH 配错」。  
本例中 SSH 正常，问题是 **远程仓库未创建或 remote URL 仓库名写错**。

---

## 四、修复步骤

### 4.1 类型：网页建空仓

1. 打开 Gitee → 新建仓库
2. 仓库名与计划一致（如 `ai-legal-advisor`）
3. **不要**勾选「使用 Readme 初始化」（保持空仓库，避免非快进冲突）

### 4.2 类型：修正 remote 并推送

```bash
git remote -v
git remote set-url origin git@gitee.com:zwd0730/ai-legal-advisor.git
git push -u origin main
```

**预期**：`main -> main`，本地跟踪 `origin/main`。

---

## 五、验证

- 浏览器打开：https://gitee.com/zwd0730/ai-legal-advisor
- 能看到提交历史与文件

---

## 六、复盘

### 6.1 为什么容易再犯

1. 本地目录名 / ArtifactId 与 Gitee 仓库名不一致（大小写、连字符）
2. 只 `git remote add`，忘记先在网站建仓
3. 看到 404 先怀疑 SSH，忽略「仓库不存在」

### 6.2 预防建议

| 建议 | 做法 |
|------|------|
| 先建仓再 push | 网页建空仓 → 复制 SSH 地址 → `set-url` / `add` |
| 地址对齐 | push 前 `git remote -v`，与网页「克隆/下载」一致 |
| 区分认证问题 | `ssh -T git@gitee.com` 成功仍 404 → 查仓库路径 |

### 6.3 关联文档

- 学习笔记：[03 本地 Git 推送到 Gitee](../03本地Git推送到Gitee.md)

---

## 七、状态

| 项 | 状态 |
|----|------|
| 问题修复 | ✅ 已完成 |
| 首次 push 成功 | ✅ 已验证 |
| 笔记归档 | ✅ 本文 |
