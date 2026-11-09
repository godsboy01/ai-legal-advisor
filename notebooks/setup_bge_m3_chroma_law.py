#!/usr/bin/env python3
"""
业务向量库初始化：下载 BAAI/bge-m3，在 chroma_law 下新建 Collection。

与练习库 notebooks/data/chroma_learn（MiniLM 384 维）严格分离。
"""

from __future__ import annotations

import os
from pathlib import Path

os.environ.setdefault("HF_ENDPOINT", "https://hf-mirror.com")
os.environ.setdefault("HF_HUB_DOWNLOAD_TIMEOUT", "1200")

import chromadb
from chromadb.utils.embedding_functions import SentenceTransformerEmbeddingFunction

MODEL_NAME = "BAAI/bge-m3"
COLLECTION_NAME = "law_chunks"
EXPECTED_DIM = 1024

ROOT = Path(__file__).resolve().parent
DATA_DIR = ROOT / "data" / "chroma_law"


def main() -> None:
    DATA_DIR.mkdir(parents=True, exist_ok=True)
    print("业务数据目录:", DATA_DIR.resolve())
    print(f"下载/加载 Embedding 模型: {MODEL_NAME} …")
    print("（首次约 2GB，请耐心等待；走 HF 镜像）")

    embedding_fn = SentenceTransformerEmbeddingFunction(model_name=MODEL_NAME)
    sample = embedding_fn(["预热：租赁合同押金返还"])
    dim = len(sample[0])
    print(f"✅ Embedding 就绪，维度: {dim}")
    if dim != EXPECTED_DIM:
        raise SystemExit(f"维度异常：期望 {EXPECTED_DIM}，实际 {dim}")

    client = chromadb.PersistentClient(path=str(DATA_DIR))

    # 若已存在同名集合但可能绑定了错误模型，先删再建
    existing = [c.name for c in client.list_collections()]
    if COLLECTION_NAME in existing:
        print(f"发现已有集合 {COLLECTION_NAME}，删除后重建…")
        client.delete_collection(COLLECTION_NAME)

    collection = client.create_collection(
        name=COLLECTION_NAME,
        metadata={
            "description": "AiLegalAdvisor 法律文献切片向量（业务）",
            "embedding_model": MODEL_NAME,
            "dimension": str(EXPECTED_DIM),
        },
        embedding_function=embedding_fn,
    )

    # 写入 3 条探针数据，确认 add / query 打通
    documents = [
        "第七百零三条 租赁合同是出租人将租赁物交付承租人使用、收益，承租人支付租金的合同。",
        "用人单位自用工之日起超过一个月不满一年未与劳动者订立书面劳动合同的，应当向劳动者每月支付二倍的工资。",
        "当事人一方不履行合同义务或者履行合同义务不符合约定的，应当承担继续履行、采取补救措施或者赔偿损失等违约责任。",
    ]
    ids = ["probe-lease-703", "probe-labor-double", "probe-contract-default"]
    metadatas = [
        {"category": "LEASE", "article_no": "第七百零三条", "chunk_kind": "ARTICLE"},
        {"category": "LABOR", "article_no": "", "chunk_kind": "WINDOW"},
        {"category": "CONTRACT", "article_no": "", "chunk_kind": "WINDOW"},
    ]
    collection.add(documents=documents, ids=ids, metadatas=metadatas)
    print("探针写入条数:", collection.count())

    query = "租房押金和租金合同怎么约定"
    results = collection.query(query_texts=[query], n_results=2)
    print("查询:", query)
    for doc_id, doc, meta, dist in zip(
        results["ids"][0],
        results["documents"][0],
        results["metadatas"][0],
        results["distances"][0],
    ):
        print(f"  - {doc_id} [{meta.get('category')}] distance={dist:.4f}")
        print(f"    {doc[:48]}…")

    print()
    print("✅ 业务 Collection 就绪")
    print(f"   path       = {DATA_DIR.resolve()}")
    print(f"   collection = {COLLECTION_NAME}")
    print(f"   model      = {MODEL_NAME}")
    print(f"   dimension  = {dim}")


if __name__ == "__main__":
    main()
