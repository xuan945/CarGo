from __future__ import annotations

import hashlib
import io
import json
import math
import re
from dataclasses import dataclass
from typing import Any

from docx import Document
from fastapi import UploadFile
from pypdf import PdfReader

from app.db import ConfigRepository, Database
from app.llm import LiteLlmGateway
from app.models import AgentCode


@dataclass(frozen=True)
class RetrievalItem:
    chunk_id: int
    document_id: int
    filename: str
    content: str
    score: float


class RagService:
    """汽车资料一次性预处理、索引、查询重写、混合召回与 rerank。"""

    def __init__(
        self,
        database: Database,
        config_repository: ConfigRepository,
        llm: LiteLlmGateway,
        max_upload_bytes: int,
    ):
        self.database = database
        self.config_repository = config_repository
        self.llm = llm
        self.max_upload_bytes = max_upload_bytes

    async def ingest(self, upload: UploadFile, tenant_id: int, user_id: int) -> tuple[int, int]:
        content = await upload.read(self.max_upload_bytes + 1)
        if len(content) > self.max_upload_bytes:
            raise ValueError("资料文件超过允许大小")
        text = self._extract(upload.filename or "document", content)
        chunks = self._chunk(text)
        if not chunks:
            raise ValueError("资料中没有可索引文本")
        embeddings = await self.llm.embed(chunks)
        checksum = hashlib.sha256(content).hexdigest()
        existing = await self.database.fetch_one(
            "SELECT id FROM agent_knowledge_document WHERE tenant_id=%s AND checksum=%s",
            (tenant_id, checksum),
        )
        if existing:
            return int(existing["id"]), len(chunks)
        document_id = await self.database.insert(
            """
            INSERT INTO agent_knowledge_document(
              tenant_id,filename,content_type,checksum,status,chunk_count,created_by
            ) VALUES(%s,%s,%s,%s,'INDEXING',0,%s)
            """,
            (
                tenant_id,
                upload.filename or "document",
                upload.content_type or "application/octet-stream",
                checksum,
                user_id,
            ),
        )
        try:
            for index, (chunk, embedding) in enumerate(zip(chunks, embeddings, strict=True)):
                await self.database.insert(
                    """
                    INSERT INTO agent_knowledge_chunk(
                      document_id,tenant_id,chunk_index,content,embedding_json,metadata_json
                    ) VALUES(%s,%s,%s,%s,%s,%s)
                    """,
                    (
                        document_id,
                        tenant_id,
                        index,
                        chunk,
                        json.dumps(embedding),
                        json.dumps(
                            {"filename": upload.filename, "chunkIndex": index}, ensure_ascii=False
                        ),
                    ),
                )
            await self.database.execute(
                "UPDATE agent_knowledge_document SET status='READY',chunk_count=%s WHERE id=%s",
                (len(chunks), document_id),
            )
        except Exception:
            await self.database.execute(
                "UPDATE agent_knowledge_document SET status='FAILED' WHERE id=%s",
                (document_id,),
            )
            raise
        return document_id, len(chunks)

    async def search(self, query: str, tenant_id: int, limit: int = 6) -> list[RetrievalItem]:
        rewritten = await self._rewrite_query(query)
        query_vector = (await self.llm.embed([rewritten]))[0]
        rows = await self.database.fetch_all(
            """
            SELECT c.id,c.document_id,c.content,c.embedding_json,d.filename
            FROM agent_knowledge_chunk c
            JOIN agent_knowledge_document d ON d.id=c.document_id AND d.status='READY'
            WHERE c.tenant_id IN (1,%s)
            ORDER BY c.id DESC LIMIT 2000
            """,
            (tenant_id,),
        )
        terms = set(re.findall(r"[\w\u4e00-\u9fff]+", rewritten.casefold()))
        candidates: list[RetrievalItem] = []
        for row in rows:
            embedding = self._json(row["embedding_json"])
            dense = self._cosine(query_vector, embedding)
            content_terms = set(re.findall(r"[\w\u4e00-\u9fff]+", row["content"].casefold()))
            lexical = len(terms & content_terms) / max(1, len(terms))
            candidates.append(
                RetrievalItem(
                    chunk_id=int(row["id"]),
                    document_id=int(row["document_id"]),
                    filename=row["filename"],
                    content=row["content"],
                    score=dense * 0.75 + lexical * 0.25,
                )
            )
        top = sorted(candidates, key=lambda item: item.score, reverse=True)[: max(limit * 3, 12)]
        return await self._rerank(query, top, limit)

    async def list_documents(self, tenant_id: int) -> list[dict]:
        return await self.database.fetch_all(
            """
            SELECT id,filename,content_type,status,chunk_count,created_by,created_at,updated_at
            FROM agent_knowledge_document WHERE tenant_id IN (1,%s) ORDER BY id DESC
            """,
            (tenant_id,),
        )

    async def _rewrite_query(self, query: str) -> str:
        definition = await self.config_repository.get_agent(AgentCode.VEHICLE_RAG)
        try:
            result = await self.llm.complete_json(
                definition,
                f"把汽车资料检索问题改写为独立、明确的检索 query，只返回 query 字段：{query}",
            )
            value = result.get("query")
            return value.strip() if isinstance(value, str) and value.strip() else query
        except Exception:
            return query

    async def _rerank(
        self,
        query: str,
        candidates: list[RetrievalItem],
        limit: int,
    ) -> list[RetrievalItem]:
        if not candidates:
            return []
        definition = await self.config_repository.get_agent(AgentCode.VEHICLE_RAG)
        context = "\n".join(f"[{item.chunk_id}] {item.content[:500]}" for item in candidates)
        try:
            result = await self.llm.complete_json(
                definition,
                f"对候选片段按与问题相关性排序，返回 chunkIds 数组。问题：{query}",
                context,
            )
            order = [int(item) for item in result.get("chunkIds", [])]
            index = {item.chunk_id: item for item in candidates}
            ranked = [index[item] for item in order if item in index]
            ranked.extend(item for item in candidates if item.chunk_id not in set(order))
            return ranked[:limit]
        except Exception:
            return candidates[:limit]

    @staticmethod
    def _extract(filename: str, content: bytes) -> str:
        suffix = filename.lower().rsplit(".", 1)[-1] if "." in filename else "txt"
        if suffix == "pdf":
            return "\n".join(
                page.extract_text() or "" for page in PdfReader(io.BytesIO(content)).pages
            )
        if suffix == "docx":
            return "\n".join(
                paragraph.text for paragraph in Document(io.BytesIO(content)).paragraphs
            )
        return content.decode("utf-8", errors="replace")

    @staticmethod
    def _chunk(text: str, size: int = 900, overlap: int = 120) -> list[str]:
        normalized = re.sub(r"\r\n?", "\n", text)
        normalized = re.sub(r"[ \t]+", " ", normalized).strip()
        chunks = []
        start = 0
        while start < len(normalized):
            end = min(len(normalized), start + size)
            if end < len(normalized):
                boundary = max(
                    normalized.rfind("\n", start, end), normalized.rfind("。", start, end)
                )
                if boundary > start + size // 2:
                    end = boundary + 1
            value = normalized[start:end].strip()
            if value:
                chunks.append(value)
            if end >= len(normalized):
                break
            start = max(start + 1, end - overlap)
        return chunks

    @staticmethod
    def _cosine(left: list[float], right: list[float]) -> float:
        size = min(len(left), len(right))
        if size == 0:
            return 0.0
        dot = sum(left[index] * right[index] for index in range(size))
        left_norm = math.sqrt(sum(left[index] ** 2 for index in range(size)))
        right_norm = math.sqrt(sum(right[index] ** 2 for index in range(size)))
        return dot / (left_norm * right_norm) if left_norm and right_norm else 0.0

    @staticmethod
    def _json(value: Any) -> list[float]:
        return list(value if isinstance(value, list) else json.loads(value))
