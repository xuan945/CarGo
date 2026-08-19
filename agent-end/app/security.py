from __future__ import annotations

import hashlib
import html
import re
import unicodedata
from urllib.parse import unquote

import jwt
from fastapi import Header, HTTPException

from app.config import Settings
from app.db import ConfigRepository
from app.models import Principal, SafetyRule


class JwtAuthenticator:
    """验证 CarGo 后台 access token，不接受外部买家令牌。"""

    def __init__(self, settings: Settings):
        self.settings = settings

    def verify(self, authorization: str | None) -> Principal:
        if not authorization or not authorization.startswith("Bearer "):
            raise HTTPException(status_code=401, detail="未登录或令牌无效")
        try:
            token = authorization[7:].strip()
            claims = jwt.decode(
                token,
                self.settings.jwt_secret,
                algorithms=["HS256"],
                issuer=self.settings.jwt_issuer,
                options={"require": ["exp", "sub", "tenantId", "typ"]},
            )
            if claims.get("typ") != "ACCESS" or claims.get("actorType", "INTERNAL") != "INTERNAL":
                raise ValueError("actor type is not back office")
            return Principal(
                user_id=int(claims["sub"]),
                tenant_id=int(claims["tenantId"]),
                username=str(claims.get("username", "")),
                token=token,
            )
        except Exception as exception:
            raise HTTPException(status_code=401, detail="未登录或令牌无效") from exception


class SafetyService:
    """配置驱动的输入与输出安全护栏。"""

    def __init__(self, repository: ConfigRepository):
        self.repository = repository

    async def check_input(self, text: str) -> tuple[bool, str | None]:
        return self._check(text, await self.repository.list_safety_rules(), "INPUT")

    async def check_output(self, text: str) -> tuple[bool, str | None]:
        return self._check(text, await self.repository.list_safety_rules(), "OUTPUT")

    def _check(self, text: str, rules: list[SafetyRule], direction: str) -> tuple[bool, str | None]:
        normalized, compact = self._normalize(text)
        for rule in rules:
            if rule.direction not in {direction, "BOTH"}:
                continue
            matched = False
            if rule.rule_type == "KEYWORD":
                matched = any(self._term(term, normalized, compact) for term in rule.keywords)
            elif rule.rule_type == "COMBO":
                matched = any(
                    self._term(term, normalized, compact) for term in rule.combo_a
                ) and any(self._term(term, normalized, compact) for term in rule.combo_b)
            elif rule.rule_type == "REGEX" and rule.pattern:
                try:
                    matched = re.search(rule.pattern, text, re.IGNORECASE) is not None
                except re.error:
                    matched = True
            if matched and rule.action == "BLOCK":
                digest = hashlib.sha256(text.encode("utf-8")).hexdigest()[:16]
                return False, f"安全规则 {rule.rule_code} 已阻断请求（摘要 {digest}）"
        return True, None

    @staticmethod
    def _normalize(text: str) -> tuple[str, str]:
        value = unicodedata.normalize("NFKC", html.unescape(unquote(text or ""))).casefold()
        normalized = re.sub(r"\s+", " ", value).strip()
        compact = re.sub(r"[\s_\-–—.·*]+", "", normalized)
        return normalized, compact

    def _term(self, term: str, normalized: str, compact: str) -> bool:
        term_normalized, term_compact = self._normalize(term)
        return (term_normalized and term_normalized in normalized) or (
            term_compact and term_compact in compact
        )


def principal_dependency(authenticator: JwtAuthenticator):
    async def dependency(authorization: str | None = Header(default=None)) -> Principal:
        return authenticator.verify(authorization)

    return dependency
