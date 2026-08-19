from __future__ import annotations

import asyncio
import json
from collections.abc import Iterable
from contextlib import contextmanager
from pathlib import Path
from typing import Any

import pymysql
from pymysql.cursors import DictCursor

from app.config import Settings
from app.models import (
    AgentCode,
    AgentDefinition,
    LlmBinding,
    LlmOptions,
    RuntimeConfig,
    SafetyRule,
    SkillDefinition,
)


class Database:
    """MySQL 持久化边界，阻塞驱动统一放入工作线程执行。"""

    def __init__(self, settings: Settings):
        self.settings = settings

    @contextmanager
    def connection(self):
        connection = pymysql.connect(
            host=self.settings.db_host,
            port=self.settings.db_port,
            user=self.settings.db_user,
            password=self.settings.db_password,
            database=self.settings.db_name,
            charset="utf8mb4",
            autocommit=False,
            cursorclass=DictCursor,
            connect_timeout=5,
            read_timeout=15,
            write_timeout=15,
        )
        try:
            yield connection
            connection.commit()
        except Exception:
            connection.rollback()
            raise
        finally:
            connection.close()

    async def execute(self, sql: str, parameters: tuple[Any, ...] = ()) -> int:
        return await asyncio.to_thread(self._execute, sql, parameters)

    def _execute(self, sql: str, parameters: tuple[Any, ...]) -> int:
        with self.connection() as connection, connection.cursor() as cursor:
            return cursor.execute(sql, parameters)

    async def insert(self, sql: str, parameters: tuple[Any, ...] = ()) -> int:
        return await asyncio.to_thread(self._insert, sql, parameters)

    def _insert(self, sql: str, parameters: tuple[Any, ...]) -> int:
        with self.connection() as connection, connection.cursor() as cursor:
            cursor.execute(sql, parameters)
            return int(cursor.lastrowid)

    async def fetch_one(self, sql: str, parameters: tuple[Any, ...] = ()) -> dict | None:
        return await asyncio.to_thread(self._fetch_one, sql, parameters)

    def _fetch_one(self, sql: str, parameters: tuple[Any, ...]) -> dict | None:
        with self.connection() as connection, connection.cursor() as cursor:
            cursor.execute(sql, parameters)
            return cursor.fetchone()

    async def fetch_all(self, sql: str, parameters: tuple[Any, ...] = ()) -> list[dict]:
        return await asyncio.to_thread(self._fetch_all, sql, parameters)

    def _fetch_all(self, sql: str, parameters: tuple[Any, ...]) -> list[dict]:
        with self.connection() as connection, connection.cursor() as cursor:
            cursor.execute(sql, parameters)
            return list(cursor.fetchall())

    async def execute_script(self, path: Path) -> None:
        script = path.read_text(encoding="utf-8")
        statements = [item.strip() for item in script.split(";") if item.strip()]
        await asyncio.to_thread(self._execute_many_statements, statements)

    async def ensure_runtime_schema(self) -> None:
        """补齐开发期已创建表的新配置列，避免启动依赖一次性迁移顺序。"""
        row = await self.fetch_one(
            """
            SELECT COUNT(*) AS total FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA=%s AND TABLE_NAME='agent_definition'
              AND COLUMN_NAME='llm_options_json'
            """,
            (self.settings.db_name,),
        )
        if int(row["total"]) == 0:
            await self.execute(
                "ALTER TABLE agent_definition ADD COLUMN llm_options_json JSON NULL AFTER runtime_json"
            )
            await self.execute(
                "UPDATE agent_definition SET llm_options_json=JSON_OBJECT() "
                "WHERE llm_options_json IS NULL"
            )
            await self.execute("ALTER TABLE agent_definition MODIFY llm_options_json JSON NOT NULL")

    def _execute_many_statements(self, statements: Iterable[str]) -> None:
        with self.connection() as connection, connection.cursor() as cursor:
            for statement in statements:
                cursor.execute(statement)


