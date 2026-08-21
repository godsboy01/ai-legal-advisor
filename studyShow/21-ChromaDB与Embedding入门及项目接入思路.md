# 21 · ChromaDB 与 Embedding 入门及项目接入思路

> 学习日期：2026-08-17  
> 练习 Notebook：`notebooks/chromadb_basics.ipynb`  
> 关联：[16 Iter5法规RAG](./16-Iter5法规RAG.md)、[20 RAG切片与匹配](./20-RAG切片与匹配及优化方案.md)、[05 Embedding 复盘](./bugSaveReview/05-embedding-vectorize-fail-deepseek.md)

## 一、今日学习目标

1. 理解 **Embedding 模型** 与 **向量数据库（ChromaDB）** 的分工  
2. 在本地用 Notebook 跑通：建库 → `add` → `query` → 元数据过滤  
3. 弄清与 **AiLegalAdvisor 现有 RAG**（`KnowledgeRagStore`）的对应关系与后续接入路线  

---

## 二、核心概念（速记）

| 概念 | 含义 |
|------|------|
| **Embedding** | 把文本变成固定长度浮点数组（如 384 维）；语义相近的句子向量距离近 |
| **维度** | 向量里有多少个数；由模型决定，Collection 内必须一致，不能随意「加维」 |
| **Chroma Collection** | 类似表：存 id + 原文 + metadata + 向量 |
| **add** | 写入；未传 `embeddings` 时由 `embedding_function` 自动算向量 |
| **query** | 问句 embed 后在库内做相似度 Top-K |
| **metadata / where** | 结构化标签，用于过滤；不参与向量化 |

**几何直觉**：维度数学上与「用 N 个坐标描述一个点」相同；Embedding 的每一维是模型学出来的抽象特征，一般不可读。

---

## 三、Notebook 练习环境

### 3.1 文件位置

```text
notebooks/chromadb_basics.ipynb    # 入门练习（含中文注释）
notebooks/README.md                # 另一台机器环境说明
notebooks/data/chroma_learn/       # 本地 Chroma 数据（已 gitignore，不提交）
```

### 3.2 Python 与依赖

- 解释器：`D:\WorkSpace\Python314\python.exe`（Notebook 内核需选此路径，否则会 `No module named 'chromadb'`）
- 依赖：`chromadb`、`pydantic>=2`、`ipykernel`、`sentence-transformers`（HF 镜像模式）

```bash
python -m pip install ipykernel "pydantic>=2" chromadb sentence-transformers
python -m ipykernel install --user --name python314 --display-name "Python 3.14.5"
```

### 3.3 Embedding 模型下载（两种方式）

Notebook **2.1** 中 `DOWNLOAD_MODE`：

| 模式 | 说明 | 国内速度 |
|------|------|----------|
| **`hf_mirror`（推荐）** | `sentence-transformers/all-MiniLM-L6-v2`，走 `HF_ENDPOINT=https://hf-mirror.com` | 通常较快 |
| **`aws_direct`** | Chroma 官方 ONNX，从 AWS S3 拉 `onnx.tar.gz`（~79MB） | 往往很慢，易 `ReadTimeout` |

**当前练习选用**：`all-MiniLM-L6-v2`，**384 维**，模型缓存在：

```text
C:\Users\Winston\.cache\huggingface\hub\models--sentence-transformers--all-MiniLM-L6-v2\
```

**是否需要二次训练**：一般 **不需要**；预训练模型开箱即用。法条场景可优先换中文预训练模型（如 `BAAI/bge-small-zh-v1.5`），fine-tune 属于进阶。

### 3.4 数据流（Notebook）

```text
2.1 准备 embedding_fn（本地 ST 或 ONNX）
  → 2.2 PersistentClient + create_collection(embedding_function=...)
  → 3. add(documents, ids, metadatas)   # 自动 embed + 入库
  → 4. query(query_texts, n_results)   # 问句 embed + 相似检索
```

