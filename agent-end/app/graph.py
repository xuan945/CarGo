"""LangGraph orchestration for safety, routing, specialist agents and human approval."""

import json
import logging
import uuid
from typing import Any

from langgraph.graph import END, START, StateGraph
from langgraph.types import Command

from app.agents import CasualChatAgent, InventoryAgent, VehicleKnowledgeAgent
from app.database import Database
from app.memory import ConversationMemory
from app.models import AgentState, Principal
from app.providers import ModelProvider
from app.security import SafetyGuard

logger = logging.getLogger(__name__)


class AgentGraph:
    """Compile one readable graph and reuse it for every authenticated session."""

    def __init__(
        self,
        database: Database,
        models: ModelProvider,
        memory: ConversationMemory,
        casual: CasualChatAgent,
        knowledge: VehicleKnowledgeAgent,
        inventory: InventoryAgent,
        checkpointer: Any = None,
        langfuse_callback: Any = None,
    ):
        self.database = database
        self.models = models
        self.memory = memory
        self.casual = casual
        self.knowledge = knowledge
        self.inventory = inventory
        self.safety = SafetyGuard()
        self.langfuse_callback = langfuse_callback
        self.graph = self._build().compile(checkpointer=checkpointer)

    def _build(self) -> StateGraph:
        graph = StateGraph(AgentState)
        graph.add_node("input_safety", self._input_safety)
        graph.add_node("context_and_rewrite", self._context_and_rewrite)
        graph.add_node("semantic_router", self._semantic_router)
        graph.add_node("casual_react", self.casual.run)
        graph.add_node("knowledge_react", self.knowledge.run)
        graph.add_node("inventory_plan", self.inventory.plan)
        graph.add_node("confirmation_safety", self._output_safety)
        graph.add_node("human_approval", self.inventory.approval)
        graph.add_node("execute_write", self.inventory.execute)
        graph.add_node("output_safety", self._output_safety)

        graph.add_edge(START, "input_safety")
        graph.add_conditional_edges(
            "input_safety",
            lambda state: "context_and_rewrite" if state.get("input_safe") else "output_safety",
        )
        graph.add_edge("context_and_rewrite", "semantic_router")
        graph.add_conditional_edges(
            "semantic_router",
            lambda state: state["route"],
            {
                "casual": "casual_react",
                "vehicle_knowledge": "knowledge_react",
                "onsite_inventory": "inventory_plan",
            },
        )
        graph.add_edge("casual_react", "output_safety")
        graph.add_edge("knowledge_react", "output_safety")
        graph.add_conditional_edges(
            "inventory_plan",
            lambda state: "approval" if state.get("requires_confirmation") else "done",
            {"approval": "confirmation_safety", "done": "output_safety"},
        )
        graph.add_conditional_edges(
            "confirmation_safety",
            lambda state: "approval" if state.get("output_safe") else "blocked",
            {"approval": "human_approval", "blocked": END},
        )
        graph.add_edge("human_approval", "execute_write")
        graph.add_edge("execute_write", "output_safety")
        graph.add_edge("output_safety", END)
        return graph

    async def _input_safety(self, state: AgentState) -> dict[str, Any]:
        result = self.safety.check_input(state["user_input"])
        if not result.safe:
            return {
                "input_safe": False,
                "answer": f"抱歉，我不能处理这个请求：{result.reason}。",
                "route": "safety_rejected",
            }
        return {"input_safe": True}

    async def _context_and_rewrite(self, state: AgentState) -> dict[str, Any]:
        # This snapshot is captured before the current input is persisted, so it contains
        # exactly three prior rounds rather than the current half-round.
        recent = state["recent_messages"]
        try:
            memories = await self.memory.recall(state["user_id"], state["user_input"])
        except Exception as exc:  # noqa: BLE001 - vector memory is an optional dependency
            # The current question remains usable when optional long-term storage is unavailable.
            logger.warning("long-term memory recall unavailable: %s", exc)
            memories = []
        rewritten = state["user_input"]
        if self.models.configured and (recent or memories):
            context = {
                "recent": recent,
                "memories": [item.get("text", "") for item in memories],
            }
            try:
                response = await self.models.json_chat(
                    "将用户输入重写为独立、明确的检索问题。保留原意，不回答问题。"
                    '输出 JSON：{"query": "..."}。',
                    json.dumps(
                        {"context": context, "input": state["user_input"]}, ensure_ascii=False
                    ),
                )
                rewritten = str(response.get("query") or rewritten)
            except Exception as exc:  # noqa: BLE001 - rewrite must fail open to the original query
                logger.warning("query rewrite failed; using original input: %s", exc)
                rewritten = state["user_input"]
        return {
            "recent_messages": recent,
            "recalled_memories": memories,
            "rewritten_query": rewritten,
        }

    async def _semantic_router(self, state: AgentState) -> dict[str, Any]:
        query = state["rewritten_query"]
        onsite_keywords = ("在售", "库存", "现车", "二手车", "拍卖", "秒杀", "试驾", "到店", "预约")
        knowledge_keywords = (
            "油耗",
            "续航",
            "发动机",
            "电池",
            "配置",
            "保养",
            "故障",
            "对比",
            "参数",
            "车型",
            "汽车",
        )
        if any(keyword in query for keyword in onsite_keywords):
            return {"route": "onsite_inventory"}
        if any(keyword in query for keyword in knowledge_keywords):
            return {"route": "vehicle_knowledge"}
        if self.models.configured:
            try:
                result = await self.models.json_chat(
                    "将问题严格分类为 casual、vehicle_knowledge、onsite_inventory 之一。"
                    "汽车原理/参数是 vehicle_knowledge；本站实时在售/预约是 onsite_inventory；"
                    '其余是 casual。输出 JSON：{"route": "..."}。',
                    query,
                )
                route = result.get("route")
                if route in {"casual", "vehicle_knowledge", "onsite_inventory"}:
                    return {"route": route}
            except Exception as exc:  # noqa: BLE001 - deterministic routing is the safe fallback
                logger.warning("semantic model route failed; using deterministic route: %s", exc)
        return {"route": "casual"}

    async def _output_safety(self, state: AgentState) -> dict[str, Any]:
        result = self.safety.check_output(state.get("answer", ""))
        if result.safe:
            return {"output_safe": True}
        return {
            "output_safe": False,
            "answer": "回答触发了敏感信息保护，已停止输出。请换一种问法。",
            "sources": [],
        }

    def _config(self, principal: Principal, session_id: str, trace_id: str) -> dict[str, Any]:
        callbacks = [self.langfuse_callback] if self.langfuse_callback else []
        return {
            "configurable": {"thread_id": f"{principal.user_id}:{session_id}"},
            "callbacks": callbacks,
            "metadata": {
                "trace_id": trace_id,
                "langfuse_user_id": str(principal.user_id),
                "langfuse_session_id": session_id,
                "langfuse_tags": ["cargo", "customer-agent"],
            },
            "run_name": "cargo-customer-agent",
        }

    async def chat(
        self,
        principal: Principal,
        session_id: str,
        message: str,
        recent_messages: list[dict[str, str]],
    ) -> AgentState:
        trace_id = str(uuid.uuid4())
        initial: AgentState = {
            "user_id": principal.user_id,
            "username": principal.username,
            "session_id": session_id,
            "trace_id": trace_id,
            "user_input": message,
            "rewritten_query": message,
            "recent_messages": recent_messages,
            "recalled_memories": [],
            "route": "",
            "answer": "",
            "sources": [],
            "pending_action": None,
            "requires_confirmation": False,
            "approved": False,
            "confirmation": {},
        }
        return await self.graph.ainvoke(initial, self._config(principal, session_id, trace_id))

    async def confirm(
        self, principal: Principal, session_id: str, confirmation: dict[str, Any]
    ) -> AgentState:
        trace_id = str(uuid.uuid4())
        return await self.graph.ainvoke(
            Command(resume=confirmation), self._config(principal, session_id, trace_id)
        )


def create_langfuse_callback(settings: Any) -> Any:
    """Return a LangGraph callback only when complete credentials are configured."""
    if not (
        settings.langfuse_public_key and settings.langfuse_secret_key and settings.langfuse_base_url
    ):
        return None
    try:
        from langfuse import Langfuse
        from langfuse.langchain import CallbackHandler

        Langfuse(
            public_key=settings.langfuse_public_key,
            secret_key=settings.langfuse_secret_key,
            base_url=settings.langfuse_base_url,
        )
        return CallbackHandler()
    except Exception as exc:  # noqa: BLE001 - observability cannot prevent service startup
        logger.warning("Langfuse callback disabled: %s", exc)
        return None
