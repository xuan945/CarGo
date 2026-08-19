from __future__ import annotations

from typing import Any

import httpx

from app.config import Settings
from app.models import PolicyBehavior, Principal


class PermissionToolClient:
    """通过受信内调接口读取、模拟、执行、验证和回滚 Java 权限策略。"""

    def __init__(self, settings: Settings):
        self.settings = settings
        self.client = httpx.AsyncClient(
            base_url=settings.permission_base_url,
            timeout=httpx.Timeout(20),
            headers={"X-Internal-Token": settings.permission_internal_token},
        )

    async def close(self) -> None:
        await self.client.aclose()

    async def authorize(self, principal: Principal, action: str) -> dict[str, Any]:
        resource = action.split(":", 1)[0]
        response = await self.client.post(
            "/internal/authorization/check",
            json={
                "userId": principal.user_id,
                "tenantId": principal.tenant_id,
                "action": action,
                "resourceType": resource,
                "resourceOrganizationId": None,
            },
        )
        response.raise_for_status()
        return response.json()

    async def snapshot(self, principal: Principal) -> dict[str, Any]:
        response = await self.client.get(
            "/internal/agent/policy-snapshot",
            params={"tenantId": principal.tenant_id},
        )
        response.raise_for_status()
        return response.json()

    async def simulate(
        self,
        principal: Principal,
        behaviors: list[PolicyBehavior],
    ) -> dict[str, Any]:
        response = await self.client.post(
            "/internal/agent/policy-simulations",
            json={
                "tenantId": principal.tenant_id,
                "actorUserId": principal.user_id,
                "behaviors": [item.model_dump(mode="json") for item in behaviors],
            },
        )
        response.raise_for_status()
        return response.json()

    async def apply(
        self,
        principal: Principal,
        run_id: str,
        behaviors: list[PolicyBehavior],
    ) -> dict[str, Any]:
        response = await self.client.post(
            "/internal/agent/policy-executions",
            json={
                "tenantId": principal.tenant_id,
                "actorUserId": principal.user_id,
                "runId": run_id,
                "behaviors": [item.model_dump(mode="json") for item in behaviors],
            },
        )
        response.raise_for_status()
        return response.json()

    async def verify(
        self,
        principal: Principal,
        checks: list[dict[str, Any]],
    ) -> dict[str, Any]:
        response = await self.client.post(
            "/internal/agent/policy-verifications",
            json={"tenantId": principal.tenant_id, "checks": checks},
        )
        response.raise_for_status()
        return response.json()

    async def rollback(self, principal: Principal, run_id: str) -> dict[str, Any]:
        response = await self.client.post(
            "/internal/agent/policy-rollbacks",
            json={
                "tenantId": principal.tenant_id,
                "actorUserId": principal.user_id,
                "runId": run_id,
            },
        )
        response.raise_for_status()
        return response.json()


class AgentAuthorization:
    """管理后台 Agent 使用与配置权限边界。"""

    def __init__(self, client: PermissionToolClient):
        self.client = client

    async def require_use(self, principal: Principal) -> None:
        await self._require(principal, "ai_agent:use")

    async def require_admin(self, principal: Principal) -> None:
        await self._require(principal, "ai_agent:admin")

    async def require_execute(self, principal: Principal) -> None:
        await self._require(principal, "ai_agent:execute")

    async def _require(self, principal: Principal, action: str) -> None:
        decision = await self.client.authorize(principal, action)
        if not bool(decision.get("allowed")):
            raise PermissionError(f"没有 {action} 权限")
