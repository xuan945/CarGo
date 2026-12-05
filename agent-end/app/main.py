"""Application assembly and lifecycle management for the CarGo AI service."""

from contextlib import asynccontextmanager

from fastapi import FastAPI
from langgraph.checkpoint.sqlite.aio import AsyncSqliteSaver

from app.agents import CasualChatAgent, InventoryAgent, VehicleKnowledgeAgent
from app.api import router
from app.config import get_settings
from app.database import Database
from app.graph import AgentGraph, create_langfuse_callback
from app.java_client import JavaBusinessClient
from app.mcp_gateway import CargoMcpGateway
from app.memory import ConversationMemory
from app.providers import ModelProvider, WebSearchProvider
from app.rag import RagService
from app.vector_store import ElasticsearchStore, QdrantStore


@asynccontextmanager
async def lifespan(app: FastAPI):
    settings = get_settings()
    database = Database(settings.cargo_agent_database_path)
    models = ModelProvider(settings)
    qdrant = QdrantStore(
        settings.qdrant_url,
        settings.qdrant_api_key,
        settings.cargo_agent_embedding_dimensions,
    )
    elasticsearch = ElasticsearchStore(
        settings.elasticsearch_url,
        settings.cargo_rag_es_index,
        username=settings.elasticsearch_username,
        password=settings.elasticsearch_password,
    )
    rag = RagService(
        settings,
        models,
        qdrant,
        elasticsearch,
        WebSearchProvider(settings),
    )
    memory = ConversationMemory(settings, models, qdrant)
    java = JavaBusinessClient(settings)
    checkpoint_path = str(settings.cargo_agent_database_path.with_suffix(".checkpoints.db"))
    async with AsyncSqliteSaver.from_conn_string(checkpoint_path) as checkpointer:
        app.state.database = database
        app.state.rag = rag
        app.state.memory = memory
        app.state.graph = AgentGraph(
            database=database,
            models=models,
            memory=memory,
            casual=CasualChatAgent(models),
            knowledge=VehicleKnowledgeAgent(models, rag),
            inventory=InventoryAgent(models, CargoMcpGateway(java)),
            checkpointer=checkpointer,
            langfuse_callback=create_langfuse_callback(settings),
        )
        yield


app = FastAPI(
    title="CarGo Agent Service",
    version="0.1.0",
    description="C-end multi-agent orchestration; business truth remains in Java services.",
    lifespan=lifespan,
)
app.include_router(router)


@app.get("/actuator/health")
def health() -> dict[str, str]:
    return {"status": "UP"}
