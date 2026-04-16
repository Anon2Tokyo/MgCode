# mygo-code

<div align="center">

**A Java-based Interactive AI Agent CLI for Software Engineering Tasks**

[![Java](https://img.shields.io/badge/Java-17+-orange.svg)](https://openjdk.org/)
[![Maven](https://img.shields.io/badge/Maven-3.6+-blue.svg)](https://maven.apache.org/)
[![License](https://img.shields.io/badge/License-MIT-green.svg)](LICENSE)

[中文文档](README.zh-CN.md) | [English](README.md)

</div>

---

## 📖 Overview

mygo-code is a powerful, extensible AI agent CLI tool written in Java 17+. It provides an interactive terminal environment where you can collaborate with AI models (Anthropic Claude, OpenAI GPT, DeepSeek, etc.) to accomplish software engineering tasks such as code review, refactoring, file manipulation, and automated testing. Built on LangChain4j, it supports tool calling, session persistence, streaming output, and enterprise-grade token budget management.

---

## ✨ Features

### Core Capabilities
- **Interactive REPL**: JLine 3-powered terminal with history, auto-completion, and ANSI rendering
- **Multi-Model Support**: Anthropic Claude, OpenAI GPT, DeepSeek, and other OpenAI-compatible APIs
- **Tool Calling System**: 7 built-in tools for file operations, search, and command execution
- **Session Management**: JSONL-based persistent sessions with automatic resume capability
- **Streaming Output**: Real-time token rendering during LLM inference
- **Permission Control**: Read-only tools auto-approved; write tools require user confirmation

### Advanced Features
- **Token Budget Management**: Multi-level budget control (task/session/agent) with circuit breaker pattern
- **Context Compression**: Automatic conversation summarization when approaching token limits
- **Skills System**: Progressive disclosure of specialized capabilities via SKILL.md files
- **Memory Service (KAIROS)**: Cross-session memory with daily logs and consolidated MEMORY.md
- **MCP Integration**: Model Context Protocol support for external tool servers
- **Slash Commands**: Built-in commands for session management and system interaction

### Architecture Principles
- **Stateless AgentLoop**: All state externalized to ConversationContext; loop rarely changes
- **Event-Driven Design**: Clean separation between agent logic and terminal rendering
- **Modular Design**: New capabilities added without modifying core loop (tools, prompts, state)

---

## 🚀 Quick Start

### Prerequisites
- Java 17 or higher
- Maven 3.6+
- An API key from Anthropic, OpenAI, or DeepSeek

### Installation

```bash
# Clone the repository
git clone https://github.com/soyo-github/mygo-code.git
cd mygo-code

# Build the project
mvn clean package

# Run the application
java -jar target/mygo-code-1.0-SNAPSHOT.jar
```

### Configuration

Configure your API key and model preferences in `.mygocode.yaml` or via environment variables:

```yaml
# .mygocode.yaml
provider: openai          # 'anthropic' or 'openai'
model: deepseek-chat      # Model name
api_key: your-api-key     # Or set OPENAI_API_KEY / ANTHROPIC_API_KEY env var
base_url: https://api.deepseek.com/v1  # For custom endpoints

max_tokens: 8192
auto_compact: true
compact_threshold_tokens: 100000

# Budget controls
budget_enabled: true
budget_hard_limit: false
task_budget_tokens: 10000
session_budget_tokens: 50000
agent_budget_tokens: 10000
```

### First Usage

```bash
# Set API key via environment variable
export OPENAI_API_KEY=your-api-key

# Start mygo-code
java -jar target/mygo-code-1.0-SNAPSHOT.jar

# In the REPL, start chatting
>>> Help me refactor this class
>>> Review the code in src/main/java/com/anon/mygocode/engine
>>> Create a unit test for BudgetManager
```

---

## 🛠️ Built-in Tools

| Tool | Read-Only | Description |
|------|-----------|-------------|
| `read` | ✅ | Read file contents with optional line range |
| `glob` | ✅ | File pattern matching (e.g., `*.java`) |
| `grep` | ✅ | Content search using ripgrep or fallback |
| `edit` | ❌ | Precise string replacement in files |
| `write` | ❌ | Create or overwrite files |
| `bash` | ❌ | Execute shell commands (120s timeout) |
| `ask_user_question` | ❌ | Ask clarifying questions to the user |

---

## 📋 Slash Commands

| Command | Description |
|---------|-------------|
| `/help` | Show available commands |
| `/clear` | Clear conversation history |
| `/status` | Show session statistics |
| `/session` | Show session details |
| `/model` | Show current model |
| `/remember <text>` | Save note to daily memory log |
| `/memory` | Display consolidated MEMORY.md |
| `/exit` or `/quit` | Exit the application |

---

## 🏗️ Architecture

### Module Structure

```
src/main/java/com/anon/mygocode/
├── cli/                    CLI options parsing (Picocli)
├── config/                 Configuration loading (YAML/env/CLI)
├── llm/                    LLM client abstraction & providers
├── engine/                 Core AgentLoop & ConversationContext
├── tools/                  Tool interface & built-in implementations
├── permissions/            Permission checking system
├── session/                JSONL session persistence
├── terminal/               JLine REPL & ANSI rendering
├── context/                System prompt builder
├── compact/                Context compression service
├── commands/               Slash command handler
├── skills/                 Skill registry & loader
├── memory/                 KAIROS cross-session memory
├── cost/                   Token cost tracking
├── mcp/                    Model Context Protocol integration
└── budget/                 Token budget management & circuit breaker
```

### AgentLoop Design

The AgentLoop follows a stable, minimal design philosophy: "New capabilities are layered outside the loop without modifying its internals." The model handles reasoning; external systems handle state and boundaries.

```
User Input
    ↓
ConversationContext.addMessage(UserMessage)
    ↓
┌─────────────── AgentLoop.run(ctx, listener) ───────────────┐
│                                                             │
│   while (true) {                                           │
│       1. Budget preflight check                            │
│       2. LLMClient.stream(messages)                        │
│              → onToken(token) → Terminal rendering         │
│       3. ctx.messages.add(AiMessage)                       │
│       4. Record actual usage (idempotent)                  │
│       5. if (no toolCalls) break                           │
│       6. for each toolCall:                                │
│              PermissionChecker.check()                     │
│              ToolRegistry.execute()                        │
│              ctx.messages.add(ToolResult)                  │
│       7. continue                                          │
│   }                                                        │
└─────────────────────────────────────────────────────────────┘
```

### Key Invariants

1. **AgentLoop holds no state** — all state resides in `ConversationContext`
2. **New features don't modify the Loop** — added via tools, prompts, or externalized state
3. **Read-only tools bypass permission checks**
4. **Streaming tokens render in real-time** — never wait for full completion

---

## 💰 Token Budget Management

mygo-code implements enterprise-grade token budget control with three scopes:

- **Task Budget**: Per-task token limit (default: 10,000 tokens)
- **Session Budget**: Per-session token limit (default: 50,000 tokens)
- **Agent Budget**: Overall agent token limit (default: 10,000 tokens)

### Budget Decisions

| Decision | Behavior |
|----------|----------|
| `ALLOW` | Proceed normally |
| `WARN` | Warning message but continue |
| `DELAY` | Backpressure delay before continuing |
| `BLOCK` | Hard limit exceeded, terminate |

### Circuit Breaker

When repeated failures occur, the circuit breaker activates to prevent resource waste:
- **Failure Threshold**: Number of consecutive failures (default: 5)
- **Reset Timeout**: Time before attempting recovery (default: 300s)
- **Half-Open Requests**: Test requests during recovery (default: 3)

---

## 🧠 Memory System (KAIROS)

The KAIROS memory system enables cross-session learning and knowledge retention:

```
~/.mygocode/memory/
├── MEMORY.md                    # Consolidated index (≤10k chars)
└── logs/
    ├── 2026/
    │   └── 04/
    │       └── 2026-04-16.md   # Daily activity log
```

### Usage

```bash
# Save a note during session
>>> /remember Learned that BudgetManager uses idempotency keys

# View consolidated memory
>>> /memory

# Dream consolidation (automatic)
# After 24h or 5+ sessions, LLM summarizes recent logs into MEMORY.md
```

---

## 🔌 MCP Integration

Model Context Protocol (MCP) allows connecting external tool servers:

```yaml
# .mygocode.yaml
mcp_servers:
  - name: filesystem
    command: [npx, "-y", "@modelcontextprotocol/server-filesystem", "/path/to/workspace"]
  - name: git
    command: [npx, "-y", "@modelcontextprotocol/server-git"]
```

MCP tools are automatically discovered and registered alongside built-in tools.

---

## 📊 Testing

```bash
# Run all tests
mvn test

# Run specific test class
mvn test -Dtest=BudgetManagerTest

# Generate coverage report
mvn jacoco:report
open target/site/jacoco/index.html
```

### Test Coverage

- **Unit Tests**: JUnit 5 + AssertJ + Mockito
- **Integration Tests**: AgentLoop budget integration, concurrency scenarios
- **Target**: 80%+ coverage on core logic

---

## 📁 Project Structure

```
mygo-code/
├── pom.xml                          # Maven build configuration
├── .mygocode.yaml                   # Default configuration
├── architecture.md                  # Detailed architecture design
├── feature-list.json                # Feature roadmap
├── doc/
│   └── token-budget-minimal-design.md  # Budget system design doc
├── scripts/
│   └── demo_mcp_server.py           # Example MCP server
├── src/
│   ├── main/java/com/anon/mygocode/
│   │   ├── Main.java                # Application entry point
│   │   ├── budget/                  # Token budget management
│   │   ├── cli/                     # CLI argument parsing
│   │   ├── commands/                # Slash command handlers
│   │   ├── compact/                 # Context compression
│   │   ├── config/                  # Configuration loading
│   │   ├── context/                 # System prompt building
│   │   ├── cost/                    # Cost tracking
│   │   ├── engine/                  # Core agent loop
│   │   ├── llm/                     # LLM client abstraction
│   │   ├── mcp/                     # MCP integration
│   │   ├── memory/                  # KAIROS memory service
│   │   ├── permissions/             # Permission checking
│   │   ├── session/                 # Session persistence
│   │   ├── skills/                  # Skills system
│   │   ├── terminal/                # REPL & rendering
│   │   └── tools/                   # Tool implementations
│   ├── main/resources/
│   │   └── config.yml               # Default config template
│   └── test/java/                   # Unit & integration tests
└── target/                          # Build output
```

---

## 🔧 Development

### Adding a New Tool

1. Implement the `Tool` interface
2. Register in `ToolRegistry.createDefault()`
3. No changes needed to AgentLoop

```java
public class MyCustomTool implements Tool {
    @Override
    public String getName() { return "my_tool"; }
    
    @Override
    public ToolResult execute(String inputJson) {
        // Implementation
        return ToolResult.success("Result");
    }
}
```

### Adding a New Skill

Create a skill directory with `SKILL.md`:

```
.skills/my-skill/
├── SKILL.md    # Skill description and instructions
└── README.md   # Optional documentation
```

Skills are auto-discovered from `.skills/` directories in the workspace.

---

## 📝 Configuration Reference

### AppConfig Fields

| Field | Type | Default | Description |
|-------|------|---------|-------------|
| `provider` | String | `"openai"` | LLM provider (`anthropic` or `openai`) |
| `model` | String | `"deepseek-chat"` | Model name |
| `api_key` | String | - | API key (or use env var) |
| `base_url` | String | - | Custom API endpoint |
| `max_tokens` | int | `8192` | Maximum output tokens |
| `memory_dir` | Path | `~/.mygocode/memory` | Memory storage directory |
| `session_dir` | Path | `~/.mygocode/sessions` | Session storage directory |
| `auto_compact` | boolean | `true` | Enable auto-compaction |
| `budget_enabled` | boolean | `true` | Enable budget management |
| `budget_hard_limit` | boolean | `false` | Enforce hard budget limits |
| `task_budget_tokens` | long | `10000` | Per-task token budget |
| `session_budget_tokens` | long | `50000` | Per-session token budget |
| `agent_budget_tokens` | long | `10000` | Overall agent token budget |

---

## 🤝 Contributing

Contributions are welcome! Please follow these guidelines:

1. **Fork the repository**
2. **Create a feature branch**
   ```bash
   git checkout -b feature/my-feature
   ```
3. **Make your changes**
4. **Write tests**
   ```bash
   mvn test
   ```
5. **Commit with conventional format**
   ```bash
   git commit -m "feat: add new tool for X"
   ```
6. **Push and create PR**

### Commit Convention

Follow [Conventional Commits](https://www.conventionalcommits.org/):
- `feat:` New feature
- `fix:` Bug fix
- `docs:` Documentation changes
- `refactor:` Code refactoring
- `test:` Adding or updating tests
- `chore:` Maintenance tasks

---

## 📄 License

MIT License — see [LICENSE](LICENSE) file for details.

---

## 🙏 Acknowledgments

- Inspired by [cc-mini](https://github.com/soyo-github/cc-mini) Python AI agent
- Built with [LangChain4j](https://langchain4j.dev/) framework
- Terminal UI powered by [JLine 3](https://github.com/jline/jline3)
- CLI parsing by [Picocli](https://picocli.info/)

---

<div align="center">

**it's mygo**

⭐ Star this repo if you find it helpful!

</div>