**注意**：切分、metadata 是业务代码做的；Embedding 模型 **只负责「这段文字 → 向量」**。

---

## 四、与 AiLegalAdvisor 项目的对应

### 4.1 现有架构（Java）

```text
law_chunk (MySQL，真相源)
  → KnowledgeRagStore（内存 chunkMap + InMemoryEmbeddingStore）
  → RagFacade.retrieve → SessionPromptAssembler → ChatService
```

| Notebook | 项目 |
|----------|------|
| `documents` | `LawChunkRecord.content` |
| `metadatas` | `article_no`、`chapter_path`、`category` 等 |
| `embedding_fn` | `OpenAiEmbeddingModel`（LangChain4j） |
| Chroma `PersistentClient` | `InMemoryEmbeddingStore`（进程内存，重启从 DB 重算） |
| `query` | `retrieve` + hybrid（lexical + vector） |

### 4.2 当前项目向量状态

- 默认 **`app.rag.embedding-enabled: false`** → 仅关键词检索  
- 开启后使用 **OpenAI 兼容 Embedding API**（DeepSeek 聊天 **无** embedding，需独立网关）  
- **尚未接入 ChromaDB**；向量只在内存，不持久化  

### 4.3 推荐接入路线（后续开发）

```text
阶段 A（改配置）
  embedding-enabled=true + embedding-base-url / embedding-api-key
  → 现有 KnowledgeRagStore 即可 hybrid，无需 Chroma

阶段 B（本地 Embedding）
  Ollama / Python ST 服务 / 扩展 initEmbeddingModel()
  → 对齐 Notebook 的本地模型思路

阶段 C（Chroma 持久化）
  MySQL 仍存正文；Chroma 存 chunkId + 向量
  → 替换 InMemoryEmbeddingStore，支持重启免全量重算、多实例扩展
```

---

## 五、踩坑记录

| 现象 | 原因 | 处理 |
|------|------|------|
| `No module named 'chromadb'` | Notebook 内核不是 `Python314` | 右上角选 `D:\WorkSpace\Python314\python.exe` |
| `ReadTimeout in add` | 首次从 AWS 下 ONNX 模型超时 | 改用 `hf_mirror` 或浏览器手动下 `onnx.tar.gz` |
| `ipywidgets` / symlinks 警告 | Windows 无 IProgress / 无符号链接 | 可忽略；可选 `pip install ipywidgets` |
| 前端 502 / 厂商配置为空 | Vite 代理端口与后端不一致 | 代理指向 `8080`，与 `application.yml` 一致 |
| 误装 `chromabd` | 包名拼写错误 | 正确：`pip install chromadb` |

---

## 六、另一台设备快速恢复

### Mac（Conda，推荐）

1. 安装 [Miniconda](https://mirrors.tuna.tsinghua.edu.cn/anaconda/miniconda/)（本仓库本机：`~/miniconda3`）  
2. `conda activate ailegal-rag`（或见 `notebooks/README.md` 建环境）  
3. `cd notebooks && export HF_ENDPOINT=https://hf-mirror.com && python setup_chroma_mac.py`  
4. Cursor 打开 Notebook，内核选 **Python (ailegal-rag)**  

### Windows / 通用

1. `git pull`  
2. 阅读 `notebooks/README.md`  
3. 安装 Python 3.12+（或 Conda）+ 上述 pip 包  
4. Cursor/VS Code 选择正确解释器，打开 `chromadb_basics.ipynb` 从 **0 → 2.1 → 2.2 → 3** 顺序运行  
5. HF 模型会重新下载到本机 `~/.cache/huggingface/`（不随 git 同步）  

---

## 七、延伸阅读

- [Chroma 官方文档](https://docs.trychroma.com/)  
- 项目 [17 法律文献知识库](./17-法律文献知识库.md)、[20 RAG 切片与匹配](./20-RAG切片与匹配及优化方案.md)  
- Bug：[05 切片向量化失败（DeepSeek）](./bugSaveReview/05-embedding-vectorize-fail-deepseek.md)
