from __future__ import annotations

import asyncio
import json
from dataclasses import dataclass
from typing import Any
from uuid import uuid4

from app.db import ConfigRepository, Database
from app.llm import LiteLlmGateway
from app.models import AgentCode, Principal
from app.rag import RagService


@dataclass(frozen=True)
class A2ATaskEnvelope:
    """中心编排器内部使用的 A2A 1.0 任务信封。"""

    task_id: str
    context_id: str
    agent_code: AgentCode
    message: str
    context: dict[str, Any]


class AgentRuntime:
    """按 Agent 独立配置执行 ReAct、Plan-and-Execute 或 Reflection。"""

    def __init__(
        self,
        database: Database,
        configs: ConfigRepository,
        llm: LiteLlmGateway,
        rag: RagService,
    ):
        self.database = database
        self.configs = configs
        self.llm = llm
        self.rag = rag
        self._semaphores: dict[tuple[str, int], asyncio.Semaphore] = {}

    async def dispatch(
        self,
        principal: Principal,
        session_id: str,
        agent_code: AgentCode,
        message: str,
        context: dict[str, Any] | None = None,
    ) -> dict[str, Any]:
        envelope = A2ATaskEnvelope(
            task_id=uuid4().hex,
            context_id=session_id,
            agent_code=agent_code,
            message=message,
            context=context or {},
        )
        definition = await self.configs.get_agent(agent_code)
        semaphore_key = (agent_code.value, definition.runtime.max_concurrency)
        semaphore = self._semaphores.setdefault(
            semaphore_key,
            asyncio.Semaphore(definition.runtime.max_concurrency),
        )
        async with semaphore:
            try:
                return await self._execute(principal, envelope, definition)
            except Exception:
                if agent_code in {AgentCode.CHAT, AgentCode.VEHICLE_RAG}:
                    return {
                        "taskId": envelope.task_id,
                        "state": "TASK_STATE_FAILED",
                        "answer": definition.runtime.fallback_reply,
                        "sources": [],
                    }
                raise

    async def _execute(
        self,
        principal: Principal,
        envelope: A2ATaskEnvelope,
        definition,
    ) -> dict[str, Any]:
        if not definition.enabled:
            raise RuntimeError(f"Agent {envelope.agent_code.value} 已停用")
        skill_context = await self._skill_context(definition.skill_codes)
        context = json.dumps(envelope.context, ensure_ascii=False, default=str)
        full_context = f"A2A taskId={envelope.task_id}\n{skill_context}\n{context}"

        async with asyncio.timeout(definition.runtime.timeout_seconds):
            if envelope.agent_code == AgentCode.VEHICLE_RAG:
                items = await self.rag.search(envelope.message, principal.tenant_id)
                retrieval = "\n\n".join(
                    f"[{item.filename}#{item.chunk_id}] {item.content}" for item in items
                )
                answer = await self.llm.complete_text(
                    definition,
                    envelope.message,
                    f"{full_context}\n{retrieval}",
                )
                return {
                    "taskId": envelope.task_id,
                    "state": "TASK_STATE_COMPLETED",
                    "answer": answer,
                    "sources": [
                        {
                            "documentId": item.document_id,
                            "chunkId": item.chunk_id,
                            "filename": item.filename,
                            "score": item.score,
                        }
                        for item in items
                    ],
                }
            if definition.agent_type == "REACT":
                answer = await self.llm.complete_text(
                    definition,
                    envelope.message,
                    full_context,
                )
                return {
                    "taskId": envelope.task_id,
                    "state": "TASK_STATE_COMPLETED",
                    "answer": answer,
                }
            if definition.agent_type == "PLAN_AND_EXECUTE":
                planner = definition.model_copy(
                    update={
                        "prompt_template": (
                            "你是只读规划器。根据任务和上下文返回执行步骤与约束，"
                            "不得调用写工具。任务：{message}\n上下文：{context}"
                        ),
                        "output_schema": {
                            "type": "object",
                            "properties": {
                                "steps": {
                                    "type": "array",
                                    "items": {"type": "string"},
                                },
                                "constraints": {
                                    "type": "array",
                                    "items": {"type": "string"},
                                },
                            },
                            "required": ["steps"],
                        },
                    }
                )
                plan = await self.llm.complete_json(
                    planner,
                    f"先为任务制定计划，不执行写操作：{envelope.message}",
                    full_context,
                )
                execution_context = (
                    f"{full_context}\n经安全规划的执行计划：{json.dumps(plan, ensure_ascii=False)}"
                )
                result = await self.llm.complete_json(
                    definition,
                    envelope.message,
                    execution_context,
                )
            else:
                result = await self.llm.complete_json(
                    definition,
                    envelope.message,
                    full_context,
                )
            if definition.agent_type == "REFLECTION":
                reflected = await self.llm.complete_json(
                    definition,
                    "复核以下初稿，修正遗漏、过度授权和自相矛盾，仅返回修正结果。",
                    json.dumps(result, ensure_ascii=False),
                )
                result = reflected
            return {
                "taskId": envelope.task_id,
                "state": "TASK_STATE_COMPLETED",
                "result": result,
            }

    async def _skill_context(self, codes: list[str]) -> str:
        skills = await self.configs.list_skills()
        selected = [item for item in skills if item["skill_code"] in codes and item["enabled"]]
        return "\n".join(
            f"Skill {item['skill_code']}：{item['instruction_text']}；工具={item['tool_names']}"
            for item in selected
        )