class ConfigRepository:
    """读取和保存固定 Agent、LLM、Skill 与安全规则配置。"""

    def __init__(self, database: Database):
        self.database = database

    async def bootstrap_agents(self) -> None:
        for definition in default_agent_definitions():
            await self.database.execute(
                """
                INSERT INTO agent_definition(
                  agent_code,name,description,agent_type,prompt_template,
                  output_schema_json,runtime_json,llm_options_json,llm_codes_json,
                  skill_codes_json,enabled
                ) VALUES(%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s)
                ON DUPLICATE KEY UPDATE agent_code=VALUES(agent_code)
                """,
                (
                    definition.agent_code.value,
                    definition.name,
                    definition.description,
                    definition.agent_type,
                    definition.prompt_template,
                    json.dumps(definition.output_schema, ensure_ascii=False),
                    definition.runtime.model_dump_json(),
                    definition.llm_options.model_dump_json(),
                    json.dumps(definition.llm_codes),
                    json.dumps(definition.skill_codes),
                    definition.enabled,
                ),
            )

    async def list_agents(self) -> list[AgentDefinition]:
        rows = await self.database.fetch_all("SELECT * FROM agent_definition ORDER BY id")
        return [self._agent(row) for row in rows]

    async def get_agent(self, code: AgentCode | str) -> AgentDefinition:
        value = code.value if isinstance(code, AgentCode) else code
        row = await self.database.fetch_one(
            "SELECT * FROM agent_definition WHERE agent_code=%s",
            (value,),
        )
        if row is None:
            raise LookupError(f"未找到预制 Agent：{value}")
        return self._agent(row)

    async def save_agent(self, definition: AgentDefinition) -> AgentDefinition:
        await self.database.execute(
            """
            UPDATE agent_definition SET name=%s,description=%s,agent_type=%s,
              prompt_template=%s,output_schema_json=%s,runtime_json=%s,
              llm_options_json=%s,llm_codes_json=%s,skill_codes_json=%s,enabled=%s
            WHERE agent_code=%s
            """,
            (
                definition.name,
                definition.description,
                definition.agent_type,
                definition.prompt_template,
                json.dumps(definition.output_schema, ensure_ascii=False),
                definition.runtime.model_dump_json(),
                definition.llm_options.model_dump_json(),
                json.dumps(definition.llm_codes),
                json.dumps(definition.skill_codes),
                definition.enabled,
                definition.agent_code.value,
            ),
        )
        return await self.get_agent(definition.agent_code)

    async def list_llms(self) -> list[LlmBinding]:
        rows = await self.database.fetch_all("SELECT * FROM agent_llm_binding ORDER BY id")
        return [
            LlmBinding(
                code=row["code"],
                model=row["model"],
                api_base=row["api_base"],
                api_key_env=row["api_key_env"],
                temperature=float(row["temperature"]) if row["temperature"] is not None else None,
                max_tokens=row["max_tokens"],
                timeout_seconds=row["timeout_seconds"],
                enabled=bool(row["enabled"]),
            )
            for row in rows
        ]

    async def get_llm(self, codes: list[str]) -> LlmBinding:
        return (await self.get_llms(codes))[0]

    async def get_llms(self, codes: list[str]) -> list[LlmBinding]:
        available = {item.code: item for item in await self.list_llms() if item.enabled}
        selected: list[LlmBinding] = []
        for code in [*codes, "DEFAULT"]:
            binding = available.get(code)
            if binding is not None and binding not in selected:
                selected.append(binding)
        if not selected:
            raise LookupError("没有可用的 LLM 绑定")
        return selected

    async def save_llm(self, binding: LlmBinding) -> LlmBinding:
        await self.database.execute(
            """
            INSERT INTO agent_llm_binding(
              code,model,api_base,api_key_env,temperature,max_tokens,timeout_seconds,enabled
            ) VALUES(%s,%s,%s,%s,%s,%s,%s,%s)
            ON DUPLICATE KEY UPDATE model=VALUES(model),api_base=VALUES(api_base),
              api_key_env=VALUES(api_key_env),temperature=VALUES(temperature),
              max_tokens=VALUES(max_tokens),timeout_seconds=VALUES(timeout_seconds),enabled=VALUES(enabled)
            """,
            (
                binding.code,
                binding.model,
                binding.api_base,
                binding.api_key_env,
                binding.temperature,
                binding.max_tokens,
                binding.timeout_seconds,
                binding.enabled,
            ),
        )
        return next(item for item in await self.list_llms() if item.code == binding.code)

    async def list_safety_rules(self, include_disabled: bool = False) -> list[SafetyRule]:
        where = "" if include_disabled else " WHERE enabled=1"
        rows = await self.database.fetch_all(f"SELECT * FROM agent_safety_rule{where} ORDER BY id")
        return [
            SafetyRule(
                id=row["id"],
                rule_code=row["rule_code"],
                rule_type=row["rule_type"],
                direction=row["direction"],
                action=row["action"],
                pattern=row["pattern_text"],
                keywords=self._json(row["keywords_json"], []),
                combo_a=self._json(row["combo_a_json"], []),
                combo_b=self._json(row["combo_b_json"], []),
                enabled=bool(row["enabled"]),
            )
            for row in rows
        ]

    async def list_skills(self) -> list[dict]:
        rows = await self.database.fetch_all(
            "SELECT skill_code,name,description,instruction_text,tool_names_json,enabled "
            "FROM agent_skill_definition ORDER BY id"
        )
        for row in rows:
            row["tool_names"] = self._json(row.pop("tool_names_json"), [])
            row["enabled"] = bool(row["enabled"])
        return rows

    async def save_skill(self, skill: SkillDefinition) -> SkillDefinition:
        await self.database.execute(
            """
            INSERT INTO agent_skill_definition(
              skill_code,name,description,instruction_text,tool_names_json,enabled
            ) VALUES(%s,%s,%s,%s,%s,%s)
            ON DUPLICATE KEY UPDATE name=VALUES(name),description=VALUES(description),
              instruction_text=VALUES(instruction_text),
              tool_names_json=VALUES(tool_names_json),enabled=VALUES(enabled)
            """,
            (
                skill.skill_code,
                skill.name,
                skill.description,
                skill.instruction_text,
                json.dumps(skill.tool_names),
                skill.enabled,
            ),
        )
        row = next(
            item for item in await self.list_skills() if item["skill_code"] == skill.skill_code
        )
        return SkillDefinition.model_validate(row)

    async def save_safety_rule(self, rule: SafetyRule) -> SafetyRule:
        await self.database.execute(
            """
            INSERT INTO agent_safety_rule(
              rule_code,rule_type,direction,action,pattern_text,keywords_json,
              combo_a_json,combo_b_json,enabled
            ) VALUES(%s,%s,%s,%s,%s,%s,%s,%s,%s)
            ON DUPLICATE KEY UPDATE rule_type=VALUES(rule_type),direction=VALUES(direction),
              action=VALUES(action),pattern_text=VALUES(pattern_text),
              keywords_json=VALUES(keywords_json),combo_a_json=VALUES(combo_a_json),
              combo_b_json=VALUES(combo_b_json),enabled=VALUES(enabled)
            """,
            (
                rule.rule_code,
                rule.rule_type,
                rule.direction,
                rule.action,
                rule.pattern,
                json.dumps(rule.keywords, ensure_ascii=False),
                json.dumps(rule.combo_a, ensure_ascii=False),
                json.dumps(rule.combo_b, ensure_ascii=False),
                rule.enabled,
            ),
        )
        return next(
            item
            for item in await self.list_safety_rules(include_disabled=True)
            if item.rule_code == rule.rule_code
        )

    def _agent(self, row: dict) -> AgentDefinition:
        return AgentDefinition(
            agent_code=row["agent_code"],
            name=row["name"],
            description=row["description"],
            agent_type=row["agent_type"],
            prompt_template=row["prompt_template"],
            output_schema=self._json(row["output_schema_json"], {}),
            runtime=RuntimeConfig.model_validate(self._json(row["runtime_json"], {})),
            llm_options=LlmOptions.model_validate(self._json(row["llm_options_json"], {})),
            llm_codes=self._json(row["llm_codes_json"], []),
            skill_codes=self._json(row["skill_codes_json"], []),
            enabled=bool(row["enabled"]),
        )

    @staticmethod
    def _json(value: Any, fallback: Any) -> Any:
        if value is None:
            return fallback
        if isinstance(value, (dict, list)):
            return value
        return json.loads(value)


