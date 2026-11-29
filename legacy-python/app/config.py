from functools import lru_cache
from typing import Literal

from pydantic import Field, SecretStr, model_validator
from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    model_config = SettingsConfigDict(env_file=".env", extra="ignore")
    deployment_mode: Literal["development", "production", "test"] = "development"
    database_url: str = "postgresql+psycopg://signal:signal-local-only@127.0.0.1:55435/signal"
    app_origin: str = "http://localhost:8095"
    session_secret: SecretStr = SecretStr("")
    cookie_secure: bool = False
    gemini_api_key: SecretStr = SecretStr("")
    gemini_model: str = ""
    llm_enabled: bool = False
    llm_provider_limits_verified: bool = False
    llm_project_scope: str = "single-google-project"
    llm_thinking_level: str = "minimal"
    llm_max_input_tokens: int = Field(3000, ge=128, le=3000)
    llm_max_output_tokens: int = Field(1000, ge=100, le=1000)
    llm_max_concurrency: int = Field(1, ge=1, le=1)
    llm_requests_per_minute: int = Field(2, ge=1, le=2)
    llm_requests_per_day: int = Field(20, ge=1, le=20)
    llm_input_tokens_per_minute: int = Field(8000, ge=128, le=8000)
    llm_total_tokens_per_day: int = Field(60000, ge=1000, le=60000)
    max_pages: int = Field(25, ge=1, le=25)
    max_depth: int = Field(3, ge=0, le=3)
    max_destinations: int = Field(150, ge=1, le=150)
    max_requests: int = Field(220, ge=5, le=220)
    max_active_audits: int = Field(2, ge=1, le=2)
    max_queued_jobs: int = Field(20, ge=1, le=20)
    audit_deadline_seconds: int = Field(240, ge=10, le=600)
    fetch_timeout_seconds: float = Field(12, ge=1, le=30)
    max_response_bytes: int = Field(2097152, ge=1024, le=4194304)
    retention_days: int = Field(30, ge=1, le=365)
    performance_enabled: bool = False
    performance_url: str = ""
    user_agent: str = "SignalAudit/0.1 (+read-only SEO research)"

    @model_validator(mode="after")
    def secure_production(self):
        if not self.database_url.startswith("postgresql+psycopg://"):
            raise ValueError("PostgreSQL with psycopg is required")
        if self.deployment_mode == "production":
            if len(self.session_secret.get_secret_value()) < 32 or not self.cookie_secure:
                raise ValueError("Production needs a 32-character secret and secure cookies")
            if (
                not self.app_origin.startswith("https://")
                or "signal-local-only" in self.database_url
            ):
                raise ValueError("Production needs HTTPS and a private database credential")
            # This first release is deliberately blocked pending an independent egress review.
            raise ValueError("Production release blocked: isolated browser egress review pending")
        return self


@lru_cache
def settings() -> Settings:
    return Settings()
