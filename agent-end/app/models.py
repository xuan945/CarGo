from __future__ import annotations

from enum import StrEnum
from typing import Any, Literal

from pydantic import BaseModel, Field


class AgentCode(StrEnum):
    GLOBAL = "GLOBAL"
    POLICY_TRANSLATOR = "POLICY_TRANSLATOR"
    CONFLICT_RISK = "CONFLICT_RISK"
    IMPACT_ANALYZER = "IMPACT_ANALYZER"
    PERMISSION_EXECUTOR = "PERMISSION_EXECUTOR"
    TEST_ROLLBACK = "TEST_ROLLBACK"
    CHAT = "CHAT"
    VEHICLE_RAG = "VEHICLE_RAG"


PRESET_AGENT_CODES = frozenset(item.value for item in AgentCode)


class Principal(BaseModel):
    user_id: int
    tenant_id: int
    username: str
    token: str = Field(exclude=True)


class LlmBinding(BaseModel):
    code: str
    model: str
    api_base: str | None = None
    api_key_env: str | None = None
    temperature: float | None = Field(default=None, ge=0, le=2)
    max_tokens: int | None = Field(default=None, ge=64, le=32768)
    timeout_seconds: int | None = Field(default=None, ge=1, le=600)
    enabled: bool = True


class RuntimeConfig(BaseModel):
    timeout_seconds: int = Field(default=120, ge=1, le=3600)
    retries: int = Field(default=1, ge=0, le=10)
    max_concurrency: int = Field(default=4, ge=1, le=32)
    fallback_reply: str = "Agent 暂时无法完成该请求，请稍后重试。"


class LlmOptions(BaseModel):
    temperature: float | None = Field(default=None, ge=0, le=2)
    max_tokens: int | None = Field(default=None, ge=64, le=32768)
    timeout_seconds: int | None = Field(default=None, ge=1, le=600)


class AgentDefinition(BaseModel):
    agent_code: AgentCode
    name: str
    description: str
    agent_type: Literal["REACT", "PLAN_AND_EXECUTE", "REFLECTION"]
    prompt_template: str
    output_schema: dict[str, Any]
    runtime: RuntimeConfig = Field(default_factory=RuntimeConfig)
    llm_options: LlmOptions = Field(default_factory=LlmOptions)
    llm_codes: list[str] = Field(default_factory=list)
    skill_codes: list[str] = Field(default_factory=list)
    enabled: bool = True


class SkillDefinition(BaseModel):
    skill_code: str
    name: str
    description: str
    instruction_text: str
    tool_names: list[str] = Field(default_factory=list)
    enabled: bool = True


class SafetyRule(BaseModel):
    id: int | None = None
    rule_code: str
    rule_type: Literal["KEYWORD", "COMBO", "REGEX"]
    direction: Literal["INPUT", "OUTPUT", "BOTH"] = "BOTH"
    action: Literal["BLOCK", "WARN"] = "BLOCK"
    pattern: str | None = None
    keywords: list[str] = Field(default_factory=list)
    combo_a: list[str] = Field(default_factory=list)
    combo_b: list[str] = Field(default_factory=list)
    enabled: bool = True


class ChatRequest(BaseModel):
    session_id: str | None = None
    message: str = Field(min_length=1, max_length=20000)
    page_context: dict[str, Any] | None = None


class ResumeRequest(BaseModel):
    approved: bool | None = None
    edited_behavior_list: list[dict[str, Any]] | None = None


class ChatResponse(BaseModel):
    session_id: str
    run_id: str
    status: Literal["RUNNING", "INTERRUPTED", "PAUSED", "COMPLETED", "FAILED", "CANCELLED"]
    route: str | None = None
    reply: str | None = None
    interrupt: dict[str, Any] | None = None
    artifacts: dict[str, Any] = Field(default_factory=dict)


class KnowledgeIngestResponse(BaseModel):
    document_id: int
    filename: str
    chunk_count: int
    status: str


class PolicyBehavior(BaseModel):
    behavior_id: str
    operation: Literal[
        "REPLACE_ROLE_PERMISSIONS",
        "SAVE_ABAC_PACKAGE",
        "DELETE_ABAC_PACKAGE",
    ]
    target: dict[str, Any]
    before: dict[str, Any] | list[Any] | None = None
    after: dict[str, Any] | list[Any] | None = None
    reason: str
