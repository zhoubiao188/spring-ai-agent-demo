# CloudShip AI Agent

[![CI](https://github.com/zhoubiao188/spring-ai-agent-demo/actions/workflows/ci.yml/badge.svg)](https://github.com/zhoubiao188/spring-ai-agent-demo/actions/workflows/ci.yml)

一个可以直接跑起来的全栈 AI Agent 实战项目：**Spring Boot 3 + Spring AI 1.0 + Spring Cloud Gateway + Vue 3**。

以「云舟商城售后客服」为业务场景，演示一个真正会调用后端工具的 Agent：查询订单、追踪物流、检索售后知识库、创建退款工单，并通过 SSE 把回答流式推送到前端。

![CloudShip AI Agent 界面](docs/screenshot.png)

## 功能特性

- **Tool Calling**：基于 Spring AI `@Tool` 注解，把订单、物流、知识库能力暴露给模型，由模型自主决定何时调用。
- **SSE 流式对话**：后端 `Flux<ServerSentEvent>` + 前端 `fetch` 流式解析，逐字输出，支持中途停止。
- **多轮会话记忆**：按 `conversationId` 保存最近 8 轮问答，进程内实现，零外部依赖。
- **Spring Cloud Gateway**：统一入口、CORS、请求日志、SSE 透传。
- **轻量知识库检索**：中文 bigram 召回售后 FAQ，后续可平滑替换为 VectorStore + Embedding。
- **DEMO 模式**：没有大模型 API Key 也能启动，本地脚本模拟流式输出，方便先跑通链路。
- **完整前端体验**：Vue 3 + Vite + TypeScript，Markdown 渲染、DOMPurify 防 XSS、多会话、移动端适配。

## 架构

```mermaid
flowchart LR
    U[Vue 3 前端] -->|POST /api/chat/stream| G[Spring Cloud Gateway :8080]
    G -->|/api/**| A[Agent Service :8081]
    A --> C[ChatClient]
    C --> L[Qwen / OpenAI 兼容模型]
    C --> T[Tools: 订单 / 物流 / 知识库 / 退款工单]
    A --> M[(会话记忆)]
    A -->|SSE| G
    G -->|SSE| U
```

请求链路：

1. 前端把 `message` 和 `conversationId` POST 到网关。
2. 网关把请求转发给 `agent-service`，并处理 CORS。
3. `AgentChatService` 读取历史消息，拼接系统提示词，调用 `ChatClient`。
4. 模型判断是否需要调用工具；Spring AI 自动执行工具并把结果回传给模型。
5. 最终回答以 `meta` / `delta` / `done` / `error` 四类 SSE 事件流式返回。
6. 成功结束后写入会话记忆，供下一轮使用。

## 技术栈

| 层次 | 技术 |
| --- | --- |
| 后端 | Java 17、Spring Boot 3.4.5、Spring WebFlux |
| AI | Spring AI 1.0.0、OpenAI 兼容协议、Qwen（DashScope） |
| 网关 | Spring Cloud 2024.0.1、Spring Cloud Gateway |
| 前端 | Vue 3.5、Vite 6、TypeScript、marked、DOMPurify |
| 测试 | JUnit 5、AssertJ、Reactor Test |

## 项目结构

```text
spring-ai-agent-demo/
├── backend/
│   ├── pom.xml                     # Maven 父工程与版本管理
│   ├── agent-service/              # AI Agent 核心服务
│   │   ├── src/main/java/com/cloudship/agent/
│   │   │   ├── config/             # ChatClient 与系统提示词
│   │   │   ├── controller/         # SSE / 非流式 / 历史接口
│   │   │   ├── dto/                # ChatEvent、ChatRequest 等
│   │   │   ├── service/            # 对话编排、会话记忆、DEMO 模式
│   │   │   └── tools/              # 订单、物流、知识库工具
│   │   └── src/main/resources/
│   │       ├── application.yml
│   │       └── knowledge/faq.md
│   └── gateway/                    # Spring Cloud Gateway
├── frontend/
│   ├── src/
│   │   ├── api/chat.ts             # POST SSE 解析器
│   │   ├── components/             # 消息气泡与 Markdown 渲染
│   │   ├── App.vue                 # 会话、输入框、流式状态
│   │   └── style.css
│   └── vite.config.ts              # /api 代理到网关
└── docs/
    ├── screenshot.png
    └── csdn-article-day1.md        # 配套文章
```

## 快速开始

### 环境要求

- JDK 17+
- Maven 3.8+
- Node.js 18+
- 一个大模型 API Key（可选，没有 Key 可以先用 DEMO 模式）

### 1. 克隆项目

```bash
git clone https://github.com/zhoubiao188/spring-ai-agent-demo.git
cd spring-ai-agent-demo
```

### 2. 启动后端

先启动 `agent-service`（终端 1）：

```bash
cd backend

# 方式 A：DEMO 模式，不需要 API Key
DEMO_MODE=true mvn -pl agent-service spring-boot:run

# 方式 B：真实模型模式
export AI_API_KEY=sk-你的DashScopeKey
export AI_BASE_URL=https://dashscope.aliyuncs.com/compatible-mode
export AI_MODEL=qwen-plus
mvn -pl agent-service spring-boot:run
```

再启动网关（终端 2）：

```bash
cd backend
mvn -pl gateway spring-boot:run
```

健康检查：

```bash
curl http://localhost:8080/actuator/health
curl http://localhost:8080/api/chat/health
```

### 3. 启动前端

```bash
cd frontend
npm install
npm run dev
```

打开 <http://localhost:5173>。

> 前端通过 Vite 把 `/api` 代理到 `http://localhost:8080`，所以不需要额外配置跨域。
> 网关同时放行了 `http://localhost:5173` 和 `http://127.0.0.1:5173` 两种本地地址。

### 4. 一键构建

```bash
# 后端
cd backend && mvn -DskipTests package

# 前端
cd frontend && npm run build
```

## 配置说明

| 环境变量 | 默认值 | 说明 |
| --- | --- | --- |
| `AI_BASE_URL` | `https://dashscope.aliyuncs.com/compatible-mode` | OpenAI 兼容接口地址 |
| `AI_API_KEY` | `sk-demo-key` | 模型 API Key，未配置时真实调用会返回鉴权错误 |
| `AI_MODEL` | `qwen-plus` | 模型名称 |
| `DEMO_MODE` | `false` | `true` 时使用本地模拟回复，不调用模型 |
| `AGENT_SERVICE_URI` | `http://localhost:8081` | 网关转发目标 |
| `FRONTEND_ORIGIN` | `http://localhost:5173` | 生产环境前端地址（CORS） |

换成 OpenAI、DeepSeek 等其他兼容服务，只需要改 `AI_BASE_URL`、`AI_API_KEY`、`AI_MODEL`。

## API

### 流式对话

```bash
curl -N -X POST http://localhost:8080/api/chat/stream \
  -H 'Content-Type: application/json' \
  -H 'Accept: text/event-stream' \
  -d '{"message":"帮我查一下订单 SO20261203001 的状态","conversationId":"demo-1"}'
```

返回：

```text
event:meta
data:{"type":"meta","content":null,"conversationId":"demo-1","message":null}

event:delta
data:{"type":"delta","content":"已为你查到订单","conversationId":null,"message":null}

event:done
data:{"type":"done","content":null,"conversationId":null,"message":null}
```

### 非流式对话

```bash
curl -X POST http://localhost:8080/api/chat \
  -H 'Content-Type: application/json' \
  -d '{"message":"七天无理由退货的规则是什么？","conversationId":"demo-2"}'
```

### 会话历史

```bash
curl http://localhost:8080/api/chat/history/demo-1
curl -X DELETE http://localhost:8080/api/chat/history/demo-1
```

### 演示订单

| 订单号 | 状态 | 商品 |
| --- | --- | --- |
| `SO20261203001` | 已签收 | CloudShip 智能降噪耳机 Pro |
| `SO20261202007` | 运输中 | CloudShip 机械键盘 K87 |
| `SO20261128012` | 已完成 | CloudShip 27 英寸 4K 显示器 |

## 关键设计

### 1. 用 Tool 而不是把所有逻辑塞进 Prompt

`OrderTools` 和 `KnowledgeTools` 通过 `@Tool` 暴露能力，模型只负责决策与表达，真实数据由 Java 代码返回。工具失败时返回 `ToolResult.fail(...)` 而不是抛异常，让模型可以自然地兜底。

### 2. 流式响应下保存记忆

`Flux<String>` 的增量内容会同时写入 `StringBuilder`，在 `doOnComplete` 中落库；如果中途出错则不保存半截回答，避免污染下一轮上下文。

### 3. 网关只做该做的事

网关负责统一入口、CORS、请求 ID 和耗时日志，不参与 AI 业务。SSE 场景下要关闭代理缓冲，`agent-service` 会返回：

```text
Cache-Control: no-cache, no-transform
X-Accel-Buffering: no
```

### 4. 前端手动解析 SSE

`EventSource` 只支持 GET，无法携带 JSON 请求体，所以用 `fetch` + `ReadableStream` 手写解析器，同时支持 `AbortController` 停止生成。

## 测试

```bash
cd backend
mvn test
```

当前覆盖：

- 会话记忆的容量、隔离与清理
- 知识库检索命中与兜底
- 订单查询、运输中退款拦截、退款工单幂等
- DEMO 模式流式事件与记忆写入

## 常见问题

**Q：启动时报 401 / Unauthorized？**

检查 `AI_API_KEY` 是否有效，以及 `AI_BASE_URL` 是否包含正确的兼容模式路径。也可以先用 `DEMO_MODE=true` 排除模型配置问题。

**Q：前端一直显示“正在思考”？**

先看网关日志是否有 `POST /api/chat/stream -> 200`。如果没有请求，检查 Vite 代理和网关是否启动；如果有请求但无内容，检查是否有反向代理开启了压缩或缓冲。

**Q：CORS 报错？**

本地同时使用 `localhost` 和 `127.0.0.1` 时，`Origin` 是不同的。网关默认已放行这两个地址，生产环境请设置 `FRONTEND_ORIGIN`。

**Q：可以用 Java 21 吗？**

可以，项目以 Java 17 为编译目标，使用 Java 21 运行没有问题。

## Roadmap

- [ ] 用 pgvector / Milvus 替换关键词检索，接入真正的 RAG
- [ ] 接入 MCP，把工具从进程内扩展到独立服务
- [ ] 增加人工审核节点与工具调用审批
- [ ] 增加 Token 计量、链路追踪与评测集
- [ ] 提供 Docker Compose 一键部署

## 配套文章

CSDN 实战文章：[Spring AI 1.0 实战：Spring Boot 3 + Spring Cloud Gateway + Vue 3 打造会调用工具的 AI Agent（附完整源码）](https://blog.csdn.net/qwe86314/article/details/171802994)

## License

[MIT](LICENSE)
