"""Centralized, environment-only configuration for the AI service."""

from functools import lru_cache
from pathlib import Path

from pydantic import Field, model_validator
from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    """Runtime settings with safe local defaults and no embedded production secrets."""

    model_config = SettingsConfigDict(env_file=".env", extra="ignore")

    cargo_agent_env: str = "development"
    cargo_agent_host: str = "0.0.0.0"
    cargo_agent_port: int = 8210
    cargo_agent_database_path: Path = Path("./data/cargo-agent.db")

    cargo_auth_jwt_secret: str = Field(default="", repr=False)
    cargo_auth_jwt_issuer: str = "cargo-auth-service"
    cargo_platform_super_admin_user_ids: str = "1"

    dashscope_api_key: str = Field(default="", repr=False)
    dashscope_base_url: str = "https://dashscope.aliyuncs.com/compatible-mode/v1"
    cargo_agent_chat_model: str = "qwen-plus"
    cargo_agent_embedding_model: str = "qwen3.7-text-embedding-flash"
    cargo_agent_embedding_dimensions: int = 1024
    cargo_agent_rerank_model: str = "qwen3-rerank"
    cargo_agent_rerank_url: str = ""

    qdrant_url: str = "http://127.0.0.1:6333"
    qdrant_api_key: str = Field(default="", repr=False)
    cargo_rag_collection: str = "cargo_vehicle_knowledge"
    cargo_memory_collection: str = "cargo_chat_memory"
    elasticsearch_url: str = "http://127.0.0.1:9200"
    elasticsearch_username: str = ""
    elasticsearch_password: str = Field(default="", repr=False)
    cargo_rag_es_index: str = "cargo_vehicle_knowledge"
    cargo_retrieval_quality_threshold: float = Field(default=0.45, ge=0, le=1)
    cargo_web_search_enabled: bool = False
    tavily_api_key: str = Field(default="", repr=False)

    cargo_vehicle_service_url: str = "http://127.0.0.1:8204"
    cargo_auction_service_url: str = "http://127.0.0.1:8206"
    cargo_flash_sale_service_url: str = "http://127.0.0.1:8207"
    cargo_lead_service_url: str = "http://127.0.0.1:8205"
    cargo_internal_token: str = Field(default="", repr=False)

    langfuse_public_key: str = ""
    langfuse_secret_key: str = Field(default="", repr=False)
    langfuse_base_url: str = "https://cloud.langfuse.com"

    @property
    def super_admin_user_ids(self) -> set[int]:
        """Parse the allowlist once and ignore malformed empty entries."""
        return {
            int(item.strip())
            for item in self.cargo_platform_super_admin_user_ids.split(",")
            if item.strip().isdigit()
        }

    @model_validator(mode="after")
    def validate_collection_isolation(self) -> "Settings":
        """Conversation memory and knowledge documents must never share a collection."""
        if self.cargo_rag_collection == self.cargo_memory_collection:
            raise ValueError("CARGO_RAG_COLLECTION 与 CARGO_MEMORY_COLLECTION 不能同名")
        return self


@lru_cache
def get_settings() -> Settings:
    """Return one immutable-by-convention settings instance per process."""
    settings = Settings()
    if len(settings.cargo_auth_jwt_secret.encode("utf-8")) < 32:
        raise RuntimeError("请配置至少 32 字节的 CARGO_AUTH_JWT_SECRET")
    if bool(settings.elasticsearch_username) != bool(settings.elasticsearch_password):
        raise RuntimeError("请同时配置 ELASTICSEARCH_USERNAME 和 ELASTICSEARCH_PASSWORD")
    return settings
