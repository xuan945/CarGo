from pathlib import Path

import pytest
from langgraph.checkpoint.memory import InMemorySaver

from app.agents import CasualChatAgent, InventoryAgent, VehicleKnowledgeAgent
from app.database import Database
from app.graph import AgentGraph
from app.models import Principal


class FakeModels:
    configured = False


class FakeMemory:
    async def recall(self, *_):
        return []


class FakeMcp:
    async def read_resource(self, *_):
        return []

    async def call_tool(self, name, payload, *, human_approved):
        assert name == "contact_for_test_drive"
        assert payload["vehicle_id"] == 42
        assert human_approved is True
        return {"id": 88}


class UnusedRag:
    pass


@pytest.mark.asyncio
async def test_write_is_interrupted_until_human_confirmation(tmp_path: Path):
    database = Database(tmp_path / "agent.db")
    principal = Principal(
        user_id=8_000_000_000_000_000_001,
        username="buyer",
        actor_type="CUSTOMER",
    )
    session = database.create_session(principal.user_id)
    models = FakeModels()
    graph = AgentGraph(
        database,
        models,
        FakeMemory(),
        CasualChatAgent(models),
        VehicleKnowledgeAgent(models, UnusedRag()),
        InventoryAgent(models, FakeMcp()),
        InMemorySaver(),
    )

    interrupted = await graph.chat(
        principal,
        session.id,
        "预约新车 ID 42 试驾",
        recent_messages=[],
    )

    assert interrupted["requires_confirmation"] is True
    assert interrupted["__interrupt__"]
    confirmed = await graph.confirm(
        principal,
        session.id,
        {
            "approved": True,
            "contact_name": "张三",
            "mobile": "13800000000",
            "appointment_at": "2026-09-20T10:00:00+08:00",
        },
    )
    assert "线索编号为 88" in confirmed["answer"]
