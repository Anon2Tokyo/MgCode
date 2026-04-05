# mygo-code 架构设计文档

> Java 重写 cc-mini 核心模块的架构设计

---

## 1. 项目概述

将 [cc-mini](https://github.com/soyo-github/cc-mini)（Python AI Agent CLI）的核心模块用 Java 17+ 重写。
目标是一个可交互的终端 AI Agent，支持工具调用、会话持久化、流式输出。

---

## 2. 技术栈

| 层次 | 技术 | 用途 |
|------|------|------|
| 语言 | Java 17+ | 主语言 |
| 构建 | Maven | 依赖管理、打包 |
| AI 框架 | LangChain4j（低层） | HTTP 客户端、SSE 流式解析、消息类型 |
| CLI 入口 | Picocli | 程序启动参数（--model、--resume 等） |
| 终端 UI | JLine 3 | 交互式 REPL、行编辑、历史记录 |
| 配置 | YAML + Jackson | 配置文件解析 |
| JSON | Jackson Databind | 会话 JSONL、工具结果序列化 |
| 工具链 | Lombok | 减少样板代码 |

> **LangChain4j 使用原则**：只用底层（`StreamingChatLanguageModel`、消息类型、`ToolExecutionRequest`），
> 不使用 `AiServices`、`@Tool` 注解、Memory 模块等高层封装。

---

## 3. 核心架构原则

### 3.1 AgentLoop 设计哲学

```
新能力叠加在循环外部，不改动循环内部。
模型负责推理，外部系统负责状态和边界。
```

**AgentLoop 是一个稳定的最小实现**，从第一天写完基本不需要修改。
新能力通过以下三种方式接入，均不触碰 Loop：

1. **扩展工具集和 Handler** → 注册新 Tool 即可
2. **调整系统提示结构** → 修改 SystemPromptBuilder
3. **状态外化到文件/数据库** → 修改 ConversationContext 的加载/保存逻辑

### 3.2 Loop 结构

```
用户输入
    ↓
ConversationContext.addMessage(UserMessage)
    ↓
┌─────────────── AgentLoop.run(ctx, listener) ───────────────┐
│                                                             │
│   while (true) {                                           │
│       1. LLMClient.stream(ctx.messages)                    │
│              → onToken(token) → 终端实时渲染                │
│       2. ctx.messages.add(AiMessage)                       │
│       3. if (no toolCalls) break                           │
│       4. for each toolCall:                                │
│              PermissionChecker.check()                     │
│              ToolRegistry.execute()                        │
│              onToolCall / onToolResult → 终端显示           │
│              ctx.messages.add(ToolResult)                  │
│       5. continue                                          │
│   }                                                        │
└─────────────────────────────────────────────────────────────┘
```

### 3.3 事件系统

AgentLoop 通过回调接口（方案 A）向外发送事件，终端渲染与循环逻辑完全解耦：

```java
interface AgentEventListener {
    void onToken(String token);
    void onToolCall(String name, String input);
    void onToolResult(String name, String result);
    void onError(String message);
}
```

### 3.4 ConversationContext

所有状态集中在 Context 中，Loop 本身无状态：

```java
class ConversationContext {
    List<ChatMessage> messages;   // 消息历史（唯一核心状态）
    AppConfig config;             // 配置
    SessionMeta session;          // 会话元数据
    String systemPrompt;          // 当前系统提示
    CostTracker costTracker;      // Token 统计
}
```

---

## 4. 模块划分

```
src/main/java/com/anon/mygocode/
├── cli/                    P0  Picocli 入口 + 启动参数解析
├── config/                 P0  AppConfig + ConfigLoader (YAML/env/CLI 三层)
├── llm/                    P0  LangChain4j 封装 + 模型注册表
├── engine/                 P0  AgentLoop + ConversationContext + EventListener
├── tools/                  P0  Tool 接口 + 6 个内置工具
├── permissions/            P0  PermissionChecker（只读自动允许/提示确认）
├── session/                P0  JSONL 会话持久化 + SessionMeta
├── terminal/               P0  JLine REPL + ANSI 渲染 + Spinner
├── context/                P1  SystemPromptBuilder（分段式系统提示）
├── compact/                P1  上下文压缩（接近 token 上限时触发）
├── commands/               P1  斜杠命令处理器（/help /commit /review）
├── skills/                 P1  Skill 加载 + 执行（SKILL.md 格式）
├── memory/                 P1  KAIROS 跨会话内存（MEMORY.md）
└── cost/                   P2  Token 成本追踪
```

> **跳过模块**：`sandbox`（Bubblewrap 仅 Linux）、`buddy`（宠物伴侣系统）

---

## 5. 模块详细设计

### 5.1 config 模块

对应 cc-mini `config.py`，三层优先级加载：

```
CLI 参数 (最高) > 环境变量 > YAML 文件 (最低)
```

```java
@Data @Builder
class AppConfig {
    String provider;        // "anthropic" | "openai"
    String apiKey;
    String baseUrl;
    String model;           // 已解析的完整模型名
    int maxTokens;
    Path memoryDir;         // ~/.mygocode/memory/
    Path sessionDir;        // ~/.mygocode/sessions/
}
```

配置文件位置：
- 全局：`~/.config/mygocode/config.yaml`
- 项目：`.mygocode.yaml`

模型别名（同 cc-mini）：
- `sonnet` → `claude-sonnet-4-6`
- `opus` → `claude-opus-4-6`
- `haiku` → `claude-haiku-4-5-20251001`

---

### 5.2 llm 模块

对应 cc-mini `llm.py`，封装 LangChain4j 底层 API：

```java
interface LLMClient {
    // 流式调用，token 通过 onToken 回调实时输出
    AiMessage streamGenerate(
        List<ChatMessage> messages,
        List<ToolSpecification> tools,
        Consumer<String> onToken
    );
}
```

实现：
- `AnthropicLLMClient` — 基于 `AnthropicStreamingChatModel`
- `OpenAILLMClient` — 基于 `OpenAiStreamingChatModel`

---

### 5.3 engine 模块（核心）

对应 cc-mini `engine.py`，包含三个类：

**AgentLoop**（无状态，核心循环）：
```java
class AgentLoop {
    void run(ConversationContext ctx, AgentEventListener listener);
    void abort(); // Ctrl+C 中断
}
```

**ConversationContext**（所有状态）：
```java
class ConversationContext {
    void addMessage(ChatMessage msg);
    List<ChatMessage> getMessages();
    void reset(); // 清空历史
}
```

**AgentEventListener**（事件回调）：
```java
interface AgentEventListener {
    void onToken(String token);
    void onToolCall(String name, String input);
    void onToolExecuting(String name, String activity);
    void onToolResult(String name, String result, boolean success);
    void onError(String message);
}
```

---

### 5.4 tools 模块

对应 cc-mini `tools/*.py`，6 个内置工具：

```java
interface Tool {
    String getName();
    String getDescription();
    Map<String, Object> getInputSchema();  // JSON Schema
    ToolResult execute(Map<String, Object> inputs);
    boolean isReadOnly();
    String getActivityDescription(Map<String, Object> inputs); // 显示用
}
```

| 工具 | 只读 | 功能 |
|------|------|------|
| `ReadTool` | ✅ | 读取文件（支持行范围） |
| `GlobTool` | ✅ | 文件模式匹配 |
| `GrepTool` | ✅ | 内容搜索（优先 ripgrep） |
| `EditTool` | ❌ | 精确字符串替换 |
| `WriteTool` | ❌ | 创建/覆盖文件 |
| `BashTool` | ❌ | 执行 shell 命令（timeout 120s） |

**ToolRegistry**：工具注册表，按名称查找并执行。

---

### 5.5 permissions 模块

对应 cc-mini `permissions.py`：

```
只读工具 → 自动允许
非只读工具 → 询问用户 (y/n/a)
  y = 本次允许
  n = 拒绝
  a = 始终允许此工具（记入 alwaysAllow 列表）
```

---

### 5.6 session 模块

对应 cc-mini `session.py`，JSONL 格式持久化：

```
~/.mygocode/sessions/{sanitized_cwd}/
    {session_id}.jsonl      # 每行一条消息（JSON）
    {session_id}.meta.json  # 元数据
```

```java
@Data
class SessionMeta {
    String sessionId;
    String title;        // 自动从第一条用户消息生成
    String cwd;
    String model;
    Instant createdAt;
    Instant updatedAt;
    int messageCount;
}
```

---

### 5.7 terminal 模块

对应 cc-mini `main.py` 的 REPL 部分：

- **Repl**：JLine 3 主循环，读取用户输入，分发到 AgentLoop 或斜杠命令
- **AnsiRenderer**：流式 token 渲染（累积 + 实时刷新）
- **SpinnerManager**：等待 API 响应时的进度指示

```
终端渲染流程：
  onToken(token) → 追加到缓冲区 → 刷新显示
  onToolCall → 打印 "⚙ 调用工具: xxx"
  onToolResult → 打印结果摘要（成功/失败）
```

---

### 5.8 context 模块（P1）

对应 cc-mini `context.py`，分段式系统提示构建：

```
SystemPromptBuilder.build()
  ├── 角色描述段
  ├── 工具权限段
  ├── 任务指导段
  ├── 动态环境段（工作目录、日期）
  ├── Git 状态段（当前分支、recent commits）
  └── 可选：Skills 段 / Memory 段
```

---

### 5.9 compact 模块（P1）

对应 cc-mini `compact.py`，接近 token 上限时自动压缩：

```
触发条件：messages token 数 > COMPACT_THRESHOLD（100k）
压缩策略：
  - 保留最近 6 条消息
  - 将早期消息替换为 LLM 生成的摘要
  - 摘要包含：主要请求、技术要点、文件变更、错误修复、当前进度
```

---

### 5.10 memory 模块（P1）

对应 cc-mini `memory.py`，KAIROS 跨会话内存：

```
~/.mygocode/memory/
    MEMORY.md                    # 内存索引（≤10k 字符）
    logs/YYYY/MM/YYYY-MM-DD.md   # 每日日志
```

"梦想整合"（Dream Consolidation）：
- 定时触发（默认 24h 间隔，至少 5 个会话后）
- 调用 LLM 总结最近日志 → 更新 MEMORY.md

---

## 6. 实现顺序

按模块依赖关系，从底层到顶层：

```
阶段 1（基础）：pom.xml → config → llm → engine → tools
阶段 2（交互）：permissions → session → terminal
阶段 3（增强）：context → compact → commands → skills → memory
阶段 4（可选）：cost
```

每完成一个模块：写单元测试 → `mvn test` 通过 → git commit（Conventional Commits 规范）

---

## 7. 目录结构（完整）

```
mygo-code/
├── pom.xml
├── architecture.md              ← 本文件
├── src/
│   ├── main/
│   │   ├── java/com/anon/mygocode/
│   │   │   ├── Main.java                    # Picocli 入口
│   │   │   ├── cli/
│   │   │   │   └── CliOptions.java
│   │   │   ├── config/
│   │   │   │   ├── AppConfig.java
│   │   │   │   └── ConfigLoader.java
│   │   │   ├── llm/
│   │   │   │   ├── LLMClient.java
│   │   │   │   ├── AnthropicLLMClient.java
│   │   │   │   └── ModelRegistry.java
│   │   │   ├── engine/
│   │   │   │   ├── AgentLoop.java
│   │   │   │   ├── AgentEventListener.java
│   │   │   │   └── ConversationContext.java
│   │   │   ├── tools/
│   │   │   │   ├── Tool.java
│   │   │   │   ├── ToolResult.java
│   │   │   │   ├── ToolRegistry.java
│   │   │   │   ├── ReadTool.java
│   │   │   │   ├── GlobTool.java
│   │   │   │   ├── GrepTool.java
│   │   │   │   ├── EditTool.java
│   │   │   │   ├── WriteTool.java
│   │   │   │   └── BashTool.java
│   │   │   ├── permissions/
│   │   │   │   └── PermissionChecker.java
│   │   │   ├── session/
│   │   │   │   ├── SessionStore.java
│   │   │   │   └── SessionMeta.java
│   │   │   ├── terminal/
│   │   │   │   ├── Repl.java
│   │   │   │   ├── AnsiRenderer.java
│   │   │   │   └── SpinnerManager.java
│   │   │   ├── context/
│   │   │   │   └── SystemPromptBuilder.java
│   │   │   ├── compact/
│   │   │   │   └── CompactService.java
│   │   │   ├── commands/
│   │   │   │   └── SlashCommandHandler.java
│   │   │   ├── skills/
│   │   │   │   ├── Skill.java
│   │   │   │   └── SkillLoader.java
│   │   │   ├── memory/
│   │   │   │   └── MemoryService.java
│   │   │   └── cost/
│   │   │       └── CostTracker.java
│   │   └── resources/
│   │       └── config-default.yaml
│   └── test/
│       └── java/com/anon/mygocode/
│           ├── config/
│           ├── tools/
│           └── engine/
```

---

## 8. 关键不变量

1. **AgentLoop 不持有状态**，所有状态在 `ConversationContext`
2. **新功能不修改 Loop**，通过工具/提示/状态外化接入
3. **只读工具不需要权限确认**
4. **每个工具有独立的 `isReadOnly()` 和 `getActivityDescription()`**
5. **流式 token 必须实时输出**，不能等全部完成再渲染

---

*最后更新：2026-04-05*
