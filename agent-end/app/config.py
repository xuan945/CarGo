from functools import lru_cache
from pathlib import Path

from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    """Agent 服务基础设施配置，所有值均可由环境变量覆盖。"""

    model_config = SettingsConfigDict(
        env_prefix="CARGO_AGENT_",
        env_file=".env",
        extra="ignore",
    )

    host: str = "127.0.0.1"
    port: int = 8110
    public_base_url: str = "http://127.0.0.1:8110"
    db_host: str = "${CARGO_AGENT_DB_HOST}"
    db_port: int = 3306
    db_name: str = "cargo"
    db_user: str = "cargo"
    db_password: str = "${CARGO_AGENT_DB_PASSWORD}"
    redis_url: str = "${CARGO_AGENT_REDIS_URL}"
    permission_base_url: str = "http://127.0.0.1:8103"
    permission_internal_token: str = "${CARGO_AGENT_DB_PASSWORD}"
    jwt_secret: str = "CargoDevelopmentJwtSecret2026_ChangeInProduction"
    jwt_issuer: str = "cargo-auth-service"
    default_llm: str = "ollama/qwen3:8b"
    default_llm_base_url: str = "http://127.0.0.1:11434"
    default_embedding: str = "ollama/nomic-embed-text"
    default_temperature: float = 0.2
    default_max_tokens: int = 2048
    default_call_timeout_seconds: int = 45
    checkpoint_path: Path = Path("./data/checkpoints.sqlite")
    max_upload_bytes: int = 20 * 1024 * 1024


@lru_cache
def get_settings() -> Settings:
    return Settings()
