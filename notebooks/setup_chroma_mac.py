#!/usr/bin/env python3
"""按远端 Notebook 同款方式：下载 all-MiniLM-L6-v2 + 初始化 Chroma 练习库。"""

from __future__ import annotations

import os
from pathlib import Path

# 与 notebooks/chromadb_basics.ipynb 的 hf_mirror 模式一致
os.environ.setdefault("HF_ENDPOINT", "https://hf-mirror.com")
os.environ.setdefault("HF_HUB_DOWNLOAD_TIMEOUT", "600")

import chromadb
from chromadb.utils.embedding_functions import SentenceTransformerEmbeddingFunction

ROOT = Path(__file__).resolve().parent
DATA_DIR = ROOT / "data" / "chroma_learn"
DATA_DIR.mkdir(parents=True, exist_ok=True)

print("数据目录:", DATA_DIR.resolve())
print("使用 HF 镜像下载 all-MiniLM-L6-v2 …")

embedding_fn = SentenceTransformerEmbeddingFunction(model_name="all-MiniLM-L6-v2")
dim = len(embedding_fn(["预热测试"])[0])
print(f"✅ Embedding 就绪（镜像），维度: {dim}")

client = chromadb.PersistentClient(path=str(DATA_DIR))
COLLECTION_NAME = "legal_demo"
try:
    client.delete_collection(COLLECTION_NAME)
except Exception:
    pass

collection = client.create_collection(
    name=COLLECTION_NAME,
    metadata={"description": "法律条文入门示例"},
    embedding_function=embedding_fn,
)

documents = [
    "劳动者提前三十日以书面形式通知用人单位，可以解除劳动合同。",
    "用人单位自用工之日起超过一个月不满一年未与劳动者订立书面劳动合同的，应当向劳动者每月支付二倍的工资。",
    "租赁物在承租人按照租赁合同占有期限内发生所有权变动的，不影响租赁合同的效力。",
    "因产品存在缺陷造成他人损害的，生产者应当承担侵权责任。",
    "当事人一方不履行合同义务或者履行合同义务不符合约定的，应当承担继续履行、采取补救措施或者赔偿损失等违约责任。",
]
ids = [f"law-{i + 1}" for i in range(len(documents))]
metadatas = [
    {"category": "labor", "title": "解除劳动合同"},
    {"category": "labor", "title": "未签书面合同"},
    {"category": "lease", "title": "买卖不破租赁"},
    {"category": "tort", "title": "产品责任"},
    {"category": "contract", "title": "违约责任"},
]

collection.add(documents=documents, ids=ids, metadatas=metadatas)
print("已写入条数:", collection.count())

query = "公司没签劳动合同怎么办"
results = collection.query(query_texts=[query], n_results=2)
print("查询:", query)
for doc, meta, dist in zip(
    results["documents"][0],
    results["metadatas"][0],
    results["distances"][0],
):
    print(f"  - [{meta.get('category')}] {doc[:40]}…  distance={dist:.4f}")

print("✅ Chroma 练习库就绪:", DATA_DIR.resolve())
