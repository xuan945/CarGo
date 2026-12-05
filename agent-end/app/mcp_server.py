"""Self-developed MCP surface for CarGo inventory resources and confirmed lead tools."""

import json
from datetime import datetime

from mcp.server.fastmcp import FastMCP

from app.config import get_settings
from app.java_client import JavaBusinessClient
from app.mcp_gateway import CargoMcpGateway

mcp = FastMCP("cargo-business")
gateway = CargoMcpGateway(JavaBusinessClient(get_settings()))


@mcp.resource("cargo://inventory/{inventory_type}")
async def inventory_resource(inventory_type: str) -> str:
    """Read new cars, used cars, auctions or flash sales without side effects."""
    rows = await gateway.read_resource(f"cargo://inventory/{inventory_type}")
    return json.dumps(rows, ensure_ascii=False)


@mcp.tool()
async def contact_for_test_drive(
    vehicle_id: int,
    vehicle_type: str,
    contact_name: str,
    mobile: str,
    appointment_at: str,
    confirmed: bool,
) -> str:
    """Create a test-drive lead after the host application has obtained user confirmation."""
    datetime.fromisoformat(appointment_at)
    result = await gateway.call_tool(
        "contact_for_test_drive",
        {
            "vehicle_id": vehicle_id,
            "vehicle_type": vehicle_type,
            "contact_name": contact_name,
            "mobile": mobile,
            "appointment_at": appointment_at,
        },
        human_approved=confirmed,
    )
    return json.dumps(result, ensure_ascii=False)


@mcp.tool()
async def contact_for_store_visit(
    vehicle_id: int,
    vehicle_type: str,
    contact_name: str,
    mobile: str,
    confirmed: bool,
) -> str:
    """Create a store-contact lead after the host application has obtained user confirmation."""
    result = await gateway.call_tool(
        "contact_for_store_visit",
        {
            "vehicle_id": vehicle_id,
            "vehicle_type": vehicle_type,
            "contact_name": contact_name,
            "mobile": mobile,
        },
        human_approved=confirmed,
    )
    return json.dumps(result, ensure_ascii=False)


if __name__ == "__main__":
    mcp.run()
