# AiLegalAdvisor 本地 BGE + Chroma RAG 服务

Java `application-dev.yml` 默认：`embedding-enabled=true`、`vector-store=chroma`、`chroma-base-url=http://127.0.0.1:8001`。  
**本服务未启动时后端仍可启动**，向量探测失败后降级为关键词检索。

## 启动（macOS / Conda）

```bash
source ~/miniconda3/etc/profile.d/conda.sh
conda activate ailegal-rag
pip install -i https://pypi.tuna.tsinghua.edu.cn/simple fastapi "uvicorn[standard]"

cd notebooks/rag_service
export HF_ENDPOINT=https://hf-mirror.com
uvicorn main:app --host 127.0.0.1 --port 8001
```

## 启动（Windows / 本机 Python314）

```powershell
# 依赖（已装可跳过）
D:\WorkSpace\Python314\python.exe -m pip install -i https://pypi.tuna.tsinghua.edu.cn/simple `
  fastapi "uvicorn[standard]" chromadb sentence-transformers

# 方式 A：脚本
.\notebooks\rag_service\start_rag_windows.ps1

# 方式 B：手工
cd notebooks\rag_service
$env:HF_ENDPOINT = "https://hf-mirror.com"
D:\WorkSpace\Python314\python.exe -m uvicorn main:app --host 127.0.0.1 --port 8001
```

首次加载 **bge-m3** 需从 HF 镜像下载（约 2GB+），可能需数分钟到十几分钟。健康检查：

```bash
curl -s http://127.0.0.1:8001/health
```

## 接口

| 方法 | 路径 | 说明 |
|------|------|------|
| GET | `/health` | 探活 + 集合条数 |
| POST | `/rag/upsert` | 写入/更新向量 |
| POST | `/rag/query` | 语义检索 |
| POST | `/rag/delete` | 按 id 或 document_id 删除 |

默认数据目录：`../data/chroma_law`，集合：`law_chunks`，模型：`BAAI/bge-m3`。
