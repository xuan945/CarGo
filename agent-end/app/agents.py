"""Agent implementations for casual chat, vehicle knowledge and onsite inventory."""

import json
import re
from typing import Any, ClassVar

from langgraph.types import interrupt

from app.mcp_gateway import CargoMcpGateway
from app.models import AgentState
from app.providers import ModelProvider
from app.rag import RagService

SYSTEM_CONTEXT = """你是 CarGo 汽车助手。回答必须简洁、诚实，不虚构价格、库存或政策。
最近三轮原文与长期记忆只用于理解指代，不得把记忆中的旧事实当成实时库存。
不要展示内部思维链；只给结论、必要依据和下一步。"""


def format_context(state: AgentState) -> str:
    recent = "\n".join(
        f"{item['role']}: {item['content']}" for item in state.get("recent_messages", [])
    )
    memories = "\n".join(item.get("text", "") for item in state.get("recalled_memories", []))
    return f"最近对话：\n{recent or '无'}\n\n相关长期记忆：\n{memories or '无'}"


class CasualChatAgent:
    """Tool-free ReAct-style agent: reason about the request, then answer directly."""

    def __init__(self, models: ModelProvider):
        self.models = models

    async def run(self, state: AgentState) -> dict[str, Any]:
        if not self.models.configured:
            return {"answer": "AI 模型尚未配置，请联系管理员设置 DASHSCOPE_API_KEY。"}
        answer = await self.models.chat(
            [
                {
                    "role": "system",
                    "content": SYSTEM_CONTEXT
                    + "\n你是无工具普通聊天 ReAct agent。先在内部判断意图和约束，再直接作答。",
                },
                {"role": "system", "content": format_context(state)},
                {"role": "user", "content": state["rewritten_query"]},
            ]
        )
        return {"answer": answer, "sources": []}


class VehicleKnowledgeAgent:
    """ReAct agent using hybrid RAG and an explicitly feature-gated web fallback."""

    def __init__(self, models: ModelProvider, rag: RagService):
        self.models = models
        self.rag = rag

    async def run(self, state: AgentState) -> dict[str, Any]:
        if not self.models.configured:
            return {"answer": "汽车知识模型尚未配置，暂时无法检索。", "sources": []}
        query = state["rewritten_query"]
        # ReAct action: retrieve. The observation is then grounded into the final answer.
        sources = await self.rag.retrieve(query)
        if not sources:
            web_status = (
                "联网检索未配置"
                if self.rag.settings.cargo_web_search_enabled
                else "联网检索当前已关闭"
            )
            return {
                "answer": f"本地知识库没有找到足够可靠的资料，{web_status}。建议补充车型、年款或具体问题。",
                "sources": [],
            }
        observations = "\n\n".join(
            f"资料 {index + 1}（{item.get('filename') or item.get('title', '来源')}）：\n"
            f"{item.get('parent_text') or item.get('content') or item.get('text', '')}"
            for index, item in enumerate(sources)
        )
        answer = await self.models.chat(
            [
                {
                    "role": "system",
                    "content": SYSTEM_CONTEXT
                    + "\n你是汽车知识 ReAct agent。仅依据检索 observation 回答，并说明不确定性。",
                },
                {"role": "system", "content": format_context(state)},
                {"role": "system", "content": observations},
                {"role": "user", "content": query},
            ]
        )
        public_sources = [
            {
                "title": item.get("filename") or item.get("title", "汽车资料"),
                "url": item.get("url", ""),
                "type": item.get("source_type", "knowledge_base"),
            }
            for item in sources
        ]
        return {"answer": answer, "sources": public_sources}


