"""Parent-child ingestion and hybrid RAG retrieval with an optional web fallback."""

import io
import re
import uuid
from dataclasses import dataclass
from typing import Any

from docx import Document
from pypdf import PdfReader

from app.config import Settings
from app.providers import ModelProvider, WebSearchProvider
from app.vector_store import ElasticsearchStore, QdrantStore, stable_point_id


@dataclass(frozen=True)
class ChildChunk:
    document_id: str
    filename: str
    parent_id: str
    child_id: str
    parent_text: str
    text: str

    def payload(self) -> dict[str, Any]:
        return {
            "document_id": self.document_id,
            "filename": self.filename,
            "parent_id": self.parent_id,
            "child_id": self.child_id,
            "parent_text": self.parent_text,
            "text": self.text,
        }


def extract_text(filename: str, content: bytes) -> str:
    """Extract only supported safe text formats; callers cap upload size before this call."""
    suffix = filename.lower().rsplit(".", 1)[-1] if "." in filename else ""
    if suffix == "pdf":
        return "\n".join(page.extract_text() or "" for page in PdfReader(io.BytesIO(content)).pages)
    if suffix == "docx":
        document = Document(io.BytesIO(content))
        return "\n".join(paragraph.text for paragraph in document.paragraphs)
    if suffix in {"txt", "md", "markdown", "csv"}:
        return content.decode("utf-8", errors="replace")
    raise ValueError("仅支持 PDF、DOCX、TXT、Markdown 和 CSV 文件")


def parent_child_split(
    document_id: str,
    filename: str,
    text: str,
    parent_size: int = 1800,
    child_size: int = 450,
    overlap: int = 80,
) -> list[ChildChunk]:
    """Split by paragraph first, then create small searchable children carrying full parent text."""
    normalized = re.sub(r"[\t\u0000]+", " ", text.replace("\r\n", "\n"))
    paragraphs = [re.sub(r"\s+", " ", item).strip() for item in re.split(r"\n{2,}", normalized)]
    paragraphs = [item for item in paragraphs if item]
    parents: list[str] = []
    buffer = ""
    for paragraph in paragraphs:
        if buffer and len(buffer) + len(paragraph) + 1 > parent_size:
            parents.append(buffer)
            buffer = paragraph
        else:
            buffer = f"{buffer}\n{paragraph}".strip()
    if buffer:
        parents.append(buffer)

    chunks: list[ChildChunk] = []
    step = max(1, child_size - overlap)
    for parent_index, parent_text in enumerate(parents):
        parent_id = f"{document_id}:p{parent_index}"
        for child_index, start in enumerate(range(0, len(parent_text), step)):
            child_text = parent_text[start : start + child_size].strip()
            if len(child_text) < 20:
                continue
            chunks.append(
                ChildChunk(
                    document_id=document_id,
                    filename=filename,
                    parent_id=parent_id,
                    child_id=f"{parent_id}:c{child_index}",
                    parent_text=parent_text,
                    text=child_text,
                )
            )
    return chunks


class RagService:
    def __init__(
        self,
        settings: Settings,
        models: ModelProvider,
        qdrant: QdrantStore,
        elasticsearch: ElasticsearchStore,
        web: WebSearchProvider,
    ):
        self.settings = settings
        self.models = models
        self.qdrant = qdrant
        self.elasticsearch = elasticsearch
        self.web = web

    async def ingest(self, document_id: str, filename: str, content: bytes) -> int:
        text = extract_text(filename, content)
        chunks = parent_child_split(document_id, filename, text)
        if not chunks:
            raise ValueError("文件未提取出有效文本")
        vectors = await self.models.embed([chunk.text for chunk in chunks])
        await self.elasticsearch.index_chunks([chunk.payload() for chunk in chunks])
        await self.qdrant.upsert(
            self.settings.cargo_rag_collection,
            [
                (stable_point_id(chunk.child_id), vector, chunk.payload())
                for chunk, vector in zip(chunks, vectors, strict=True)
            ],
        )
        return len(chunks)

    async def delete(self, document_id: str) -> None:
        await self.elasticsearch.delete_document(document_id)
        await self.qdrant.delete_by_field(
            self.settings.cargo_rag_collection, "document_id", document_id
        )

    async def retrieve(self, query: str, limit: int = 5) -> list[dict[str, Any]]:
        query_vector = (await self.models.embed([query]))[0]
        semantic = await self.qdrant.search(
            self.settings.cargo_rag_collection, query_vector, limit=12
        )
        keyword = await self.elasticsearch.search(query, limit=12)
        fused = self._reciprocal_rank_fusion(semantic, keyword)
        candidates = list(fused.values())[:12]
        scores = await self.models.rerank(
            query, [item.get("parent_text", item["text"]) for item in candidates]
        )
        for item, score in zip(candidates, scores, strict=True):
            item["rerank_score"] = score
        candidates.sort(key=lambda item: item["rerank_score"], reverse=True)
        good = [
            item
            for item in candidates
            if item["rerank_score"] >= self.settings.cargo_retrieval_quality_threshold
        ][:limit]
        if good:
            return self._deduplicate_parents(good)
        return await self.web.search(query, limit=limit)

    @staticmethod
    def _reciprocal_rank_fusion(*rankings: list[dict[str, Any]]) -> dict[str, dict[str, Any]]:
        fused: dict[str, dict[str, Any]] = {}
        for ranking in rankings:
            for rank, item in enumerate(ranking, start=1):
                key = str(item.get("child_id") or item.get("id"))
                existing = fused.setdefault(key, {**item, "fusion_score": 0.0})
                existing["fusion_score"] += 1 / (60 + rank)
        return dict(sorted(fused.items(), key=lambda pair: pair[1]["fusion_score"], reverse=True))

    @staticmethod
    def _deduplicate_parents(items: list[dict[str, Any]]) -> list[dict[str, Any]]:
        seen: set[str] = set()
        result: list[dict[str, Any]] = []
        for item in items:
            parent_id = str(item.get("parent_id", uuid.uuid4()))
            if parent_id in seen:
                continue
            seen.add(parent_id)
            result.append(item)
        return result
