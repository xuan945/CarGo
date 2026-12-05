import pytest

from app.config import Settings
from app.providers import WebSearchProvider
from app.rag import parent_child_split


def test_parent_child_split_keeps_parent_context_and_stable_ids():
    text = "第一段介绍车辆。" * 80 + "\n\n" + "第二段介绍动力。" * 80

    first = parent_child_split(
        "doc-1", "cars.md", text, parent_size=300, child_size=100, overlap=20
    )
    second = parent_child_split(
        "doc-1", "cars.md", text, parent_size=300, child_size=100, overlap=20
    )

    assert len(first) > 2
    assert [item.child_id for item in first] == [item.child_id for item in second]
    assert all(item.text in item.parent_text for item in first)
    assert len({item.parent_id for item in first}) < len(first)


@pytest.mark.asyncio
async def test_web_search_kill_switch_wins_even_when_api_key_exists():
    provider = WebSearchProvider(
        Settings(cargo_web_search_enabled=False, tavily_api_key="configured-but-unused")
    )

    assert await provider.search("不会发出外部请求") == []
