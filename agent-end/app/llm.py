from __future__ import annotations

import asyncio
import hashlib
import json
import math
import os
from typing import Any

from litellm import acompletion, aembedding

from app.config import Settings
from app.db import ConfigRepository
from app.models import AgentDefinition, LlmBinding


class LiteLlmGateway:
    """LiteLLM 统一模型网关，支持 Agent 级参数覆盖与模型故障转移。"""

    def __init__(self, settings: Settings, repository: ConfigRepository):
        self.settings = settings
        self.repository = repository

    async def complete_text(
        self,
        definition: AgentDefinition,
        message: str,
        context: str = "",
    ) -> str:
        result = await self._complete(definition, message, context, json_mode=False)
        return str(result)

    async def complete_json(
        self,
        definition: AgentDefinition,
        message: str,
        context: str = "",
    ) -> dict[str, Any]:
        result = await self._complete(definition, message, context, json_mode=True)
        if isinstance(result, dict):
            return result
        try:
            return json.loads(self._extract_json(str(result)))
        except (json.JSONDecodeError, ValueError):
            return {"summary": str(result), "raw": str(result)}

    async def _complete(
        self,
        definition: AgentDefinition,
        message: str,
        context: str,
        json_mode: bool,
    ) -> Any:
        prompt = definition.prompt_template.replace("{message}", message).replace(
            "{context}", context
        )
        bindings = await self.repository.get_llms(definition.llm_codes)
        last_error: Exception | None = None
        for binding in bindings:
            kwargs = self._kwargs(binding, definition)
            if json_mode:
                kwargs["response_format"] = {
                    "type": "json_schema",
                    "json_schema": {
                        "name": f"{definition.agent_code.value.lower()}_output",
                        "strict": False,
                        "schema": definition.output_schema,
                    },
                }

            async def call(call_kwargs=kwargs):
                response = await acompletion(
                    messages=[{"role": "user", "content": prompt}],
                    **call_kwargs,
                )
                return response.choices[0].message.content or ""

            for index in range(definition.runtime.retries + 1):
                try:
                    return await asyncio.wait_for(
                        call(),
                        timeout=definition.runtime.timeout_seconds,
                    )
                except Exception as exception:
                    last_error = exception
                    if index < definition.runtime.retries:
                        await asyncio.sleep(min(2**index, 5))
        raise RuntimeError("所有 LLM 绑定调用失败") from last_error

    async def embed(self, texts: list[str]) -> list[list[float]]:
        if not texts:
            return []
        try:
            response = await aembedding(
                model=self.settings.default_embedding,
                input=texts,
                api_base=self.settings.default_llm_base_url,
                timeout=self.settings.default_call_timeout_seconds,
            )
            return [list(item["embedding"]) for item in response.data]
        except Exception:
            # 开发环境无 embedding 服务时使用稳定哈希向量，保证索引流程可验证
            return [self._hash_embedding(text) for text in texts]

    def _kwargs(self, binding: LlmBinding, definition: AgentDefinition) -> dict[str, Any]:
        api_key = os.getenv(binding.api_key_env, "") if binding.api_key_env else None
        return {
            "model": binding.model,
            "api_base": binding.api_base or self.settings.default_llm_base_url,
            "api_key": api_key,
            "temperature": (
                definition.llm_options.temperature
                if definition.llm_options.temperature is not None
                else binding.temperature
                if binding.temperature is not None
                else self.settings.default_temperature
            ),
            "max_tokens": (
                definition.llm_options.max_tokens
                or binding.max_tokens
                or self.settings.default_max_tokens
            ),
            "timeout": (
                definition.llm_options.timeout_seconds
                or binding.timeout_seconds
                or self.settings.default_call_timeout_seconds
            ),
        }

    @staticmethod
    def _extract_json(value: str) -> str:
        start = value.find("{")
        end = value.rfind("}")
        if start < 0 or end <= start:
            raise ValueError("模型未返回 JSON 对象")
        return value[start : end + 1]

    @staticmethod
    def _hash_embedding(text: str, dimensions: int = 256) -> list[float]:
        vector = [0.0] * dimensions
        normalized = text.casefold()
        for index in range(max(1, len(normalized) - 2)):
            token = normalized[index : index + 3]
            digest = hashlib.sha256(token.encode("utf-8")).digest()
            slot = int.from_bytes(digest[:4], "big") % dimensions
            vector[slot] += 1.0
        magnitude = math.sqrt(sum(item * item for item in vector)) or 1.0
        return [item / magnitude for item in vector]
