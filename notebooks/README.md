# Notebooks

本目录为 **ChromaDB / Embedding** 等离线练习，与 Java 主工程独立。

## 文件

| 文件 | 说明 |
|------|------|
| `chromadb_basics.ipynb` | Chroma 入门：建库、add、query、metadata、维度 |

## 环境（新机器）

1. Python 3.14+（或 3.11+ 均可，需与已装包一致）  
2. 安装依赖：

```bash
python -m pip install ipykernel "pydantic>=2" chromadb sentence-transformers
python -m ipykernel install --user --name python314 --display-name "Python 3.14.5"
```

3. Cursor / VS Code：**Select Kernel** → 选已安装上述包的 Python 解释器  
4. 打开 Notebook，按顺序运行；详见 [studyShow/21-ChromaDB与Embedding入门及项目接入思路.md](../studyShow/21-ChromaDB与Embedding入门及项目接入思路.md)

## 本地数据（不提交 Git）

| 路径 | 内容 |
|------|------|
| `notebooks/data/chroma_learn/` | Chroma 持久化库 |
| `%USERPROFILE%\.cache\huggingface\` | SentenceTransformer 模型（hf_mirror 模式） |
| `%USERPROFILE%\.cache\chroma\` | Chroma 官方 ONNX 模型（aws_direct 模式） |

换机器后需重新下载模型；Chroma 练习数据可删掉由 Notebook 重建。
