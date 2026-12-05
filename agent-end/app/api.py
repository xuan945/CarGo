"""FastAPI routes for authenticated chat sessions and super-admin RAG management."""

from typing import Annotated, Any

from fastapi import APIRouter, Depends, File, HTTPException, Request, UploadFile, status

from app.database import Database
from app.graph import AgentGraph
from app.memory import ConversationMemory
from app.models import (
    ChatRequest,
    ChatResponse,
    ConfirmationRequest,
    DocumentResponse,
    MessageResponse,
    Principal,
    SessionCreate,
    SessionResponse,
)
from app.rag import RagService
from app.security import current_customer, current_super_admin

router = APIRouter(prefix="/api/v1/agent", tags=["agent"])


def database(request: Request) -> Database:
    return request.app.state.database


def graph(request: Request) -> AgentGraph:
    return request.app.state.graph


def memory(request: Request) -> ConversationMemory:
    return request.app.state.memory


def rag(request: Request) -> RagService:
    return request.app.state.rag


@router.post("/sessions", response_model=SessionResponse, status_code=201)
def create_session(
    payload: SessionCreate,
    principal: Annotated[Principal, Depends(current_customer)],
    db: Annotated[Database, Depends(database)],
) -> SessionResponse:
    return db.create_session(principal.user_id, payload.title)


@router.get("/sessions", response_model=list[SessionResponse])
def list_sessions(
    principal: Annotated[Principal, Depends(current_customer)],
    db: Annotated[Database, Depends(database)],
) -> list[SessionResponse]:
    return db.list_sessions(principal.user_id)


@router.delete("/sessions/{session_id}", status_code=204)
def archive_session(
    session_id: str,
    principal: Annotated[Principal, Depends(current_customer)],
    db: Annotated[Database, Depends(database)],
) -> None:
    try:
        db.archive_session(session_id, principal.user_id)
    except LookupError as exc:
        raise HTTPException(status_code=404, detail="对话不存在") from exc


@router.get("/sessions/{session_id}/messages", response_model=list[MessageResponse])
def list_messages(
    session_id: str,
    principal: Annotated[Principal, Depends(current_customer)],
    db: Annotated[Database, Depends(database)],
) -> list[MessageResponse]:
    try:
        return db.list_messages(session_id, principal.user_id)
    except LookupError as exc:
        raise HTTPException(status_code=404, detail="对话不存在") from exc


@router.post("/sessions/{session_id}/messages", response_model=ChatResponse)
async def chat(
    session_id: str,
    payload: ChatRequest,
    principal: Annotated[Principal, Depends(current_customer)],
    db: Annotated[Database, Depends(database)],
    agent_graph: Annotated[AgentGraph, Depends(graph)],
    conversation_memory: Annotated[ConversationMemory, Depends(memory)],
) -> ChatResponse:
    try:
        db.require_session(session_id, principal.user_id)
    except LookupError as exc:
        raise HTTPException(status_code=404, detail="对话不存在") from exc
    recent_messages = db.recent_messages(session_id, principal.user_id, rounds=3)
    user_message = db.add_message(session_id, principal.user_id, "user", payload.message.strip())
    try:
        state = await agent_graph.chat(
            principal,
            session_id,
            payload.message.strip(),
            recent_messages,
        )
    except Exception as exc:
        raise HTTPException(
            status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
            detail=f"AI 服务暂时不可用：{exc}",
        ) from exc
    assistant_message = db.add_message(
        session_id,
        principal.user_id,
        "assistant",
        state.get("answer", ""),
        {
            "route": state.get("route", ""),
            "sources": state.get("sources", []),
            "requiresConfirmation": state.get("requires_confirmation", False),
            "pendingAction": state.get("pending_action"),
        },
    )
    await _remember_safely(
        conversation_memory,
        principal.user_id,
        session_id,
        user_message.id,
        user_message.content,
        assistant_message.id,
        assistant_message.content,
    )
    return _chat_response(session_id, state)


