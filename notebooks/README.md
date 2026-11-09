# Notebooks

本目录为 **ChromaDB / Embedding** 等离线练习，与 Java 主工程独立。

## 文件

| 文件 | 说明 |
|------|------|
| `chromadb_basics.ipynb` | Chroma 入门：建库、add、query、metadata、维度 |
| `setup_chroma_mac.py` | Mac 一键：MiniLM + `legal_demo` **练习库** |
| `setup_bge_m3_chroma_law.py` | Mac 一键：`BAAI/bge-m3` + `law_chunks` **业务库** |
| `rag_service/` | FastAPI：BGE+Chroma HTTP（Java 调用） |

## 环境（推荐：Miniconda / Conda）

远端练习用的是 **chromadb 1.5.9 + all-MiniLM-L6-v2（384 维）**。本机已用 Conda 对齐：

```bash
# 若尚未安装 Miniconda（本机已装在 ~/miniconda3）
# 清华镜像示例：
# curl -L -o /tmp/Miniconda3.sh https://mirrors.tuna.tsinghua.edu.cn/anaconda/miniconda/Miniconda3-latest-MacOSX-arm64.sh
# bash /tmp/Miniconda3.sh -b -p $HOME/miniconda3

source ~/miniconda3/etc/profile.d/conda.sh
conda activate ailegal-rag

# 首次建环境（已建好可跳过）
# conda create -y -n ailegal-rag python=3.12 pip
# conda activate ailegal-rag
# pip install -i https://pypi.tuna.tsinghua.edu.cn/simple \
#   "pydantic>=2" chromadb sentence-transformers ipykernel ipywidgets
# python -m ipykernel install --user --name ailegal-rag --display-name "Python (ailegal-rag)"
```

### 下载模型并初始化向量库

**练习库（MiniLM，可继续练 Notebook）：**

```bash
source ~/miniconda3/etc/profile.d/conda.sh
conda activate ailegal-rag
cd notebooks
export HF_ENDPOINT=https://hf-mirror.com
python setup_chroma_mac.py
```

**业务库（BGE-M3，接 Java RAG 用这个）：**

```bash
source ~/miniconda3/etc/profile.d/conda.sh
conda activate ailegal-rag
cd notebooks
export HF_ENDPOINT=https://hf-mirror.com
python setup_bge_m3_chroma_law.py
```

| 项 | 练习库 | 业务库 |
|----|--------|--------|
| 目录 | `data/chroma_learn/` | `data/chroma_law/` |
| Collection | `legal_demo` | `law_chunks` |
| 模型 | `all-MiniLM-L6-v2`（384 维） | `BAAI/bge-m3`（1024 维） |

二者不可混用（维度不同）。

### 在 Cursor / VS Code 跑 Notebook

1. 打开 `chromadb_basics.ipynb`
2. **Select Kernel** → 选 **Python (ailegal-rag)**  
   （路径约为：`~/miniconda3/envs/ailegal-rag/bin/python`）
3. 单元格 0 里 Windows 的 `EXPECTED` 路径可忽略；只要内核是 `ailegal-rag` 即可
4. `DOWNLOAD_MODE = "hf_mirror"`，按 2.1 → 2.2 → 3 顺序运行

## 本地数据（不提交 Git）

| 路径 | 内容 |
|------|------|
| `notebooks/data/chroma_learn/` | 练习库（MiniLM / `legal_demo`） |
| `notebooks/data/chroma_law/` | **业务库**（bge-m3 / `law_chunks`） |
| `~/.cache/huggingface/hub/models--BAAI--bge-m3/` | BGE-M3 模型缓存 |
| `~/.cache/huggingface/hub/models--sentence-transformers--all-MiniLM-L6-v2/` | MiniLM 练习模型 |
| `~/.cache/chroma/` | 仅 `aws_direct` ONNX 模式会用到 |

换机器后需重新 `conda` 建环境并下载模型；业务库可删掉后重跑 `setup_bge_m3_chroma_law.py`。

## 不用 Conda 时（备选）

```bash
python -m pip install ipykernel "pydantic>=2" chromadb sentence-transformers
```

仍建议用 Conda 隔离，避免与系统 Python 冲突。