def default_agent_definitions() -> list[AgentDefinition]:
    shared = {
        "output_schema": {"type": "object", "additionalProperties": True},
        "runtime": RuntimeConfig(),
        "enabled": True,
    }
    return [
        AgentDefinition(
            agent_code=AgentCode.GLOBAL,
            name="全局 Agent",
            description="输入输出安全与三路线语义总指挥",
            agent_type="PLAN_AND_EXECUTE",
            prompt_template=(
                "你是 CarGo 管理后台全局总指挥。只能路由为 CHAT、POLICY_WORKFLOW、VEHICLE_RAG。"
                "不得执行权限写入。只返回 route 和 reason。用户输入：{message}"
            ),
            output_schema={
                "type": "object",
                "properties": {
                    "route": {"enum": ["CHAT", "POLICY_WORKFLOW", "VEHICLE_RAG"]},
                    "reason": {"type": "string"},
                },
                "required": ["route", "reason"],
                "additionalProperties": False,
            },
            llm_codes=["FAST", "DEFAULT"],
            skill_codes=["SAFE_CHAT"],
            runtime=shared["runtime"],
            enabled=True,
        ),
        AgentDefinition(
            agent_code=AgentCode.POLICY_TRANSLATOR,
            name="策略解析与翻译 Agent",
            description="把自然语言转换为结构化 RBAC/ABAC 草案",
            agent_type="PLAN_AND_EXECUTE",
            prompt_template=(
                "依据权限快照把用户需求翻译成结构化策略，只能使用目录中存在的资源和动作。"
                "输出 summary、rules、behaviorCandidates。需求：{message}\n快照：{context}"
            ),
            llm_codes=["REASONING", "DEFAULT"],
            skill_codes=["PERMISSION_CATALOG"],
            **shared,
        ),
        AgentDefinition(
            agent_code=AgentCode.CONFLICT_RISK,
            name="冲突与风控 Agent",
            description="检查越权、冲突、锁死和扩大授权风险",
            agent_type="REFLECTION",
            prompt_template="审查策略草案与当前策略的冲突和风险。草案：{message}\n上下文：{context}",
            llm_codes=["REASONING", "DEFAULT"],
            skill_codes=["PERMISSION_CATALOG"],
            **shared,
        ),
        AgentDefinition(
            agent_code=AgentCode.IMPACT_ANALYZER,
            name="影响范围推算 Agent",
            description="计算策略前后的权限变化和影响用户",
            agent_type="PLAN_AND_EXECUTE",
            prompt_template="比较策略前后权限，输出新增、撤销权限和受影响用户。草案：{message}\n上下文：{context}",
            llm_codes=["REASONING", "DEFAULT"],
            skill_codes=["PERMISSION_CATALOG"],
            **shared,
        ),
        AgentDefinition(
            agent_code=AgentCode.PERMISSION_EXECUTOR,
            name="权限执行 Agent",
            description="在沙箱中生成并执行可回滚行为清单",
            agent_type="PLAN_AND_EXECUTE",
            prompt_template="基于审查结果生成白名单行为列表，不得生成 SQL。输入：{message}\n上下文：{context}",
            output_schema={
                "type": "object",
                "properties": {
                    "behaviors": {
                        "type": "array",
                        "items": {
                            "type": "object",
                            "properties": {
                                "behavior_id": {"type": "string"},
                                "operation": {
                                    "enum": [
                                        "REPLACE_ROLE_PERMISSIONS",
                                        "SAVE_ABAC_PACKAGE",
                                        "DELETE_ABAC_PACKAGE",
                                    ]
                                },
                                "target": {"type": "object"},
                                "before": {},
                                "after": {},
                                "reason": {"type": "string"},
                            },
                            "required": ["behavior_id", "operation", "target", "reason"],
                        },
                    }
                },
                "required": ["behaviors"],
            },
            llm_codes=["REASONING", "DEFAULT"],
            skill_codes=["POLICY_SANDBOX"],
            runtime=shared["runtime"],
            enabled=True,
        ),
        AgentDefinition(
            agent_code=AgentCode.TEST_ROLLBACK,
            name="测试与回滚 Agent",
            description="验证权限接口并在失败时按行为日志逆序回滚",
            agent_type="REFLECTION",
            prompt_template="根据行为清单生成权限验证用例；任一失败必须触发完整逆序回滚。输入：{message}\n上下文：{context}",
            llm_codes=["REASONING", "DEFAULT"],
            skill_codes=["POLICY_SANDBOX"],
            **shared,
        ),
        AgentDefinition(
            agent_code=AgentCode.CHAT,
            name="普通 ChatAgent",
            description="管理后台通用问答，不修改业务数据",
            agent_type="REACT",
            prompt_template="你是 CarGo 管理后台助手。清晰回答，不调用写工具。用户：{message}\n记忆：{context}",
            llm_codes=["DEFAULT", "FAST"],
            skill_codes=["SAFE_CHAT"],
            **shared,
        ),
        AgentDefinition(
            agent_code=AgentCode.VEHICLE_RAG,
            name="汽车资料检索 Agent",
            description="基于汽车知识库回答并提供来源",
            agent_type="REACT",
            prompt_template="仅依据检索片段回答汽车问题；证据不足时明确说明。问题：{message}\n检索：{context}",
            llm_codes=["DEFAULT", "REASONING"],
            skill_codes=["VEHICLE_KNOWLEDGE"],
            **shared,
        ),
    ]
