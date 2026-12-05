"""Minimal REST clients for Qdrant and Elasticsearch hybrid retrieval."""

import json
import uuid
from typing import Any

import httpx


class QdrantStore:
    def __init__(self, base_url: str, api_key: str, dimensions: int):
        self.base_url = base_url.rstrip("/")
        self.dimensions = dimensions
        self.headers = {"api-key": api_key} if api_key else {}

    async def ensure_collection(self, collection: str) -> None:
        async with httpx.AsyncClient(timeout=10, headers=self.headers) as client:
            response = await client.get(f"{self.base_url}/collections/{collection}")
            if response.status_code == 200:
                return
            if response.status_code != 404:
                response.raise_for_status()
            created = await client.put(
                f"{self.base_url}/collections/{collection}",
                json={"vectors": {"size": self.dimensions, "distance": "Cosine"}},
            )
            created.raise_for_status()

    async def upsert(
        self, collection: str, rows: list[tuple[str, list[float], dict[str, Any]]]
    ) -> None:
        if not rows:
            return
        await self.ensure_collection(collection)
        points = [
            {"id": point_id, "vector": vector, "payload": payload}
            for point_id, vector, payload in rows
        ]
        async with httpx.AsyncClient(timeout=30, headers=self.headers) as client:
            response = await client.put(
                f"{self.base_url}/collections/{collection}/points",
                params={"wait": "true"},
                json={"points": points},
            )
            response.raise_for_status()

    async def search(
        self,
        collection: str,
        vector: list[float],
        limit: int,
        filters: list[dict[str, Any]] | None = None,
    ) -> list[dict[str, Any]]:
        await self.ensure_collection(collection)
        body: dict[str, Any] = {
            "query": vector,
            "limit": limit,
            "with_payload": True,
        }
        if filters:
            body["filter"] = {"must": filters}
        async with httpx.AsyncClient(timeout=20, headers=self.headers) as client:
            response = await client.post(
                f"{self.base_url}/collections/{collection}/points/query", json=body
            )
            response.raise_for_status()
        result = response.json().get("result", {})
        points = result.get("points", result if isinstance(result, list) else [])
        return [
            {"id": str(item["id"]), "score": float(item.get("score", 0)), **item.get("payload", {})}
            for item in points
        ]

    async def delete_by_field(self, collection: str, field: str, value: Any) -> None:
        await self.ensure_collection(collection)
        async with httpx.AsyncClient(timeout=20, headers=self.headers) as client:
            response = await client.post(
                f"{self.base_url}/collections/{collection}/points/delete",
                params={"wait": "true"},
                json={"filter": {"must": [{"key": field, "match": {"value": value}}]}},
            )
            response.raise_for_status()


class ElasticsearchStore:
    def __init__(self, base_url: str, index_name: str, *, username: str = "", password: str = ""):
        self.base_url = base_url.rstrip("/")
        self.index_name = index_name
        self.auth = httpx.BasicAuth(username, password) if username else None

    async def ensure_index(self) -> None:
        async with httpx.AsyncClient(timeout=10, auth=self.auth) as client:
            response = await client.head(f"{self.base_url}/{self.index_name}")
            if response.status_code == 200:
                return
            if response.status_code != 404:
                response.raise_for_status()
            created = await client.put(
                f"{self.base_url}/{self.index_name}",
                json={
                    "settings": {"number_of_shards": 1},
                    "mappings": {
                        "properties": {
                            "document_id": {"type": "keyword"},
                            "parent_id": {"type": "keyword"},
                            "child_id": {"type": "keyword"},
                            "filename": {"type": "keyword"},
                            "text": {"type": "text", "analyzer": "standard"},
                        }
                    },
                },
            )
            created.raise_for_status()

    async def index_chunks(self, chunks: list[dict[str, Any]]) -> None:
        if not chunks:
            return
        await self.ensure_index()
        lines: list[str] = []
        for chunk in chunks:
            lines.append(
                json.dumps({"index": {"_index": self.index_name, "_id": chunk["child_id"]}})
            )
            lines.append(json.dumps(chunk, ensure_ascii=False))
        payload = "\n".join(lines) + "\n"
        async with httpx.AsyncClient(timeout=30, auth=self.auth) as client:
            response = await client.post(
                f"{self.base_url}/_bulk",
                content=payload.encode(),
                headers={"Content-Type": "application/x-ndjson"},
                params={"refresh": "true"},
            )
            response.raise_for_status()
            if response.json().get("errors"):
                raise RuntimeError("Elasticsearch 批量写入存在失败项")

    async def search(self, query: str, limit: int = 12) -> list[dict[str, Any]]:
        await self.ensure_index()
        body = {
            "size": limit,
            "query": {
                "bool": {
                    "should": [
                        {"match_phrase": {"text": {"query": query, "boost": 3}}},
                        {"match": {"text": {"query": query, "boost": 1.5}}},
                        {"match": {"filename": {"query": query, "boost": 1}}},
                    ],
                    "minimum_should_match": 1,
                }
            },
        }
        async with httpx.AsyncClient(timeout=20, auth=self.auth) as client:
            response = await client.post(f"{self.base_url}/{self.index_name}/_search", json=body)
            response.raise_for_status()
        return [
            {"id": hit["_id"], "score": float(hit.get("_score", 0)), **hit["_source"]}
            for hit in response.json().get("hits", {}).get("hits", [])
        ]

    async def delete_document(self, document_id: str) -> None:
        await self.ensure_index()
        async with httpx.AsyncClient(timeout=20, auth=self.auth) as client:
            response = await client.post(
                f"{self.base_url}/{self.index_name}/_delete_by_query",
                params={"refresh": "true"},
                json={"query": {"term": {"document_id": document_id}}},
            )
            response.raise_for_status()


def stable_point_id(value: str) -> str:
    """Qdrant accepts UUID point IDs; UUID5 keeps repeated ingestion idempotent."""
    return str(uuid.uuid5(uuid.NAMESPACE_URL, value))
