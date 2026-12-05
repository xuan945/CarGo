"""Conversation memory using a Qdrant collection isolated from the knowledge base."""

from typing import Any

from app.config import Settings
from app.providers import ModelProvider
from app.vector_store import QdrantStore, stable_point_id


class ConversationMemory:
    def __init__(self, settings: Settings, models: ModelProvider, qdrant: QdrantStore):
        self.settings = settings
        self.models = models
        self.qdrant = qdrant

    async def remember_turn(
        self,
        user_id: int,
        session_id: str,
        user_message_id: str,
        user_text: str,
        assistant_message_id: str,
        assistant_text: str,
    ) -> None:
        """Embed both sides independently so later questions can match either wording."""
        texts = [user_text, assistant_text]
        vectors = await self.models.embed(texts)
        rows = []
        for role, message_id, text, vector in zip(
            ("user", "assistant"),
            (user_message_id, assistant_message_id),
            texts,
            vectors,
            strict=True,
        ):
            rows.append(
                (
                    stable_point_id(f"memory:{message_id}"),
                    vector,
                    {
                        "user_id": user_id,
                        "session_id": session_id,
                        "message_id": message_id,
                        "role": role,
                        "text": text,
                    },
                )
            )
        await self.qdrant.upsert(self.settings.cargo_memory_collection, rows)

    async def recall(self, user_id: int, query: str, limit: int = 6) -> list[dict[str, Any]]:
        vector = (await self.models.embed([query]))[0]
        return await self.qdrant.search(
            self.settings.cargo_memory_collection,
            vector,
            limit,
            filters=[{"key": "user_id", "match": {"value": user_id}}],
        )
