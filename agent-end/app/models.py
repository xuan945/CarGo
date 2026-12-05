"""HTTP and graph data contracts used across the AI service."""

from datetime import datetime
from typing import Any, Literal, TypedDict

from pydantic import BaseModel, Field


class Principal(BaseModel):
    user_id: int
    username: str
    actor_type: Literal["CUSTOMER", "INTERNAL"]
    tenant_id: int = 0


class SessionCreate(BaseModel):
    title: str = Field(default="新对话", max_length=80)


class SessionResponse(BaseModel):
    id: str
    title: str
    created_at: datetime
    updated_at: datetime


class MessageResponse(BaseModel):
    id: str
    role: Literal["user", "assistant"]
    content: str
    created_at: datetime
    metadata: dict[str, Any] = Field(default_factory=dict)


class ChatRequest(BaseModel):
    message: str = Field(min_length=1, max_length=8000)


class ChatResponse(BaseModel):
    session_id: str
    answer: str
    route: str
    sources: list[dict[str, Any]] = Field(default_factory=list)
    requires_confirmation: bool = False
    pending_action: dict[str, Any] | None = None
    trace_id: str


class ConfirmationRequest(BaseModel):
    approved: bool
    contact_name: str | None = Field(default=None, max_length=100)
    mobile: str | None = Field(default=None, max_length=24)
    appointment_at: datetime | None = None


class DocumentResponse(BaseModel):
    id: str
    filename: str
    status: str
    chunk_count: int
    created_at: datetime


class AgentState(TypedDict, total=False):
    user_id: int
    username: str
    session_id: str
    trace_id: str
    user_input: str
    rewritten_query: str
    recent_messages: list[dict[str, str]]
    recalled_memories: list[dict[str, Any]]
    route: str
    answer: str
    sources: list[dict[str, Any]]
    pending_action: dict[str, Any] | None
    requires_confirmation: bool
    input_safe: bool
    output_safe: bool
    approved: bool
    confirmation: dict[str, Any]
