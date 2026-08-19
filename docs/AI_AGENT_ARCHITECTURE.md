# CarGo AI Agent 架构与运维

## 边界

AI Agent 仅在管理后台开放。浏览器使用 CarGo 后台 access token 访问 Python
Agent 服务；Python 不连接权限业务表，仅通过受信 HTTP 内调访问 Java
Permission Service。MCP 和 A2A 端点必须携带内部服务令牌。

## 中心化工作流

```mermaid
flowchart LR
    I["输入安全护栏"] --> G["全局 Agent 语义路由"]
    G --> C["普通 ChatAgent"]
    G --> R["汽车资料 RAG Agent"]
    G --> T["策略解析与翻译"]
    T --> K["冲突与风控"]
    T --> A["影响范围推算"]
    K --> E["权限执行 Agent"]
    A --> E
    E --> S["Java 无副作模拟"]
    S --> H["人工确认 / LangGraph interrupt"]
    H --> X["Java 事务执行 + 行为日志"]
    X --> V["测试与回滚 Agent"]
    V -->|"失败"| B["逆序回滚"]
    C --> O["输出安全护栏"]
    R --> O
    V --> O
    B --> O
```

LangGraph 以 `run_id` 作为 checkpoint `thread_id`。人工确认使用 interrupt/Command
resume；用户中断时保留最近 checkpoint，继续后从检查点恢复。Java 侧以
`run_id + behavior_id` 保证写操作幂等。

## 配置模型

系统只有 8 个预制 Agent，不提供新增 Agent API。每个 Agent 可配置：

- ReAct、PlanAndExecute 或 Reflection 运行类型
- Prompt、JSON Schema 输出、Skill 绑定
- 多个 LiteLLM 绑定与故障转移顺序
- Agent 级 Temperature、MaxTokens、单次 LLM 超时覆盖
- 工作流超时、重试、最大并发和兜底回复

## RAG 与记忆

上传请求内一次性完成文本提取、分块、embedding 和入库，不产生分离的
预处理或索引任务。检索先重写 query，再执行稠密向量与词法混合召回，
最后由模型 rerank。每轮用户和 Agent 消息均保存 embedding，会话达到阈值后
同时生成摘要；后续对话使用近期消息、向量相关消息和摘要。

## 部署顺序

1. 应用 `V28__ai_agent_management.sql`。
2. 重启 Permission Service，使 Casbin 加载 `ai_agent` 资源动作。
3. 启动 Python Agent Service，服务会幂等初始化 Agent 表。
4. 启动前端，开发代理将 `/api/v1/agent` 转发到 `127.0.0.1:8110`。

生产环境必须替换 JWT secret、内部令牌、LLM API Key 和基础设施密码，
并且不应将 MCP/A2A 端点暴露到公网。
