"""
本地 BGE-M3 + Chroma 向量服务（供 Java KnowledgeRagStore HTTP 调用）。

启动：
  conda activate ailegal-rag
  cd notebooks/rag_service
  export HF_ENDPOINT=https://hf-mirror.com
  uvicorn main:app --host 127.0.0.1 --port 8001
"""

from __future__ import annotations

import os
from pathlib import Path
from typing import Any

os.environ.setdefault("HF_ENDPOINT", "https://hf-mirror.com")
os.environ.setdefault("HF_HUB_DOWNLOAD_TIMEOUT", "1200")

import chromadb
from chromadb.utils.embedding_functions import SentenceTransformerEmbeddingFunction
from fastapi import FastAPI, HTTPException
from pydantic import BaseModel, ConfigDict, Field
from pydantic.alias_generators import to_camel

MODEL_NAME = os.environ.get("RAG_BGE_MODEL", "BAAI/bge-m3")
COLLECTION_NAME = os.environ.get("RAG_CHROMA_COLLECTION", "law_chunks")
DATA_DIR = Path(
    os.environ.get(
        "RAG_CHROMA_PATH",
        str(Path(__file__).resolve().parents[1] / "data" / "chroma_law"),
    )
)

app = FastAPI(title="AiLegalAdvisor Chroma RAG", version="0.1.0")

_embedding_fn: SentenceTransformerEmbeddingFunction | None = None
_collection = None


class CamelModel(BaseModel):
    """同时接受 camelCase（Java）与 snake_case。"""

    model_config = ConfigDict(
        alias_generator=to_camel,
        populate_by_name=True,
    )


class UpsertItem(CamelModel):
    id: str = Field(..., description="与 MySQL law_chunk.id 一致")
    document: str = Field(..., description="用于向量化的文本")
    document_id: str | None = None
    title: str | None = None
    article_no: str | None = None
    chapter_path: str | None = None
    chunk_kind: str | None = None
    category: str | None = None


class UpsertRequest(CamelModel):
    items: list[UpsertItem]


class QueryRequest(CamelModel):
    query: str
    top_k: int = 8


class DeleteRequest(CamelModel):
    ids: list[str] | None = None
    document_id: str | None = None


def get_collection():
    global _embedding_fn, _collection
    if _collection is not None:
        return _collection
    DATA_DIR.mkdir(parents=True, exist_ok=True)
    _embedding_fn = SentenceTransformerEmbeddingFunction(model_name=MODEL_NAME)
    client = chromadb.PersistentClient(path=str(DATA_DIR))
    names = {c.name for c in client.list_collections()}
    if COLLECTION_NAME in names:
        _collection = client.get_collection(
            name=COLLECTION_NAME,
            embedding_function=_embedding_fn,
        )
    else:
        _collection = client.create_collection(
            name=COLLECTION_NAME,
            metadata={
                "description": "AiLegalAdvisor 法律文献切片向量（业务）",
                "embedding_model": MODEL_NAME,
            },
            embedding_function=_embedding_fn,
        )
    return _collection


@app.on_event("startup")
def startup() -> None:
    get_collection()
    get_collection().query(query_texts=["预热"], n_results=1)
    print(f"RAG service ready model={MODEL_NAME} path={DATA_DIR} collection={COLLECTION_NAME}")


@app.get("/health")
def health() -> dict[str, Any]:
    col = get_collection()
    return {
        "ok": True,
        "model": MODEL_NAME,
        "collection": COLLECTION_NAME,
        "path": str(DATA_DIR.resolve()),
        "count": col.count(),
    }


@app.post("/rag/upsert")
def upsert(req: UpsertRequest) -> dict[str, Any]:
    if not req.items:
        return {"upserted": 0}
    col = get_collection()
    ids: list[str] = []
    documents: list[str] = []
    metadatas: list[dict[str, str]] = []
    for item in req.items:
        if not item.id or not item.document.strip():
            continue
        ids.append(str(item.id))
        documents.append(item.document)
        meta: dict[str, str] = {}
        if item.document_id:
            meta["document_id"] = str(item.document_id)
        if item.title:
            meta["title"] = item.title[:500]
        if item.article_no:
            meta["article_no"] = item.article_no
        if item.chapter_path:
            meta["chapter_path"] = item.chapter_path[:500]
        if item.chunk_kind:
            meta["chunk_kind"] = item.chunk_kind
        if item.category:
            meta["category"] = item.category
        metadatas.append(meta)
    if not ids:
        return {"upserted": 0}
    col.upsert(ids=ids, documents=documents, metadatas=metadatas)
    return {"upserted": len(ids), "count": col.count()}


@app.post("/rag/query")
def query(req: QueryRequest) -> dict[str, Any]:
    if not req.query.strip():
        raise HTTPException(status_code=400, detail="query 不能为空")
    top_k = max(1, min(req.top_k, 50))
    col = get_collection()
    if col.count() == 0:
        return {"hits": []}
    result = col.query(query_texts=[req.query], n_results=min(top_k, col.count()))
    hits = []
    ids = result.get("ids") or [[]]
    distances = result.get("distances") or [[]]
    metadatas = result.get("metadatas") or [[]]
    documents = result.get("documents") or [[]]
    for i, chunk_id in enumerate(ids[0]):
        dist = distances[0][i] if i < len(distances[0]) else 1.0
        score = 1.0 / (1.0 + float(dist))
        meta = metadatas[0][i] if i < len(metadatas[0]) else {}
        hits.append(
            {
                "id": chunk_id,
                "score": score,
                "distance": float(dist),
                "document": documents[0][i] if i < len(documents[0]) else "",
                "metadata": meta or {},
            }
        )
    return {"hits": hits}


@app.post("/rag/delete")
def delete(req: DeleteRequest) -> dict[str, Any]:
    col = get_collection()
    if req.ids:
        col.delete(ids=[str(i) for i in req.ids])
        return {"deleted": "ids", "count": col.count()}
    if req.document_id:
        col.delete(where={"document_id": str(req.document_id)})
        return {"deleted": "document_id", "count": col.count()}
    raise HTTPException(status_code=400, detail="请提供 ids 或 document_id")
