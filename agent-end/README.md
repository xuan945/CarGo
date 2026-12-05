# CarGo Agent Service

本地启动 Java 与 Agent 时，请按 [本地配置指南](../docs/LOCAL-ENVIRONMENT.md) 注入相同的 JWT 签名密钥。

CarGo C 端 AI 服务。Python 只负责模型、检索、会话记忆和 Agent 编排；实时库存和预约等业务真相仍由 Java 微服务负责。

## 请求链路

```text
买家 JWT
  -> 输入安全检查
  -> 最近三轮原文 + 独立 Qdrant 长期记忆召回
  -> 问题 rewrite
  -> 语义路由
       |-- 普通聊天：无工具 ReAct
       |-- 汽车知识：ReAct + ES/Qdrant 混合 RAG + rerank（联网降级由开关控制）
       `-- 本站在售：plan-and-execute + MCP resource/tool + human-in-the-loop
  -> 输出安全检查
  -> 消息持久化与双向量化
  -> Langfuse trace
```

知识库使用父子切分：小 child 进入 ES 和 Qdrant 参与召回，最终把完整 parent 交给模型。知识库 collection 为 `cargo_vehicle_knowledge`，聊天记忆 collection 为 `cargo_chat_memory`，二者不可配置为同名。

联网降级默认关闭。只有同时设置 `CARGO_WEB_SEARCH_ENABLED=true` 与有效的
`TAVILY_API_KEY` 时，低质量本地召回才会请求外部搜索服务。

## 本地启动

```bash
cp .env.example .env
# 至少配置 DASHSCOPE_API_KEY、百炼 workspace URL，并让 JWT secret 与 Java 保持一致
python -m venv .venv
.venv/bin/pip install -e '.[dev]'
.venv/bin/uvicorn app.main:app --reload --port 8210
```

也可使用 `docker compose -f docker-compose.dev.yml up --build` 启动 Agent、Qdrant 和 Elasticsearch。容器模式下需要把各 Java URL 改为 `http://host.docker.internal:<port>`。

前端开发代理已将 `/api/v1/agent` 指向 `8210`。只有 `actorType=CUSTOMER` 的 JWT 可以使用会话接口；知识库上传、列表和删除只接受 allowlist 内的 `actorType=INTERNAL` 超级管理员。

## 关键接口

- `POST /api/v1/agent/sessions`：创建会话
- `GET /api/v1/agent/sessions`：当前用户的会话列表
- `POST /api/v1/agent/sessions/{id}/messages`：发送问题
- `POST /api/v1/agent/sessions/{id}/confirm`：恢复 LangGraph interrupt 并确认或取消写操作
- `POST /api/v1/agent/admin/rag/documents`：超级管理员上传知识文件
- `GET /api/v1/agent/admin/rag/documents`：超级管理员查看知识文件
- `DELETE /api/v1/agent/admin/rag/documents/{id}`：超级管理员删除知识文件和索引

## MCP 边界

`python -m app.mcp_server` 可启动自研 MCP server。`cargo://inventory/{type}` 是只读 resource；`contact_for_test_drive` 和 `contact_for_store_visit` 是写 tool。LangGraph 与 MCP transport 共用 `CargoMcpGateway`：写工具必须同时收到 `confirmed=true`，主流程还会先通过 LangGraph `interrupt()` 强制人工确认。

## Langfuse

同时设置 `LANGFUSE_PUBLIC_KEY`、`LANGFUSE_SECRET_KEY` 和 `LANGFUSE_BASE_URL` 后，LangGraph 每次运行会记录 user/session/trace metadata、节点耗时、模型调用和错误。未配置时仅关闭可观测回调，不影响主流程。
