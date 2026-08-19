from __future__ import annotations

from contextlib import asynccontextmanager
from pathlib import Path

from fastapi import FastAPI, Request
from fastapi.middleware.cors import CORSMiddleware
from fastapi.responses import JSONResponse
from langgraph.checkpoint.sqlite.aio import AsyncSqliteSaver

from app.a2a_server import create_a2a_routes
from app.agent_runtime import AgentRuntime
from app.api import create_api_router
from app.config import get_settings
from app.db import ConfigRepository, Database
from app.java_client import AgentAuthorization, PermissionToolClient
from app.llm import LiteLlmGateway
from app.mcp_server import configure_mcp, mcp
from app.memory import MemoryService
from app.rag import RagService
from app.security import JwtAuthenticator, SafetyService
from app.workflow import WorkflowService

settings = get_settings()
database = Database(settings)
configs = ConfigRepository(database)
permission_tools = PermissionToolClient(settings)
authorization = AgentAuthorization(permission_tools)
llm = LiteLlmGateway(settings, configs)
rag = RagService(database, configs, llm, settings.max_upload_bytes)
memory = MemoryService(database, configs, llm)
safety = SafetyService(configs)
authenticator = JwtAuthenticator(settings)
runtime = AgentRuntime(database, configs, llm, rag)
configure_mcp(permission_tools, rag)

checkpoint_context = None
workflows: WorkflowService | None = None


def workflow_provider() -> WorkflowService:
    if workflows is None:
        raise RuntimeError("Agent 工作流尚未初始化")
    return workflows


@asynccontextmanager
async def lifespan(application: FastAPI):
    global checkpoint_context, workflows
    await database.execute_script(
        Path(__file__).resolve().parent.parent / "resources" / "schema.sql"
    )
    await database.ensure_runtime_schema()
    await configs.bootstrap_agents()
    settings.checkpoint_path.parent.mkdir(parents=True, exist_ok=True)
    checkpoint_context = AsyncSqliteSaver.from_conn_string(str(settings.checkpoint_path))
    checkpointer = await checkpoint_context.__aenter__()
    workflows = WorkflowService(database, safety, runtime, memory, permission_tools, checkpointer)
    async with mcp.session_manager.run():
        yield
    await permission_tools.close()
    await checkpoint_context.__aexit__(None, None, None)


app = FastAPI(
    title="CarGo Agent Service",
    version="0.1.0",
    lifespan=lifespan,
)
app.router.routes.extend(create_a2a_routes(settings, runtime))
app.add_middleware(
    CORSMiddleware,
    allow_origins=["http://127.0.0.1:5173", "http://localhost:5173"],
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)
api_router = create_api_router(
    authenticator,
    authorization,
    configs,
    memory,
    rag,
    workflow_provider,
)
app.router.routes.extend(api_router.routes)


@app.middleware("http")
async def protect_internal_protocols(request: Request, call_next):
    if request.url.path.startswith(("/mcp", "/a2a", "/.well-known/agent-card")):
        token = request.headers.get("X-Internal-Token")
        if token != settings.permission_internal_token:
            return JSONResponse(status_code=403, content={"code": "INTERNAL_ACCESS_DENIED"})
    return await call_next(request)


app.mount("/mcp", mcp.streamable_http_app())


@app.exception_handler(LookupError)
async def not_found_error(request: Request, exception: LookupError):
    return JSONResponse(
        status_code=404,
        content={"code": "NOT_FOUND", "message": str(exception)},
    )


@app.exception_handler(ValueError)
async def validation_error(request: Request, exception: ValueError):
    return JSONResponse(
        status_code=400,
        content={"code": "INVALID_ARGUMENT", "message": str(exception)},
    )


@app.get("/actuator/health")
async def actuator_health():
    return {"status": "UP"}
