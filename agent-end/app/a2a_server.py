from __future__ import annotations

import json

from a2a.helpers import (
    get_message_text,
    new_task_from_user_message,
    new_text_artifact_update_event,
    new_text_status_update_event,
)
from a2a.server.agent_execution import AgentExecutor, RequestContext
from a2a.server.events import EventQueue
from a2a.server.request_handlers import DefaultRequestHandler
from a2a.server.routes import create_agent_card_routes, create_jsonrpc_routes
from a2a.server.tasks import InMemoryTaskStore
from a2a.types import AgentCapabilities, AgentCard, AgentInterface, AgentSkill, TaskState

from app.agent_runtime import AgentRuntime
from app.config import Settings
from app.models import AgentCode, Principal


class CargoAgentExecutor(AgentExecutor):
    """A2A 1.0 任务执行器，严格使用 Task→状态→Artifact→终态事件序列。"""

    def __init__(self, runtime: AgentRuntime):
        self.runtime = runtime

    async def execute(self, context: RequestContext, event_queue: EventQueue) -> None:
        task = context.current_task or new_task_from_user_message(context.message)
        await event_queue.enqueue_event(task)
        await event_queue.enqueue_event(
            new_text_status_update_event(
                task_id=task.id,
                context_id=task.context_id,
                state=TaskState.TASK_STATE_WORKING,
                text="CarGo Agent 正在处理任务",
            )
        )
        try:
            payload = json.loads(get_message_text(context.message))
            agent_code = AgentCode(payload["agentCode"])
            principal = Principal(
                user_id=int(payload["userId"]),
                tenant_id=int(payload["tenantId"]),
                username=str(payload.get("username", "a2a-internal")),
                token="internal",
            )
            result = await self.runtime.dispatch(
                principal,
                str(payload.get("sessionId") or task.context_id),
                agent_code,
                str(payload["message"]),
                payload.get("context") or {},
            )
            await event_queue.enqueue_event(
                new_text_artifact_update_event(
                    task_id=task.id,
                    context_id=task.context_id,
                    name="result",
                    text=json.dumps(result, ensure_ascii=False),
                )
            )
            await event_queue.enqueue_event(
                new_text_status_update_event(
                    task_id=task.id,
                    context_id=task.context_id,
                    state=TaskState.TASK_STATE_COMPLETED,
                    text="任务完成",
                )
            )
        except Exception as exception:
            await event_queue.enqueue_event(
                new_text_status_update_event(
                    task_id=task.id,
                    context_id=task.context_id,
                    state=TaskState.TASK_STATE_FAILED,
                    text=f"任务失败：{exception}",
                )
            )

    async def cancel(self, context: RequestContext, event_queue: EventQueue) -> None:
        task = context.current_task
        if task is not None:
            await event_queue.enqueue_event(
                new_text_status_update_event(
                    task_id=task.id,
                    context_id=task.context_id,
                    state=TaskState.TASK_STATE_CANCELED,
                    text="任务已取消",
                )
            )


def create_a2a_routes(settings: Settings, runtime: AgentRuntime):
    skills = [
        AgentSkill(
            id=code.value.lower(),
            name=code.value,
            description=f"CarGo 预制 {code.value} Agent",
            tags=["cargo", "management", code.value.lower()],
            input_modes=["application/json", "text/plain"],
            output_modes=["application/json", "text/plain"],
            examples=[],
        )
        for code in AgentCode
    ]
    card = AgentCard(
        name="CarGo Central Multi-Agent",
        description="CarGo 管理后台中心化多 Agent A2A 服务",
        supported_interfaces=[
            AgentInterface(
                protocol_binding="JSONRPC",
                protocol_version="1.0",
                url=f"{settings.public_base_url}/a2a/jsonrpc/",
            )
        ],
        version="0.1.0",
        default_input_modes=["application/json", "text/plain"],
        default_output_modes=["application/json", "text/plain"],
        capabilities=AgentCapabilities(streaming=True, extended_agent_card=False),
        skills=skills,
    )
    handler = DefaultRequestHandler(
        agent_executor=CargoAgentExecutor(runtime),
        task_store=InMemoryTaskStore(),
        agent_card=card,
    )
    return [
        *create_agent_card_routes(card),
        *create_jsonrpc_routes(handler, rpc_url="/a2a/jsonrpc/"),
    ]
