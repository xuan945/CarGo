"""Private-network client for Java-owned inventory resources and lead writes."""

import uuid
from typing import Any

import httpx

from app.config import Settings


class JavaBusinessClient:
    """Keep business truth and mutations in Java; Python only orchestrates calls."""

    def __init__(self, settings: Settings):
        self.urls = {
            "new": settings.cargo_vehicle_service_url.rstrip("/"),
            "preowned": settings.cargo_vehicle_service_url.rstrip("/"),
            "auction": settings.cargo_auction_service_url.rstrip("/"),
            "flash_sale": settings.cargo_flash_sale_service_url.rstrip("/"),
            "lead": settings.cargo_lead_service_url.rstrip("/"),
        }
        self.internal_token = settings.cargo_internal_token

    @staticmethod
    def _unwrap(payload: dict[str, Any]) -> Any:
        if payload.get("code") not in {None, "SUCCESS", 0}:
            raise RuntimeError(payload.get("message") or "Java 服务返回业务错误")
        return payload.get("data", payload)

    async def list_inventory(self, inventory_type: str, query: str = "") -> list[dict[str, Any]]:
        path_by_type = {
            "new": "/api/v1/vehicles",
            "preowned": "/api/v1/pre-owned-vehicles",
            "auction": "/api/v1/auctions",
            "flash_sale": "/api/v1/flash-sales",
        }
        if inventory_type not in path_by_type:
            raise ValueError("不支持的在售资源类型")
        params = {"page": 1, "pageSize": 20}
        if query and inventory_type in {"new", "preowned"}:
            params["brand"] = query
        async with httpx.AsyncClient(timeout=15) as client:
            response = await client.get(
                self.urls[inventory_type] + path_by_type[inventory_type], params=params
            )
            response.raise_for_status()
        data = self._unwrap(response.json())
        if isinstance(data, list):
            return data
        for key in ("items", "records", "content", "list"):
            if isinstance(data, dict) and isinstance(data.get(key), list):
                return data[key]
        return []

    async def create_lead(self, payload: dict[str, Any]) -> dict[str, Any]:
        """Execute the confirmed write through cargo-lead-service."""
        headers = {"X-Request-Id": str(uuid.uuid4())}
        if self.internal_token:
            headers["X-Internal-Token"] = self.internal_token
        async with httpx.AsyncClient(timeout=15) as client:
            response = await client.post(
                self.urls["lead"] + "/api/v1/leads", json=payload, headers=headers
            )
            response.raise_for_status()
        return self._unwrap(response.json())
