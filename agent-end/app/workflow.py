from __future__ import annotations

import asyncio
import json
from typing import Any, TypedDict
from uuid import uuid4

from langgraph.graph import END, START, StateGraph
from langgraph.types import Command, interrupt

from app.agent_runtime import AgentRuntime
from app.db import Database
from app.java_client import PermissionToolClient
from app.memory import MemoryService
from app.models import AgentCode, ChatRequest, ChatResponse, PolicyBehavior, Principal
from app.security import SafetyService


class WorkflowState(TypedDict, total=False):
    run_id: str
    session_id: str
    principal: dict[str, Any]
    message: str
    page_context: dict[str, Any]
    route: str
    memory_context: str
    permission_snapshot: dict[str, Any]
    translation: dict[str, Any]
    risk: dict[str, Any]
    impact: dict[str, Any]
    behaviors: list[dict[str, Any]]
    simulation: dict[str, Any]
    execution: dict[str, Any]
    test_plan: dict[str, Any]
    verification: dict[str, Any]
    rollback: dict[str, Any]
    reply: str
    artifacts: dict[str, Any]
    blocked_reason: str


class WorkflowService:
    """中心化 LangGraph 多 Agent 工作流与可中断运行管理。"""

    def __init__(
        self,
        database: Database,
        safety: SafetyService,
        runtime: AgentRuntime,
        memory: MemoryService,
        permission_tools: PermissionToolClient,
        checkpointer,
    ):
        self.database = database
        self.safety = safety
        self.runtime = runtime
        self.memory = memory
        self.permission_tools = permission_tools
        self.tasks: dict[str, asyncio.Task] = {}
        self.graph = self._build().compile(checkpointer=checkpointer)

    async def start(self, principal: Principal, request: ChatRequest) -> ChatResponse:
        session_id = await self.memory.ensure_session(
            principal,
            request.session_id,
            request.message,
        )
        await self.memory.append(principal, session_id, "USER", request.message)
        run_id = uuid4().hex
        await self.database.execute(
            """
            INSERT INTO agent_run(
              id,session_id,tenant_id,user_id,status,artifacts_json
            ) VALUES(%s,%s,%s,%s,'RUNNING',JSON_OBJECT())
            """,
            (run_id, session_id, principal.tenant_id, principal.user_id),
        )
        state: WorkflowState = {
            "run_id": run_id,
            "session_id": session_id,
            "principal": principal.model_dump(exclude={"token"}),
            "message": request.message,
            "page_context": request.page_context or {},
            "artifacts": {},
        }
        task = asyncio.create_task(self._run(state, principal, None))
        self.tasks[run_id] = task
        task.add_done_callback(lambda _: self.tasks.pop(run_id, None))
        return ChatResponse(session_id=session_id, run_id=run_id, status="RUNNING")

    async def resume(
        self,
        principal: Principal,
        run_id: str,
        approved: bool | None,
        edited_behaviors: list[dict[str, Any]] | None,
    ) -> ChatResponse:
        run = await self._owned_run(principal, run_id)
        if run["status"] not in {"INTERRUPTED", "PAUSED"}:
            raise ValueError("只有等待确认或已暂停的运行可以继续")
        if run["status"] == "INTERRUPTED" and approved is None:
            raise ValueError("权限执行确认必须明确同意或拒绝")
        payload = {"approved": approved, "editedBehaviors": edited_behaviors}
        await self.database.execute(
            "UPDATE agent_run SET status='RUNNING',cancel_requested=0,interrupt_json=NULL WHERE id=%s",
            (run_id,),
        )
        command = Command(resume=payload) if run["status"] == "INTERRUPTED" else None
        task = asyncio.create_task(
            self._run(None, principal, command, run_id, continue_from_checkpoint=True)
        )
        self.tasks[run_id] = task
        task.add_done_callback(lambda _: self.tasks.pop(run_id, None))
        return ChatResponse(session_id=run["session_id"], run_id=run_id, status="RUNNING")

    async def cancel(self, principal: Principal, run_id: str) -> None:
        await self._owned_run(principal, run_id)
        await self.database.execute(
            "UPDATE agent_run SET cancel_requested=1,status='PAUSED' WHERE id=%s",
            (run_id,),
        )
        task = self.tasks.get(run_id)
        if task and not task.done():
            task.cancel()

    async def get_run(self, principal: Principal, run_id: str) -> ChatResponse:
        row = await self._owned_run(principal, run_id)
        return ChatResponse(
            session_id=row["session_id"],
            run_id=run_id,
            status=row["status"],
            route=row["route_code"],
            reply=self._json(row.get("artifacts_json"), {}).get("reply"),
            interrupt=self._json(row.get("interrupt_json"), None),
            artifacts=self._json(row.get("artifacts_json"), {}),
        )

    async def _run(
        self,
        state: WorkflowState | None,
        principal: Principal,
        command: Command | None,
        run_id: str | None = None,
        continue_from_checkpoint: bool = False,
    ) -> None:
        active_run_id = run_id or state["run_id"]
        config = {"configurable": {"thread_id": active_run_id}}
        try:
            graph_input = (
                None if continue_from_checkpoint and command is None else (command or state)
            )
            result = await self.graph.ainvoke(graph_input, config=config)
            interrupts = result.get("__interrupt__", []) if isinstance(result, dict) else []
            if interrupts:
                payload = interrupts[0].value
                await self.database.execute(
                    "UPDATE agent_run SET status='INTERRUPTED',interrupt_json=%s WHERE id=%s",
                    (json.dumps(payload, ensure_ascii=False), active_run_id),
                )
                return
            reply = result.get("reply", "")
            artifacts = result.get("artifacts", {})
            artifacts["reply"] = reply
            await self.memory.append(principal, result["session_id"], "ASSISTANT", reply, artifacts)
            await self.database.execute(
                "UPDATE agent_run SET status='COMPLETED',route_code=%s,artifacts_json=%s WHERE id=%s",
                (result.get("route"), json.dumps(artifacts, ensure_ascii=False), active_run_id),
            )
        except asyncio.CancelledError:
            await self.database.execute(
                "UPDATE agent_run SET status='PAUSED' WHERE id=%s",
                (active_run_id,),
            )
            raise
        except Exception as exception:
            await self.database.execute(
                "UPDATE agent_run SET status='FAILED',error_message=%s WHERE id=%s",
                (str(exception)[:1000], active_run_id),
            )

    def _build(self) -> StateGraph:
        graph = StateGraph(WorkflowState)
        graph.add_node("input_guard", self._input_guard)
        graph.add_node("blocked", self._blocked)
        graph.add_node("route", self._route)
        graph.add_node("chat", self._chat)
        graph.add_node("rag", self._rag)
        graph.add_node("translate", self._translate)
        graph.add_node("risk", self._risk)
        graph.add_node("impact", self._impact)
        graph.add_node("behavior", self._behavior)
        graph.add_node("simulate", self._simulate)
        graph.add_node("approval", self._approval)
        graph.add_node("execute", self._execute)
        graph.add_node("test_plan", self._test_plan)
        graph.add_node("verify", self._verify)
        graph.add_node("rollback", self._rollback)
        graph.add_node("policy_reply", self._policy_reply)
        graph.add_node("output_guard", self._output_guard)
        graph.add_edge(START, "input_guard")
        graph.add_conditional_edges(
            "input_guard",
            lambda state: "blocked" if state.get("blocked_reason") else "route",
            {"blocked": "blocked", "route": "route"},
        )
        graph.add_conditional_edges(
            "route",
            lambda state: state["route"],
            {"CHAT": "chat", "POLICY_WORKFLOW": "translate", "VEHICLE_RAG": "rag"},
        )
        graph.add_edge("translate", "risk")
        graph.add_edge("translate", "impact")
        graph.add_edge(["risk", "impact"], "behavior")
        graph.add_edge("behavior", "simulate")
        graph.add_edge("simulate", "approval")
        graph.add_conditional_edges(
            "approval",
            lambda state: "execute" if state.get("behaviors") else "policy_reply",
            {"execute": "execute", "policy_reply": "policy_reply"},
        )
        graph.add_edge("execute", "test_plan")
        graph.add_edge("test_plan", "verify")
        graph.add_conditional_edges(
            "verify",
            lambda state: (
                "rollback" if not state.get("verification", {}).get("passed") else "policy_reply"
            ),
            {"rollback": "rollback", "policy_reply": "policy_reply"},
        )
        graph.add_edge("rollback", "policy_reply")
        for node in ("blocked", "chat", "rag", "policy_reply"):
            graph.add_edge(node, "output_guard")
        graph.add_edge("output_guard", END)
        return graph

    async def _input_guard(self, state: WorkflowState) -> dict:
        allowed, reason = await self.safety.check_input(state["message"])
        return {"blocked_reason": "" if allowed else reason}

    async def _blocked(self, state: WorkflowState) -> dict:
        return {"reply": state.get("blocked_reason") or "请求被安全规则阻断。", "route": "BLOCKED"}

    async def _route(self, state: WorkflowState) -> dict:
        message = state["message"]
        try:
            result = await self.runtime.dispatch(
                self._principal(state),
                state["session_id"],
                AgentCode.GLOBAL,
                message,
                {"allowedRoutes": ["CHAT", "POLICY_WORKFLOW", "VEHICLE_RAG"]},
            )
            route = result.get("result", {}).get("route", "CHAT")
        except Exception:
            # 模型不可用时只做保守路由，不让降级逻辑产生任何权限写入
            route = self._fallback_route(message)
        if route not in {"CHAT", "POLICY_WORKFLOW", "VEHICLE_RAG"}:
            route = "CHAT"
        return {"route": route}

    @staticmethod
    def _fallback_route(message: str) -> str:
        lowered = message.casefold()
        policy_terms = ("权限", "rbac", "abac", "角色", "策略", "授权", "资源动作")
        vehicle_terms = ("车型", "汽车资料", "发动机", "续航", "车辆知识")
        if any(term in lowered for term in policy_terms):
            return "POLICY_WORKFLOW"
        if any(term in lowered for term in vehicle_terms):
            return "VEHICLE_RAG"
        return "CHAT"

    async def _chat(self, state: WorkflowState) -> dict:
        principal = self._principal(state)
        context = await self.memory.context(principal, state["session_id"], state["message"])
        result = await self.runtime.dispatch(
            principal, state["session_id"], AgentCode.CHAT, state["message"], {"memory": context}
        )
        return {"reply": result["answer"], "artifacts": {"a2aTask": result["taskId"]}}

    async def _rag(self, state: WorkflowState) -> dict:
        result = await self.runtime.dispatch(
            self._principal(state), state["session_id"], AgentCode.VEHICLE_RAG, state["message"]
        )
        return {
            "reply": result["answer"],
            "artifacts": {"sources": result["sources"], "a2aTask": result["taskId"]},
        }

    async def _translate(self, state: WorkflowState) -> dict:
        principal = self._principal(state)
        decision = await self.permission_tools.authorize(principal, "ai_agent:execute")
        if not bool(decision.get("allowed")):
            raise PermissionError("当前用户没有 AI Agent 权限策略执行能力")
        snapshot = await self.permission_tools.snapshot(principal)
        result = await self.runtime.dispatch(
            principal,
            state["session_id"],
            AgentCode.POLICY_TRANSLATOR,
            state["message"],
            {"permissionSnapshot": snapshot, "pageContext": state.get("page_context", {})},
        )
        return {"permission_snapshot": snapshot, "translation": result.get("result", {})}

    async def _risk(self, state: WorkflowState) -> dict:
        result = await self.runtime.dispatch(
            self._principal(state),
            state["session_id"],
            AgentCode.CONFLICT_RISK,
            json.dumps(state["translation"], ensure_ascii=False),
            {"permissionSnapshot": state["permission_snapshot"]},
        )
        return {"risk": result.get("result", {})}

    async def _impact(self, state: WorkflowState) -> dict:
        result = await self.runtime.dispatch(
            self._principal(state),
            state["session_id"],
            AgentCode.IMPACT_ANALYZER,
            json.dumps(state["translation"], ensure_ascii=False),
            {"permissionSnapshot": state["permission_snapshot"]},
        )
        return {"impact": result.get("result", {})}

    async def _behavior(self, state: WorkflowState) -> dict:
        result = await self.runtime.dispatch(
            self._principal(state),
            state["session_id"],
            AgentCode.PERMISSION_EXECUTOR,
            json.dumps(state["translation"], ensure_ascii=False),
            {"risk": state["risk"], "impact": state["impact"]},
        )
        raw = result.get("result", {}).get("behaviors", [])
        behaviors = [PolicyBehavior.model_validate(item).model_dump(mode="json") for item in raw]
        return {"behaviors": behaviors}

    async def _simulate(self, state: WorkflowState) -> dict:
        behaviors = [PolicyBehavior.model_validate(item) for item in state.get("behaviors", [])]
        simulation = await self.permission_tools.simulate(self._principal(state), behaviors)
        return {"simulation": simulation}

    async def _approval(self, state: WorkflowState) -> dict:
        decision = interrupt(
            {
                "type": "POLICY_APPROVAL",
                "message": "策略已完成翻译、风险分析、影响推算和沙箱模拟，请确认行为清单。",
                "translation": state["translation"],
                "risk": state["risk"],
                "impact": state["impact"],
                "simulation": state["simulation"],
                "behaviors": state["behaviors"],
            }
        )
        if not decision.get("approved"):
            return {"behaviors": [], "reply": "已取消权限策略执行，未修改任何权限数据。"}
        edited = decision.get("editedBehaviors")
        if edited is not None:
            validated = [
                PolicyBehavior.model_validate(item).model_dump(mode="json") for item in edited
            ]
            return {"behaviors": validated}
        return {}

    async def _execute(self, state: WorkflowState) -> dict:
        behaviors = [PolicyBehavior.model_validate(item) for item in state["behaviors"]]
        simulation = await self.permission_tools.simulate(self._principal(state), behaviors)
        if not bool(simulation.get("allowed")):
            raise ValueError("人工确认后的行为列表未通过最终模拟校验")
        result = await self.permission_tools.apply(
            self._principal(state), state["run_id"], behaviors
        )
        return {"simulation": simulation, "execution": result}

    async def _verify(self, state: WorkflowState) -> dict:
        checks = state.get("simulation", {}).get("verificationChecks", [])
        try:
            result = await self.permission_tools.verify(self._principal(state), checks)
        except Exception as exception:
            result = {
                "passed": False,
                "results": [],
                "error": f"权限验证接口调用失败：{exception}",
            }
        return {"verification": result}

    async def _test_plan(self, state: WorkflowState) -> dict:
        try:
            result = await self.runtime.dispatch(
                self._principal(state),
                state["session_id"],
                AgentCode.TEST_ROLLBACK,
                json.dumps(state.get("behaviors", []), ensure_ascii=False),
                {
                    "simulation": state.get("simulation", {}),
                    "execution": state.get("execution", {}),
                    "requiredRule": "任一真实权限验证失败必须完整回滚",
                },
            )
            plan = result.get("result", {})
        except Exception as exception:
            # 测试 Agent 不可用时仍执行 Java 生成的确定性验证样本
            plan = {
                "fallback": True,
                "reason": str(exception),
                "checks": state.get("simulation", {}).get("verificationChecks", []),
            }
        return {"test_plan": plan}

    async def _rollback(self, state: WorkflowState) -> dict:
        result = await self.permission_tools.rollback(self._principal(state), state["run_id"])
        return {"rollback": result}

    async def _policy_reply(self, state: WorkflowState) -> dict:
        if state.get("reply"):
            return {"artifacts": self._policy_artifacts(state)}
        if state.get("rollback"):
            reply = "权限验证未通过，已按照权限执行 Agent 的行为清单完成逆序回滚。"
        else:
            reply = "权限策略已执行并通过验证。"
        return {"reply": reply, "artifacts": self._policy_artifacts(state)}

    async def _output_guard(self, state: WorkflowState) -> dict:
        allowed, reason = await self.safety.check_output(state.get("reply", ""))
        if not allowed:
            return {"reply": reason or "输出被安全规则阻断。"}
        return {}

    def _policy_artifacts(self, state: WorkflowState) -> dict:
        return {
            "translation": state.get("translation"),
            "risk": state.get("risk"),
            "impact": state.get("impact"),
            "behaviors": state.get("behaviors"),
            "simulation": state.get("simulation"),
            "execution": state.get("execution"),
            "testPlan": state.get("test_plan"),
            "verification": state.get("verification"),
            "rollback": state.get("rollback"),
        }

    async def _owned_run(self, principal: Principal, run_id: str) -> dict:
        row = await self.database.fetch_one(
            "SELECT * FROM agent_run WHERE id=%s AND tenant_id=%s AND user_id=%s",
            (run_id, principal.tenant_id, principal.user_id),
        )
        if row is None:
            raise LookupError("Agent 运行不存在")
        return row

    @staticmethod
    def _principal(state: WorkflowState) -> Principal:
        return Principal(**state["principal"], token="internal")

    @staticmethod
    def _json(value: Any, fallback: Any) -> Any:
        if value is None:
            return fallback
        if isinstance(value, (dict, list)):
            return value
        return json.loads(value)