class InventoryAgent:
    """Plan-and-execute agent over read-only resources and confirmed write tools."""

    TYPE_KEYWORDS: ClassVar[dict[str, tuple[str, ...]]] = {
        "flash_sale": ("秒杀", "限时"),
        "auction": ("拍卖", "竞拍"),
        "preowned": ("二手", "中古"),
        "new": ("新车", "在售", "现车", "库存"),
    }
    WRITE_KEYWORDS = ("试驾", "到店", "联系", "预约")

    def __init__(self, models: ModelProvider, mcp: CargoMcpGateway):
        self.models = models
        self.mcp = mcp

    def create_plan(self, query: str) -> dict[str, Any]:
        inventory_type = next(
            (
                name
                for name, keywords in self.TYPE_KEYWORDS.items()
                if any(keyword in query for keyword in keywords)
            ),
            "new",
        )
        write_requested = any(keyword in query for keyword in self.WRITE_KEYWORDS)
        vehicle_match = re.search(r"(?:车辆|车型|车源|ID|id)[：:#\s]*(\d+)", query)
        if vehicle_match is None:
            vehicle_match = re.search(r"\b(\d{1,12})\b", query)
        return {
            "goal": query,
            "inventory_type": inventory_type,
            "steps": [
                {"action": "read_resource", "resource": f"cargo://inventory/{inventory_type}"},
                *(
                    [{"action": "request_confirmation"}, {"action": "call_mcp_tool"}]
                    if write_requested
                    else []
                ),
            ],
            "write_requested": write_requested,
            "vehicle_id": int(vehicle_match.group(1)) if vehicle_match else None,
            "lead_type": "TEST_DRIVE" if "试驾" in query else "INQUIRY",
        }

    async def plan(self, state: AgentState) -> dict[str, Any]:
        plan = self.create_plan(state["rewritten_query"])
        resource_uri = f"cargo://inventory/{plan['inventory_type']}"
        rows = await self.mcp.read_resource(resource_uri, state["rewritten_query"])
        if not plan["write_requested"]:
            answer = await self._summarize(state, rows, plan["inventory_type"])
            return {"answer": answer, "sources": self._sources(rows, plan["inventory_type"])}
        if not plan["vehicle_id"]:
            return {
                "answer": "可以帮你联系试驾或到店。请先告诉我具体车辆 ID，再提供联系人、手机号"
                + ("和期望试驾时间。" if plan["lead_type"] == "TEST_DRIVE" else "。"),
                "sources": self._sources(rows, plan["inventory_type"]),
            }
        pending = {
            "action": "create_lead",
            "vehicle_id": plan["vehicle_id"],
            "vehicle_type": "PRE_OWNED"
            if plan["inventory_type"] in {"preowned", "auction"}
            else "NEW",
            "lead_type": plan["lead_type"],
            "contact_name": "",
            "mobile": "",
            "appointment_at": None,
        }
        return {
            "pending_action": pending,
            "requires_confirmation": True,
            "answer": self._confirmation_text(pending),
            "sources": self._sources(rows, plan["inventory_type"]),
        }

    async def approval(self, state: AgentState) -> dict[str, Any]:
        confirmation = interrupt(
            {
                "kind": "human_confirmation",
                "message": state["answer"],
                "action": state["pending_action"],
            }
        )
        return {
            "approved": bool(confirmation.get("approved")),
            "confirmation": confirmation,
            "requires_confirmation": False,
        }

    async def execute(self, state: AgentState) -> dict[str, Any]:
        if not state.get("approved"):
            return {"answer": "已取消，本次没有提交任何预约或联系方式。", "pending_action": None}
        action = {**state["pending_action"], **state.get("confirmation", {})}
        required = ["contact_name", "mobile"]
        if action["lead_type"] == "TEST_DRIVE":
            required.append("appointment_at")
        if any(not action.get(field) for field in required):
            return {
                "answer": "还缺少必要联系信息，请重新发起预约并填写联系人、手机号"
                + ("和试驾时间。" if action["lead_type"] == "TEST_DRIVE" else "。"),
                "pending_action": None,
            }
        tool_name = (
            "contact_for_test_drive"
            if action["lead_type"] == "TEST_DRIVE"
            else "contact_for_store_visit"
        )
        result = await self.mcp.call_tool(
            tool_name,
            {
                "vehicle_id": action["vehicle_id"],
                "vehicle_type": action["vehicle_type"],
                "contact_name": action["contact_name"],
                "mobile": action["mobile"],
                "appointment_at": action.get("appointment_at"),
            },
            human_approved=state.get("approved", False),
        )
        lead_id = result.get("id") or result.get("leadId")
        return {
            "answer": f"已提交，线索编号为 {lead_id}。门店工作人员会按你确认的信息联系。",
            "pending_action": None,
        }

    async def _summarize(
        self, state: AgentState, rows: list[dict[str, Any]], inventory_type: str
    ) -> str:
        if not rows:
            return "当前没有查询到符合条件的本站在售资源。"
        if not self.models.configured:
            return f"共查询到 {len(rows)} 条本站在售资源，请在列表页查看详情。"
        return await self.models.chat(
            [
                {
                    "role": "system",
                    "content": SYSTEM_CONTEXT
                    + "\n你是本站在售咨询执行器，只能依据 Java resource 返回的 JSON 总结，最多推荐 5 项。",
                },
                {"role": "system", "content": format_context(state)},
                {"role": "system", "content": json.dumps(rows[:20], ensure_ascii=False)},
                {"role": "user", "content": state["rewritten_query"]},
            ]
        )

    @staticmethod
    def _sources(rows: list[dict[str, Any]], inventory_type: str) -> list[dict[str, Any]]:
        return [
            {
                "title": str(
                    row.get("name")
                    or row.get("title")
                    or row.get("model")
                    or f"资源 {row.get('id', '')}"
                ),
                "type": inventory_type,
                "id": row.get("id") or row.get("vehicleId") or row.get("campaignId"),
            }
            for row in rows[:10]
        ]

    @staticmethod
    def _confirmation_text(action: dict[str, Any]) -> str:
        operation = "预约试驾" if action["lead_type"] == "TEST_DRIVE" else "联系到店"
        return (
            f"准备为车辆 {action['vehicle_id']} 提交“{operation}”。"
            "请填写联系人和手机号"
            + ("、期望试驾时间" if action["lead_type"] == "TEST_DRIVE" else "")
            + "，确认后才会提交给门店。"
        )
