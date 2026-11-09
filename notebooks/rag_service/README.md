# AiLegalAdvisor 本地 BGE + Chroma RAG 服务

## 启动

```bash
source ~/miniconda3/etc/profile.d/conda.sh
conda activate ailegal-rag
pip install -i https://pypi.tuna.tsinghua.edu.cn/simple fastapi "uvicorn[standard]"

cd notebooks/rag_service
export HF_ENDPOINT=https://hf-mirror.com
uvicorn main:app --host 127.0.0.1 --port 8001
```

首次加载 bge-m3 可能需几十秒。健康检查：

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
