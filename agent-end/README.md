# CarGo Agent Service

管理后台专用的 Python Agent 服务。服务使用 LangGraph 组织中心化多 Agent 工作流，
通过受信 HTTP 接口调用 Java 权限中心，不允许模型直接连接或修改权限数据库。

核心能力：

- 固定预制 Agent，可配置 LLM、Prompt、Skill、运行类型、JSON Schema 和运行参数
- 输入/输出安全护栏，支持 KEYWORD、COMBO、REGEX
- 权限策略翻译、风险与影响并行分析、沙箱模拟、人工确认、执行、验证和自动回滚
- 文档预处理与向量索引一次完成，查询重写、混合召回和 rerank
- 会话摘要与逐轮消息 embedding 记忆
- LangGraph checkpoint、打断、继续和取消
- MCP Streamable HTTP 无状态服务，协议版本 2025-06-18
- A2A 1.0 Agent Card 与 JSON-RPC 接口

服务启动时会幂等初始化 `resources/schema.sql`。Java 权限中心需先应用
`cargo-permission-service/src/main/resources/migration/V28__ai_agent_management.sql`。

项目统一使用名为 `cargo` 的 Conda 环境。首次安装或依赖更新：

```bash
conda activate cargo
cd agent-end
python -m pip install -e '.[dev]'
```

开发启动：

```bash
conda activate cargo
cd agent-end
python -m uvicorn app.main:app --host 127.0.0.1 --port 8110
```

HTTP 端口与边界：

- `/api/v1/agent/**`：管理后台 JWT + `ai_agent` RBAC
- `/mcp`：MCP Streamable HTTP 无状态服务，必须携带 `X-Internal-Token`
- `/a2a/jsonrpc/`：A2A 1.0 JSON-RPC，必须携带 `X-Internal-Token`
- `/.well-known/agent-card.json`：A2A Agent Card，同样只对受信内部调用方开放

权限策略路线不允许模型生成 SQL。Python 只能向 Java 提交白名单行为，
Java 使用实时 before 快照生成逆操作，人工确认后才会执行。
