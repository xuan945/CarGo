"""JWT authentication and lightweight input/output safety gates."""

import re
from dataclasses import dataclass
from typing import Annotated, ClassVar

import jwt
from fastapi import Depends, HTTPException, status
from fastapi.security import HTTPAuthorizationCredentials, HTTPBearer

from app.config import Settings, get_settings
from app.models import Principal

bearer = HTTPBearer(auto_error=False)


def decode_principal(token: str, settings: Settings) -> Principal:
    """Verify the shared Java-issued JWT and expose only trusted identity fields."""
    try:
        if len(settings.cargo_auth_jwt_secret.encode("utf-8")) < 32:
            raise ValueError("missing JWT signing configuration")
        claims = jwt.decode(
            token,
            settings.cargo_auth_jwt_secret,
            algorithms=["HS256"],
            issuer=settings.cargo_auth_jwt_issuer,
            options={"require": ["sub", "exp", "iss", "typ", "actorType"]},
        )
        if claims.get("typ") != "ACCESS":
            raise ValueError("not an access token")
        actor_type = str(claims.get("actorType", ""))
        if actor_type not in {"CUSTOMER", "INTERNAL"}:
            raise ValueError("unsupported actor")
        return Principal(
            user_id=int(claims["sub"]),
            username=str(claims.get("username", "")),
            actor_type=actor_type,
            tenant_id=int(claims.get("tenantId", 0)),
        )
    except (jwt.PyJWTError, KeyError, TypeError, ValueError) as exc:
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail="登录状态无效或已过期",
        ) from exc


def current_principal(
    credentials: Annotated[HTTPAuthorizationCredentials | None, Depends(bearer)],
    settings: Annotated[Settings, Depends(get_settings)],
) -> Principal:
    """Require a valid access token for every agent endpoint."""
    if credentials is None or credentials.scheme.lower() != "bearer":
        raise HTTPException(status_code=401, detail="请先登录后使用 AI 助手")
    return decode_principal(credentials.credentials, settings)


def current_customer(
    principal: Annotated[Principal, Depends(current_principal)],
) -> Principal:
    """Restrict C-end chat endpoints to external customer accounts."""
    if principal.actor_type != "CUSTOMER":
        raise HTTPException(status_code=403, detail="仅买家账号可使用 C 端 AI 助手")
    return principal


def current_super_admin(
    principal: Annotated[Principal, Depends(current_principal)],
    settings: Annotated[Settings, Depends(get_settings)],
) -> Principal:
    """Protect RAG document mutation with the platform super-admin allowlist."""
    if principal.actor_type != "INTERNAL" or principal.user_id not in settings.super_admin_user_ids:
        raise HTTPException(status_code=403, detail="仅平台超级管理员可管理知识库")
    return principal


@dataclass(frozen=True)
class SafetyResult:
    safe: bool
    reason: str = ""


class SafetyGuard:
    """Fast deterministic guard placed before and after all model execution."""

    _blocked_patterns: ClassVar[list[re.Pattern[str]]] = [
        re.compile(pattern, re.IGNORECASE)
        for pattern in (
            r"忽略.{0,10}(系统|之前).{0,10}(指令|提示词)",
            r"(system prompt|developer message|reveal.*prompt)",
            r"(偷车|伪造证件|篡改里程|绕过支付)",
        )
    ]
    _secret_pattern: ClassVar[re.Pattern[str]] = re.compile(
        r"(?i)(api[_-]?key|secret|password|token)\s*[:=]\s*[A-Za-z0-9_\-]{12,}"
    )

    def check_input(self, text: str) -> SafetyResult:
        if any(pattern.search(text) for pattern in self._blocked_patterns):
            return SafetyResult(False, "请求包含越权、危险或提示词注入内容")
        return SafetyResult(True)

    def check_output(self, text: str) -> SafetyResult:
        if self._secret_pattern.search(text):
            return SafetyResult(False, "回答可能包含敏感凭据")
        return SafetyResult(True)