@router.post("/sessions/{session_id}/confirm", response_model=ChatResponse)
async def confirm(
    session_id: str,
    payload: ConfirmationRequest,
    principal: Annotated[Principal, Depends(current_customer)],
    db: Annotated[Database, Depends(database)],
    agent_graph: Annotated[AgentGraph, Depends(graph)],
    conversation_memory: Annotated[ConversationMemory, Depends(memory)],
) -> ChatResponse:
    try:
        db.require_session(session_id, principal.user_id)
        state = await agent_graph.confirm(
            principal,
            session_id,
            {
                "approved": payload.approved,
                "contact_name": payload.contact_name,
                "mobile": payload.mobile,
                "appointment_at": payload.appointment_at.isoformat()
                if payload.appointment_at
                else None,
            },
        )
    except LookupError as exc:
        raise HTTPException(status_code=404, detail="对话不存在") from exc
    except Exception as exc:
        raise HTTPException(status_code=409, detail=f"当前没有可确认的操作：{exc}") from exc
    decision_text = "确认提交" if payload.approved else "取消提交"
    user_message = db.add_message(session_id, principal.user_id, "user", decision_text)
    assistant_message = db.add_message(
        session_id,
        principal.user_id,
        "assistant",
        state.get("answer", ""),
        {"route": state.get("route", "onsite_inventory")},
    )
    await _remember_safely(
        conversation_memory,
        principal.user_id,
        session_id,
        user_message.id,
        user_message.content,
        assistant_message.id,
        assistant_message.content,
    )
    return _chat_response(session_id, state)


@router.get("/admin/rag/documents", response_model=list[DocumentResponse])
def list_documents(
    _: Annotated[Principal, Depends(current_super_admin)],
    db: Annotated[Database, Depends(database)],
) -> list[DocumentResponse]:
    return db.list_documents()


@router.post("/admin/rag/documents", response_model=DocumentResponse, status_code=201)
async def upload_document(
    file: Annotated[UploadFile, File(...)],
    principal: Annotated[Principal, Depends(current_super_admin)],
    db: Annotated[Database, Depends(database)],
    rag_service: Annotated[RagService, Depends(rag)],
) -> DocumentResponse:
    content = await file.read(20 * 1024 * 1024 + 1)
    if len(content) > 20 * 1024 * 1024:
        raise HTTPException(status_code=413, detail="知识库文件不能超过 20 MB")
    document_id = db.create_document(
        file.filename or "unnamed",
        file.content_type or "application/octet-stream",
        principal.user_id,
    )
    try:
        chunk_count = await rag_service.ingest(document_id, file.filename or "unnamed", content)
        db.finish_document(document_id, chunk_count)
    except Exception as exc:
        db.fail_document(document_id, str(exc))
        raise HTTPException(status_code=422, detail=f"知识库处理失败：{exc}") from exc
    return next(item for item in db.list_documents() if item.id == document_id)


@router.delete("/admin/rag/documents/{document_id}", status_code=204)
async def delete_document(
    document_id: str,
    _: Annotated[Principal, Depends(current_super_admin)],
    db: Annotated[Database, Depends(database)],
    rag_service: Annotated[RagService, Depends(rag)],
) -> None:
    try:
        await rag_service.delete(document_id)
        db.delete_document(document_id)
    except LookupError as exc:
        raise HTTPException(status_code=404, detail="知识库文件不存在") from exc


def _chat_response(session_id: str, state: dict[str, Any]) -> ChatResponse:
    return ChatResponse(
        session_id=session_id,
        answer=state.get("answer", ""),
        route=state.get("route", ""),
        sources=state.get("sources", []),
        requires_confirmation=state.get("requires_confirmation", False),
        pending_action=state.get("pending_action"),
        trace_id=state.get("trace_id", ""),
    )


async def _remember_safely(
    conversation_memory: ConversationMemory,
    user_id: int,
    session_id: str,
    user_message_id: str,
    user_text: str,
    assistant_message_id: str,
    assistant_text: str,
) -> None:
    try:
        await conversation_memory.remember_turn(
            user_id,
            session_id,
            user_message_id,
            user_text,
            assistant_message_id,
            assistant_text,
        )
    except Exception:  # noqa: BLE001 - memory is explicitly best-effort after durable message write
        # Qdrant failure must not erase an otherwise successful conversational turn.
        return
