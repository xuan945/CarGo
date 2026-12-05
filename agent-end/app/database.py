"""SQLite control-plane storage for sessions, messages and RAG document metadata."""

import json
import sqlite3
import threading
import uuid
from datetime import UTC, datetime
from pathlib import Path
from typing import Any

from app.models import DocumentResponse, MessageResponse, SessionResponse


def utc_now() -> str:
    return datetime.now(UTC).isoformat()


class Database:
    """Small synchronous repository; model/vector I/O remains outside this layer."""

    def __init__(self, path: Path):
        self.path = path
        self.path.parent.mkdir(parents=True, exist_ok=True)
        self._lock = threading.RLock()
        self._connection = sqlite3.connect(path, check_same_thread=False)
        self._connection.row_factory = sqlite3.Row
        self._initialize()

    def _initialize(self) -> None:
        with self._lock, self._connection:
            self._connection.executescript(
                """
                PRAGMA journal_mode=WAL;
                CREATE TABLE IF NOT EXISTS chat_session (
                    id TEXT PRIMARY KEY,
                    user_id INTEGER NOT NULL,
                    title TEXT NOT NULL,
                    created_at TEXT NOT NULL,
                    updated_at TEXT NOT NULL,
                    archived INTEGER NOT NULL DEFAULT 0
                );
                CREATE INDEX IF NOT EXISTS idx_session_user_updated
                    ON chat_session(user_id, archived, updated_at DESC);

                CREATE TABLE IF NOT EXISTS chat_message (
                    id TEXT PRIMARY KEY,
                    session_id TEXT NOT NULL,
                    user_id INTEGER NOT NULL,
                    role TEXT NOT NULL,
                    content TEXT NOT NULL,
                    metadata_json TEXT NOT NULL DEFAULT '{}',
                    created_at TEXT NOT NULL,
                    FOREIGN KEY(session_id) REFERENCES chat_session(id)
                );
                CREATE INDEX IF NOT EXISTS idx_message_session_created
                    ON chat_message(session_id, created_at);

                CREATE TABLE IF NOT EXISTS rag_document (
                    id TEXT PRIMARY KEY,
                    filename TEXT NOT NULL,
                    content_type TEXT NOT NULL,
                    status TEXT NOT NULL,
                    chunk_count INTEGER NOT NULL DEFAULT 0,
                    error_message TEXT NOT NULL DEFAULT '',
                    created_by INTEGER NOT NULL,
                    created_at TEXT NOT NULL,
                    updated_at TEXT NOT NULL
                );
                """
            )

    def create_session(self, user_id: int, title: str = "新对话") -> SessionResponse:
        session_id = str(uuid.uuid4())
        now = utc_now()
        with self._lock, self._connection:
            self._connection.execute(
                "INSERT INTO chat_session(id,user_id,title,created_at,updated_at) VALUES(?,?,?,?,?)",
                (session_id, user_id, title.strip() or "新对话", now, now),
            )
        return SessionResponse(
            id=session_id,
            title=title.strip() or "新对话",
            created_at=now,
            updated_at=now,
        )

    def list_sessions(self, user_id: int) -> list[SessionResponse]:
        rows = self._connection.execute(
            """SELECT id,title,created_at,updated_at FROM chat_session
               WHERE user_id=? AND archived=0 ORDER BY updated_at DESC""",
            (user_id,),
        ).fetchall()
        return [SessionResponse(**dict(row)) for row in rows]

    def require_session(self, session_id: str, user_id: int) -> sqlite3.Row:
        row = self._connection.execute(
            "SELECT * FROM chat_session WHERE id=? AND user_id=? AND archived=0",
            (session_id, user_id),
        ).fetchone()
        if row is None:
            raise LookupError("session not found")
        return row

    def archive_session(self, session_id: str, user_id: int) -> None:
        self.require_session(session_id, user_id)
        with self._lock, self._connection:
            self._connection.execute(
                "UPDATE chat_session SET archived=1,updated_at=? WHERE id=? AND user_id=?",
                (utc_now(), session_id, user_id),
            )

    def add_message(
        self,
        session_id: str,
        user_id: int,
        role: str,
        content: str,
        metadata: dict[str, Any] | None = None,
    ) -> MessageResponse:
        self.require_session(session_id, user_id)
        message_id = str(uuid.uuid4())
        now = utc_now()
        with self._lock, self._connection:
            self._connection.execute(
                """INSERT INTO chat_message(
                       id,session_id,user_id,role,content,metadata_json,created_at
                   ) VALUES(?,?,?,?,?,?,?)""",
                (message_id, session_id, user_id, role, content, json.dumps(metadata or {}), now),
            )
            self._connection.execute(
                "UPDATE chat_session SET updated_at=? WHERE id=?",
                (now, session_id),
            )
            message_count = self._connection.execute(
                "SELECT COUNT(*) FROM chat_message WHERE session_id=?", (session_id,)
            ).fetchone()[0]
            if role == "user" and message_count <= 2:
                title = content.strip().replace("\n", " ")[:36] or "新对话"
                self._connection.execute(
                    "UPDATE chat_session SET title=? WHERE id=?", (title, session_id)
                )
        return MessageResponse(
            id=message_id,
            role=role,
            content=content,
            metadata=metadata or {},
            created_at=now,
        )

    def list_messages(self, session_id: str, user_id: int) -> list[MessageResponse]:
        self.require_session(session_id, user_id)
        rows = self._connection.execute(
            """SELECT id,role,content,metadata_json,created_at FROM chat_message
               WHERE session_id=? ORDER BY created_at""",
            (session_id,),
        ).fetchall()
        return [
            MessageResponse(
                id=row["id"],
                role=row["role"],
                content=row["content"],
                metadata=json.loads(row["metadata_json"]),
                created_at=row["created_at"],
            )
            for row in rows
        ]

    def recent_messages(self, session_id: str, user_id: int, rounds: int = 3) -> list[dict]:
        self.require_session(session_id, user_id)
        rows = self._connection.execute(
            """SELECT role,content FROM chat_message WHERE session_id=?
               ORDER BY created_at DESC LIMIT ?""",
            (session_id, rounds * 2),
        ).fetchall()
        return [dict(row) for row in reversed(rows)]

    def create_document(self, filename: str, content_type: str, created_by: int) -> str:
        document_id = str(uuid.uuid4())
        now = utc_now()
        with self._lock, self._connection:
            self._connection.execute(
                """INSERT INTO rag_document(
                       id,filename,content_type,status,created_by,created_at,updated_at
                   ) VALUES(?,?,?,'PROCESSING',?,?,?)""",
                (document_id, filename, content_type, created_by, now, now),
            )
        return document_id

    def finish_document(self, document_id: str, chunk_count: int) -> None:
        with self._lock, self._connection:
            self._connection.execute(
                """UPDATE rag_document SET status='ACTIVE',chunk_count=?,updated_at=? WHERE id=?""",
                (chunk_count, utc_now(), document_id),
            )

    def fail_document(self, document_id: str, error_message: str) -> None:
        with self._lock, self._connection:
            self._connection.execute(
                """UPDATE rag_document SET status='FAILED',error_message=?,updated_at=? WHERE id=?""",
                (error_message[:1000], utc_now(), document_id),
            )

    def list_documents(self) -> list[DocumentResponse]:
        rows = self._connection.execute(
            """SELECT id,filename,status,chunk_count,created_at FROM rag_document
               ORDER BY created_at DESC"""
        ).fetchall()
        return [DocumentResponse(**dict(row)) for row in rows]

    def delete_document(self, document_id: str) -> None:
        with self._lock, self._connection:
            cursor = self._connection.execute("DELETE FROM rag_document WHERE id=?", (document_id,))
            if cursor.rowcount == 0:
                raise LookupError("document not found")
