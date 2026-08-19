from __future__ import annotations

from typing import Any

from mcp.server.fastmcp import FastMCP

from app.java_client import PermissionToolClient
from app.models import PolicyBehavior, Principal
from app.rag import RagService

mcp = FastMCP(
    "CarGo Management Tools",
    instructions="CarGo 管理后台 Agent 的受信只读、沙箱、执行与汽车知识工具",
    stateless_http=True,
    json_response=True,
    streamable_http_path="/",
)

_permission_tools: PermissionToolClient | None = None
_rag: RagService | None = None


def configure_mcp(permission_tools: PermissionToolClient, rag: RagService) -> None:
    global _permission_tools, _rag
    _permission_tools = permission_tools
    _rag = rag


def _tools() -> PermissionToolClient:
    if _permission_tools is None:
        raise RuntimeError("MCP 权限工具尚未初始化")
    return _permission_tools


def _rag_service() -> RagService:
    if _rag is None:
        raise RuntimeError("MCP RAG 工具尚未初始化")
    return _rag


def _principal(tenant_id: int, user_id: int) -> Principal:
    return Principal(
        user_id=user_id, tenant_id=tenant_id, username="mcp-internal", token="internal"
    )


@mcp.tool()
async def permission_snapshot(tenant_id: int, user_id: int) -> dict[str, Any]:
    """读取当前租户权限模型、角色授权和 ABAC 权限包快照。"""
    return await _tools().snapshot(_principal(tenant_id, user_id))


@mcp.tool()
async def simulate_policy(
    tenant_id: int,
    user_id: int,
    behaviors: list[dict[str, Any]],
) -> dict[str, Any]:
    """在 Java 权限沙箱中验证行为列表，不修改权限数据。"""
    validated = [PolicyBehavior.model_validate(item) for item in behaviors]
    return await _tools().simulate(_principal(tenant_id, user_id), validated)


@mcp.tool()
async def apply_behaviors(
    tenant_id: int,
    user_id: int,
    run_id: str,
    confirmed: bool,
    behaviors: list[dict[str, Any]],
) -> dict[str, Any]:
    """执行已经人工确认的白名单权限行为列表。"""
    if not confirmed:
        raise ValueError("权限行为未获人工确认")
    validated = [PolicyBehavior.model_validate(item) for item in behaviors]
    return await _tools().apply(_principal(tenant_id, user_id), run_id, validated)


@mcp.tool()
async def rollback_behaviors(tenant_id: int, user_id: int, run_id: str) -> dict[str, Any]:
    """按照执行日志中的逆操作倒序回滚一次权限变更。"""
    return await _tools().rollback(_principal(tenant_id, user_id), run_id)


@mcp.tool()
async def verify_permissions(
    tenant_id: int,
    user_id: int,
    checks: list[dict[str, Any]],
) -> dict[str, Any]:
    """调用 Java 权限判断接口运行一组预期允许或拒绝的测试。"""
    return await _tools().verify(_principal(tenant_id, user_id), checks)


@mcp.tool()
async def rag_search(tenant_id: int, query: str, limit: int = 6) -> list[dict[str, Any]]:
    """执行汽车资料 query rewrite、混合召回和 rerank。"""
    items = await _rag_service().search(query, tenant_id, min(max(limit, 1), 20))
    return [
        {
            "documentId": item.document_id,
            "chunkId": item.chunk_id,
            "filename": item.filename,
            "content": item.content,
            "score": item.score,
        }
        for item in items
    ]
