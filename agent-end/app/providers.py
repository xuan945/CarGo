"""LLM, embedding, rerank and optional web-search providers."""

import json
from typing import Any

import httpx
from openai import AsyncOpenAI

from app.config import Settings

try:
    from langfuse import observe
except ImportError:  # Local development can run without the optional telemetry package.

    def observe(*_args, **_kwargs):
        def decorator(function):
            return function

        return decorator


class ModelProvider:
    """OpenAI-compatible Alibaba model adapter used by all agents."""

    def __init__(self, settings: Settings):
        self.settings = settings
        self.client = AsyncOpenAI(
            api_key=settings.dashscope_api_key or "not-configured",
            base_url=settings.dashscope_base_url,
        )

    @property
    def configured(self) -> bool:
        return bool(self.settings.dashscope_api_key)

    @observe(name="qwen-chat", as_type="generation")
    async def chat(
        self,
        messages: list[dict[str, str]],
        *,
        temperature: float = 0.2,
        response_format: dict[str, str] | None = None,
    ) -> str:
        if not self.configured:
            raise RuntimeError("DASHSCOPE_API_KEY 未配置")
        response = await self.client.chat.completions.create(
            model=self.settings.cargo_agent_chat_model,
            messages=messages,
            temperature=temperature,
            response_format=response_format,
        )
        return response.choices[0].message.content or ""

    @observe(name="qwen-embedding")
    async def embed(self, texts: list[str]) -> list[list[float]]:
        if not texts:
            return []
        if not self.configured:
            raise RuntimeError("DASHSCOPE_API_KEY 未配置")
        vectors: list[list[float]] = []
        # qwen3.7 embedding supports at most 20 inputs in one synchronous request.
        for start in range(0, len(texts), 20):
            response = await self.client.embeddings.create(
                model=self.settings.cargo_agent_embedding_model,
                input=texts[start : start + 20],
                dimensions=self.settings.cargo_agent_embedding_dimensions,
            )
            vectors.extend(item.embedding for item in response.data)
        return vectors

    @observe(name="qwen-rerank", as_type="generation")
    async def rerank(self, query: str, documents: list[str]) -> list[float]:
        """Use DashScope's text-rerank endpoint and preserve original document ordering."""
        if not documents:
            return []
        if not self.configured:
            return [0.0] * len(documents)
        # qwen3-rerank uses the workspace compatible-api path, which differs from
        # the compatible-mode chat/embedding base path.
        url = (
            self.settings.cargo_agent_rerank_url
            or self.settings.dashscope_base_url.replace(
                "/compatible-mode/v1", "/compatible-api/v1"
            ).rstrip("/")
            + "/reranks"
        )
        payload = {
            "model": self.settings.cargo_agent_rerank_model,
            "query": query,
            "documents": documents,
            "top_n": len(documents),
            "return_documents": False,
        }
        headers = {"Authorization": f"Bearer {self.settings.dashscope_api_key}"}
        async with httpx.AsyncClient(timeout=30) as client:
            response = await client.post(url, json=payload, headers=headers)
            response.raise_for_status()
        scores = [0.0] * len(documents)
        for item in response.json().get("results", []):
            scores[int(item["index"])] = float(item["relevance_score"])
        return scores

    async def json_chat(self, system: str, user: str) -> dict[str, Any]:
        raw = await self.chat(
            [{"role": "system", "content": system}, {"role": "user", "content": user}],
            temperature=0,
            response_format={"type": "json_object"},
        )
        return json.loads(raw)


class WebSearchProvider:
    """Feature-gated Tavily fallback invoked only when local retrieval quality is low."""

    def __init__(self, settings: Settings):
        self.enabled = settings.cargo_web_search_enabled
        self.api_key = settings.tavily_api_key

    async def search(self, query: str, limit: int = 5) -> list[dict[str, Any]]:
        # Keep this guard in the provider so no caller can accidentally bypass
        # the deployment-level kill switch and issue an external request.
        if not self.enabled or not self.api_key:
            return []
        async with httpx.AsyncClient(timeout=20) as client:
            response = await client.post(
                "https://api.tavily.com/search",
                json={
                    "api_key": self.api_key,
                    "query": query,
                    "max_results": limit,
                    "search_depth": "advanced",
                },
            )
            response.raise_for_status()
        return [
            {
                "title": item.get("title", "联网资料"),
                "url": item.get("url", ""),
                "content": item.get("content", ""),
                "score": float(item.get("score", 0)),
                "source_type": "web",
            }
            for item in response.json().get("results", [])
        ]
