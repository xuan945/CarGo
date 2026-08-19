from __future__ import annotations

import json
from uuid import uuid4

from app.db import ConfigRepository, Database
from app.llm import LiteLlmGateway
from app.models import AgentCode, Principal


class MemoryService:
    """会话消息、摘要和逐轮向量记忆。"""

    def __init__(self, database: Database, configs: ConfigRepository, llm: LiteLlmGateway):
        self.database = database
        self.configs = configs
        self.llm = llm

    async def ensure_session(
        self,
        principal: Principal,
        session_id: str | None,
        first_message: str,
    ) -> str:
        if session_id:
            row = await self.database.fetch_one(
                "SELECT id FROM agent_session WHERE id=%s AND tenant_id=%s AND user_id=%s AND status='ACTIVE'",
                (session_id, principal.tenant_id, principal.user_id),
            )
            if row:
                return session_id
        value = uuid4().hex
        await self.database.execute(
            "INSERT INTO agent_session(id,tenant_id,user_id,title,status) VALUES(%s,%s,%s,%s,'ACTIVE')",
            (value, principal.tenant_id, principal.user_id, first_message[:80]),
        )
        return value

    async def append(
        self,
        principal: Principal,
        session_id: str,
        role: str,
        content: str,
        metadata: dict | None = None,
    ) -> None:
        embedding = (await self.llm.embed([content]))[0]
        await self.database.execute(
            """
            INSERT INTO agent_message(
              session_id,tenant_id,user_id,role,content,embedding_json,metadata_json
            ) VALUES(%s,%s,%s,%s,%s,%s,%s)
            """,
            (
                session_id,
                principal.tenant_id,
                principal.user_id,
                role,
                content,
                json.dumps(embedding),
                json.dumps(metadata or {}, ensure_ascii=False),
            ),
        )
        await self.database.execute(
            "UPDATE agent_session SET updated_at=CURRENT_TIMESTAMP(3) WHERE id=%s",
            (session_id,),
        )
        await self._summarize_if_needed(principal, session_id)

    async def context(self, principal: Principal, session_id: str, query: str) -> str:
        session = await self.database.fetch_one(
            "SELECT summary FROM agent_session WHERE id=%s AND tenant_id=%s AND user_id=%s",
            (session_id, principal.tenant_id, principal.user_id),
        )
        rows = await self.database.fetch_all(
            "SELECT role,content,embedding_json FROM agent_message WHERE session_id=%s ORDER BY id DESC LIMIT 80",
            (session_id,),
        )
        query_vector = (await self.llm.embed([query]))[0]
        scored = []
        for row in rows:
            vector = row["embedding_json"]
            vector = vector if isinstance(vector, list) else json.loads(vector)
            score = sum(a * b for a, b in zip(query_vector, vector, strict=False))
            scored.append((score, row))
        relevant = sorted(scored, key=lambda item: item[0], reverse=True)[:8]
        recent = list(reversed(rows[:10]))
        merged: list[dict] = []
        seen: set[str] = set()
        for row in [*recent, *(item[1] for item in relevant)]:
            key = f"{row['role']}:{row['content']}"
            if key not in seen:
                seen.add(key)
                merged.append(row)
        history = "\n".join(f"{row['role']}: {row['content']}" for row in merged)
        return f"会话摘要：{session.get('summary') or '无'}\n相关与近期对话：\n{history}"

    async def list_sessions(self, principal: Principal) -> list[dict]:
        return await self.database.fetch_all(
            """
            SELECT s.id AS sessionId,s.title,s.summary,s.status,
              s.created_at AS createdAt,s.updated_at AS updatedAt,
              (SELECT r.id FROM agent_run r
               WHERE r.session_id=s.id AND r.status='PAUSED'
               ORDER BY r.updated_at DESC LIMIT 1) AS pausedRunId
            FROM agent_session s
            WHERE s.tenant_id=%s AND s.user_id=%s AND s.status='ACTIVE'
            ORDER BY s.updated_at DESC LIMIT 100
            """,
            (principal.tenant_id, principal.user_id),
        )

    async def messages(self, principal: Principal, session_id: str) -> list[dict]:
        return await self.database.fetch_all(
            """
            SELECT id,role,content,metadata_json AS metadata,created_at AS createdAt
            FROM agent_message WHERE session_id=%s AND tenant_id=%s AND user_id=%s ORDER BY id
            """,
            (session_id, principal.tenant_id, principal.user_id),
        )

    async def _summarize_if_needed(self, principal: Principal, session_id: str) -> None:
        count = await self.database.fetch_one(
            "SELECT COUNT(*) AS total FROM agent_message WHERE session_id=%s",
            (session_id,),
        )
        if int(count["total"]) < 12 or int(count["total"]) % 6 != 0:
            return
        rows = await self.database.fetch_all(
            "SELECT role,content FROM agent_message WHERE session_id=%s ORDER BY id DESC LIMIT 20",
            (session_id,),
        )
        definition = await self.configs.get_agent(AgentCode.CHAT)
        try:
            summary = await self.llm.complete_text(
                definition,
                "请将以下对话压缩为事实、偏好、未完成事项三部分，禁止新增信息。",
                "\n".join(f"{row['role']}: {row['content']}" for row in reversed(rows)),
            )
            await self.database.execute(
                "UPDATE agent_session SET summary=%s WHERE id=%s AND tenant_id=%s AND user_id=%s",
                (summary[:8000], session_id, principal.tenant_id, principal.user_id),
            )
        except Exception:
            return
