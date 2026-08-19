from __future__ import annotations

from collections.abc import Callable
from typing import Any
from uuid import uuid4

from fastapi import APIRouter, Depends, File, Header, HTTPException, UploadFile

from app.db import ConfigRepository
from app.java_client import AgentAuthorization
from app.memory import MemoryService
from app.models import (
    AgentDefinition,
    ChatRequest,
    KnowledgeIngestResponse,
    LlmBinding,
    Principal,
    ResumeRequest,
    SafetyRule,
    SkillDefinition,
)
from app.rag import RagService
from app.security import JwtAuthenticator
from app.workflow import WorkflowService


def response(data: Any, request_id: str | None = None) -> dict[str, Any]:
    return {"code": "SUCCESS", "data": data, "requestId": request_id or uuid4().hex}


def create_api_router(
    authenticator: JwtAuthenticator,
    authorization: AgentAuthorization,
    configs: ConfigRepository,
    memory: MemoryService,
    rag: RagService,
    workflow_provider: Callable[[], WorkflowService],
) -> APIRouter:
    router = APIRouter(prefix="/api/v1/agent", tags=["agent"])

    async def principal(
        authorization_header: str | None = Header(default=None, alias="Authorization"),
    ):
        value = authenticator.verify(authorization_header)
        try:
            await authorization.require_use(value)
        except PermissionError as exception:
            raise HTTPException(status_code=403, detail=str(exception)) from exception
        return value

    async def admin(current: Principal = Depends(principal)):
        try:
            await authorization.require_admin(current)
        except PermissionError as exception:
            raise HTTPException(status_code=403, detail=str(exception)) from exception
        return current

    @router.get("/health")
    async def health():
        return response({"status": "UP"})

    @router.post("/chat", response_model=dict)
    async def chat(request: ChatRequest, current: Principal = Depends(principal)):
        return response((await workflow_provider().start(current, request)).model_dump(mode="json"))

    @router.get("/runs/{run_id}")
    async def get_run(run_id: str, current: Principal = Depends(principal)):
        return response(
            (await workflow_provider().get_run(current, run_id)).model_dump(mode="json")
        )

    @router.post("/runs/{run_id}/resume")
    async def resume(run_id: str, request: ResumeRequest, current: Principal = Depends(principal)):
        try:
            await authorization.require_execute(current)
        except PermissionError as exception:
            raise HTTPException(status_code=403, detail=str(exception)) from exception
        result = await workflow_provider().resume(
            current,
            run_id,
            request.approved,
            request.edited_behavior_list,
        )
        return response(result.model_dump(mode="json"))

    @router.post("/runs/{run_id}/cancel")
    async def cancel(run_id: str, current: Principal = Depends(principal)):
        await workflow_provider().cancel(current, run_id)
        return response(None)

    @router.get("/sessions")
    async def sessions(current: Principal = Depends(principal)):
        return response(await memory.list_sessions(current))

    @router.get("/sessions/{session_id}/messages")
    async def messages(session_id: str, current: Principal = Depends(principal)):
        return response(await memory.messages(current, session_id))

    @router.get("/config/agents")
    async def list_agents(current: Principal = Depends(admin)):
        return response([item.model_dump(mode="json") for item in await configs.list_agents()])

    @router.put("/config/agents/{agent_code}")
    async def save_agent(
        agent_code: str,
        request: AgentDefinition,
        current: Principal = Depends(admin),
    ):
        if request.agent_code.value != agent_code:
            raise HTTPException(status_code=400, detail="Agent 编码不可修改")
        return response((await configs.save_agent(request)).model_dump(mode="json"))

    @router.get("/config/llms")
    async def list_llms(current: Principal = Depends(admin)):
        return response([item.model_dump(mode="json") for item in await configs.list_llms()])

    @router.put("/config/llms/{code}")
    async def save_llm(code: str, request: LlmBinding, current: Principal = Depends(admin)):
        if request.code != code:
            raise HTTPException(status_code=400, detail="LLM 编码不可修改")
        return response((await configs.save_llm(request)).model_dump(mode="json"))

    @router.get("/config/skills")
    async def list_skills(current: Principal = Depends(admin)):
        return response(await configs.list_skills())

    @router.put("/config/skills/{skill_code}")
    async def save_skill(
        skill_code: str,
        request: SkillDefinition,
        current: Principal = Depends(admin),
    ):
        if request.skill_code != skill_code:
            raise HTTPException(status_code=400, detail="Skill 编码不可修改")
        return response((await configs.save_skill(request)).model_dump(mode="json"))

    @router.get("/config/safety-rules")
    async def safety_rules(current: Principal = Depends(admin)):
        return response(
            [
                item.model_dump(mode="json")
                for item in await configs.list_safety_rules(include_disabled=True)
            ]
        )

    @router.put("/config/safety-rules/{rule_code}")
    async def save_safety_rule(
        rule_code: str,
        request: SafetyRule,
        current: Principal = Depends(admin),
    ):
        if request.rule_code != rule_code:
            raise HTTPException(status_code=400, detail="安全规则编码不可修改")
        return response((await configs.save_safety_rule(request)).model_dump(mode="json"))

    @router.post("/knowledge")
    async def ingest(
        upload: UploadFile = File(...),
        current: Principal = Depends(admin),
    ):
        try:
            document_id, chunk_count = await rag.ingest(
                upload,
                current.tenant_id,
                current.user_id,
            )
        except ValueError as exception:
            raise HTTPException(status_code=400, detail=str(exception)) from exception
        result = KnowledgeIngestResponse(
            document_id=document_id,
            filename=upload.filename or "document",
            chunk_count=chunk_count,
            status="READY",
        )
        return response(result.model_dump(mode="json"))

    @router.get("/knowledge")
    async def documents(current: Principal = Depends(admin)):
        return response(await rag.list_documents(current.tenant_id))

    return router
