from pathlib import Path

import pytest

from app.database import Database


def test_sessions_and_messages_are_isolated_by_user(tmp_path: Path):
    database = Database(tmp_path / "agent.db")
    session = database.create_session(101, "我的车")
    database.add_message(session.id, 101, "user", "想看新车")

    assert database.list_sessions(101)[0].id == session.id
    assert database.list_messages(session.id, 101)[0].content == "想看新车"
    with pytest.raises(LookupError):
        database.list_messages(session.id, 202)


def test_recent_messages_returns_three_complete_rounds(tmp_path: Path):
    database = Database(tmp_path / "agent.db")
    session = database.create_session(101)
    for index in range(4):
        database.add_message(session.id, 101, "user", f"q{index}")
        database.add_message(session.id, 101, "assistant", f"a{index}")

    recent = database.recent_messages(session.id, 101, rounds=3)

    assert [item["content"] for item in recent] == ["q1", "a1", "q2", "a2", "q3", "a3"]
