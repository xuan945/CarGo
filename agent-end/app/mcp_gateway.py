"""In-process MCP capability gateway shared by LangGraph and the MCP transport."""

from typing import Any

from app.java_client import JavaBusinessClient


class CargoMcpGateway:
    """Enforce the resource/tool split even when the graph runs in the same process."""

    def __init__(self, java: JavaBusinessClient):
        self.java = java

    async def read_resource(self, uri: str, query: str = "") -> list[dict[str, Any]]:
        prefix = "cargo://inventory/"
        if not uri.startswith(prefix):
            raise ValueError("不支持的 MCP resource URI")
        inventory_type = uri.removeprefix(prefix)
        return await self.java.list_inventory(inventory_type, query)

    async def call_tool(
        self,
        name: str,
        arguments: dict[str, Any],
        *,
        human_approved: bool,
    ) -> dict[str, Any]:
        """Reject every write unless the LangGraph interrupt resumed with approval."""
        if not human_approved:
            raise PermissionError("MCP 写工具必须先获得用户确认")
        if name not in {"contact_for_test_drive", "contact_for_store_visit"}:
            raise ValueError("不支持的 MCP tool")
        lead_type = "TEST_DRIVE" if name == "contact_for_test_drive" else "INQUIRY"
        return await self.java.create_lead(
            {
                "vehicleId": arguments["vehicle_id"],
                "vehicleType": arguments["vehicle_type"],
                "leadType": lead_type,
                "contactName": arguments["contact_name"],
                "mobile": arguments["mobile"],
                "appointmentAt": arguments.get("appointment_at"),
            }
        )
