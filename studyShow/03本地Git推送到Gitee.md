# 03 · 本地 Git 仓库推送到 Gitee

## 一、总览

### 1.1 目标

把本机 `AiLegalAdvisor` 工程纳入 Git 版本管理，并推送到 **Gitee 远端仓库**，实现代码备份与多端同步。

### 1.2 本项目实际远端信息

| 项 | 值 |
|----|-----|
| 平台 | Gitee |
| 仓库地址（SSH） | `git@gitee.com:zwd0730/ai-legal-advisor.git` |
| 本地远程名 | `origin` |
| 主分支 | `main` |

### 1.3 整体流程（总）

```text
本地建仓 / 确认 .git
    → 配置 .gitignore（忽略 target、node_modules 等）
    → git add / git commit（产生本地提交）
    → Gitee 网页新建空仓库
    → git remote add origin <SSH地址>
    → git push -u origin main
```

---

## 二、本地仓库准备

### 2.1 类型：确认是否已有 Git 仓库

在项目根目录执行：

```bash
cd /Users/zhangweidong/IdeaProjects/AiLegalAdvisor
ls -la .git
git status
```

| 结果 | 含义 | 下一步 |
|------|------|--------|
| 存在 `.git` | 本地仓库已初始化 | 直接进入暂存 / 提交 |
| 无 `.git` | 尚未建仓 | 执行下面的 `git init` |

**若需新建本地仓库：**

```bash
git init
git branch -M main
```

> 本项目当时已有 `.git`，但早期出现过 `No commits yet`（有仓库、尚无提交）。

### 2.2 类型：确认忽略规则（`.gitignore`）

推送前务必忽略构建产物与依赖目录，避免仓库臃肿。

**后端（根目录 `.gitignore`）常见项：**

- `target/`（Maven 编译输出）
- `.idea/`、`*.iml`（IDE 文件）

**前端（`frontend/.gitignore`）常见项：**

- `node_modules/`
- `dist/`
- 日志、缓存等

检查命令：

```bash
git status
# Untracked 里不应长期出现 node_modules、target
```

---

## 三、首次本地提交

### 3.1 类型：查看变更

```bash
git status
git diff
```

本项目早期典型状态：

- **已暂存**：Spring Boot 骨架（`pom.xml`、`src/...`、`mvnw` 等）
- **未跟踪**：`README.md`、`frontend/`、`studyShow/` 等

### 3.2 类型：全部纳入版本库并提交

```bash
git add .
git status          # 确认暂存区内容干净、合理
git commit -m "初始化 AiLegalAdvisor 前后端工程与学习笔记"
```

**预期：**

```text
[main <hash>] 初始化 ...
 X files changed, ...
```

再用日志确认：

```bash
git log --oneline -5
```

本仓库相关提交示例：

| 提交 | 说明 |
|------|------|
| `e07c868` | 初始化前后端工程与学习笔记 |
| `cdf9cf0` | 测试 push |
| `bc6f2e2` | 同步 studyShow 与 Node22/rolldown 踩坑联动 |

---

## 四、Gitee 远端仓库

### 4.1 类型：网页创建空仓库

1. 登录 [Gitee](https://gitee.com)
2. 新建仓库（本例路径：`zwd0730/ai-legal-advisor`）
3. **不要**勾选「使用 Readme 初始化」（本地已有提交时，空仓库推送更简单）
4. 复制 **SSH** 地址，形如：

```text
git@gitee.com:zwd0730/ai-legal-advisor.git
```

### 4.2 类型：本机 SSH 公钥（首次推送必需）

若从未配置过：

```bash
# 若还没有密钥，可生成（邮箱换成自己的）
ssh-keygen -t ed25519 -C "your_email@example.com"

# 查看公钥，复制到 Gitee → 设置 → SSH 公钥
cat ~/.ssh/id_ed25519.pub
```

测试连通性：

```bash
ssh -T git@gitee.com
```

**预期**：提示认证成功 / 欢迎信息（不同版本文案略有差异）。

---

## 五、关联远端并推送

### 5.1 类型：添加 remote

```bash
cd /Users/zhangweidong/IdeaProjects/AiLegalAdvisor

# 若还没有 origin
git remote add origin git@gitee.com:zwd0730/ai-legal-advisor.git

# 若已存在但地址不对，可改用：
# git remote set-url origin git@gitee.com:zwd0730/ai-legal-advisor.git

git remote -v
```

**预期：**

```text
origin  git@gitee.com:zwd0730/ai-legal-advisor.git (fetch)
origin  git@gitee.com:zwd0730/ai-legal-advisor.git (push)
```

### 5.2 类型：首次推送并设置上游分支

```bash
git push -u origin main
```

`-u` 的作用：让本地 `main` 跟踪 `origin/main`，之后可直接 `git push` / `git pull`。

**预期：**

```text
To gitee.com:zwd0730/ai-legal-advisor.git
 * [new branch]      main -> main
branch 'main' set up to track 'origin/main'.
```

### 5.3 类型：日常后续推送

有新提交后：

```bash
git add <相关文件>
git commit -m "简要说明本次变更原因"
git push
```

确认与远端同步：

```bash
git status
# 预期：Your branch is up to date with 'origin/main'.
```

---

## 六、踩坑记录（本机真实遇到）

### 6.1 `Auth error: 404 not found!` / `Could not read from remote repository`

**现象（终端曾出现）：**

```text
git push -u origin main
[session-...] Auth error: 404 not found!
fatal: Could not read from remote repository.
```

**常见原因：**

| 原因 | 处理 |
|------|------|
| Gitee 上仓库尚未创建，或路径/名称写错 | 网页确认仓库存在，核对 `owner/repo` |
| SSH 公钥未添加到当前 Gitee 账号 | 添加公钥后重试 `ssh -T git@gitee.com` |
| `origin` 指向了错误地址 | `git remote -v` 检查并用 `set-url` 修正 |
| 无该仓库权限 | 确认登录账号与仓库所有者一致 |

完整复盘见 [Bug 03 · Gitee 推送 404](./bugSaveReview/03-Gitee-push-404.md)。

### 6.2 本地有提交、远端也用 README 初始化

两端历史分叉时，首次推送可能被拒绝。优先让远端保持**空仓库**；若已分叉，需按提示 `pull --rebase` 或合并后再推（慎用强制推送）。

### 6.3 误提交 `node_modules` / `target`

若已提交进历史，仅改 `.gitignore` 不够，还需从索引移除（示例）：

```bash
git rm -r --cached frontend/node_modules
git rm -r --cached target
git commit -m "chore: 停止跟踪构建产物与依赖目录"
```

---

## 七、命令速查

```bash
# 状态与历史
git status
git log --oneline -10
git remote -v
git branch -vv

# 提交
git add .
git commit -m "说明为什么改"

# 推送
git push -u origin main   # 首次
git push                  # 之后

# 改远端地址
git remote set-url origin git@gitee.com:zwd0730/ai-legal-advisor.git
```

---

## 八、本章进度清单

| 项 | 状态 |
|----|------|
| 本地 Git 仓库 | ✅ 已有 |
| `.gitignore` 忽略构建/依赖 | ✅ 已配置 |
| 首次本地提交 | ✅ 已完成 |
| Gitee 远端 `ai-legal-advisor` | ✅ 已关联 |
| `main` 推送并跟踪 `origin/main` | ✅ 已完成 |
| SSH 推送可用性 | ✅ 已验证（后续 docs 提交可正常 push） |
