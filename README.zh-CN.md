# mygo-code

<div align="center">

**基于 Java 的交互式 AI 代理命令行工具，专为软件工程任务设计**

[![Java](https://img.shields.io/badge/Java-17+-orange.svg)](https://openjdk.org/)
[![Maven](https://img.shields.io/badge/Maven-3.6+-blue.svg)](https://maven.apache.org/)
[![License](https://img.shields.io/badge/License-MIT-green.svg)](LICENSE)

[English](README.md) | [中文文档](README.zh-CN.md)

</div>

---

## 📖 项目概述

mygo-code 是一个功能强大、可扩展的 AI 代理命令行工具，采用 Java 17+ 编写。它提供了一个交互式终端环境，让您能够与 AI 模型（Anthropic Claude、OpenAI GPT、DeepSeek 等）协作完成软件工程任务，如代码审查、重构、文件操作和自动化测试。基于 LangChain4j 构建，支持工具调用、会话持久化、流式输出和企业级 Token 预算管理。

---

## ✨ 核心特性

### 基础能力
- **交互式 REPL**: 基于 JLine 3 的终端，支持历史记录、自动补全和 ANSI 渲染
- **多模型支持**: Anthropic Claude、OpenAI GPT、DeepSeek 及其他兼容 OpenAI 的 API
- **工具调用系统**: 7 个内置工具，用于文件操作、搜索和命令执行
- **会话管理**: 基于 JSONL 的持久化会话，支持自动恢复
- **流式输出**: LLM 推理过程中的实时 Token 渲染
- **权限控制**: 只读工具自动批准；写入工具需要用户确认

### 高级特性
- **Token 预算管理**: 多层级预算控制（任务/会话/代理），支持熔断器模式
- **上下文压缩**: 接近 Token 限制时自动进行对话摘要
- **技能系统**: 通过 SKILL.md 文件渐进式披露专业能力
- **内存服务 (KAIROS)**: 跨会话内存，包含每日日志和整合的 MEMORY.md
- **MCP 集成**: 支持模型上下文协议，可连接外部工具服务器
- **斜杠命令**: 内置命令用于会话管理和系统交互

### 架构原则
- **无状态 AgentLoop**: 所有状态外化到 ConversationContext；循环逻辑极少变化
- **事件驱动设计**: 代理逻辑与终端渲染清晰分离
- **模块化设计**: 无需修改核心循环即可添加新功能（工具、提示词、状态）

---

## 🚀 快速开始

### 前置要求
- Java 17 或更高版本
- Maven 3.6+
- Anthropic、OpenAI 或 DeepSeek 的 API 密钥

### 安装

```bash
# 克隆仓库
git clone https://github.com/soyo-github/mygo-code.git
cd mygo-code

# 构建项目
mvn clean package

# 运行应用
java -jar target/mygo-code-1.0-SNAPSHOT.jar
```

### 配置

在 `.mygocode.yaml` 文件中或通过环境变量配置 API 密钥和模型偏好：

```yaml
# .mygocode.yaml
provider: openai          # 'anthropic' 或 'openai'
model: deepseek-chat      # 模型名称
api_key: your-api-key     # 或设置 OPENAI_API_KEY / ANTHROPIC_API_KEY 环境变量
base_url: https://api.deepseek.com/v1  # 自定义 API 端点

max_tokens: 8192
auto_compact: true
compact_threshold_tokens: 100000

# 预算控制
budget_enabled: true
budget_hard_limit: false
task_budget_tokens: 10000
session_budget_tokens: 50000
agent_budget_tokens: 10000
```

### 首次使用

```bash
# 通过环境变量设置 API 密钥
export OPENAI_API_KEY=your-api-key

# 启动 mygo-code
java -jar target/mygo-code-1.0-SNAPSHOT.jar

# 在 REPL 中开始对话
>>> 帮我重构这个类
>>> 审查 src/main/java/com/anon/mygocode/engine 中的代码
>>> 为 BudgetManager 创建单元测试
```

---

## 🛠️ 内置工具

| 工具 | 只读 | 描述 |
|------|------|------|
| `read` | ✅ | 读取文件内容，支持指定行范围 |
| `glob` | ✅ | 文件模式匹配（例如 `*.java`） |
| `grep` | ✅ | 内容搜索（优先使用 ripgrep） |
| `edit` | ❌ | 精确字符串替换 |
| `write` | ❌ | 创建或覆盖文件 |
| `bash` | ❌ | 执行 Shell 命令（120秒超时） |
| `ask_user_question` | ❌ | 向用户询问澄清问题 |

---

## 📋 斜杠命令

| 命令 | 描述 |
|------|------|
| `/help` | 显示可用命令 |
| `/clear` | 清空对话历史 |
| `/status` | 显示会话统计信息 |
| `/session` | 显示会话详情 |
| `/model` | 显示当前模型 |
| `/remember <文本>` | 保存笔记到每日内存日志 |
| `/memory` | 显示整合的 MEMORY.md |
| `/exit` 或 `/quit` | 退出应用 |

---

## 🏗️ 架构设计

### 模块结构

```
src/main/java/com/anon/mygocode/
├── cli/                    CLI 参数解析 (Picocli)
├── config/                 配置加载 (YAML/环境变量/CLI)
├── llm/                    LLM 客户端抽象和提供者
├── engine/                 核心 AgentLoop 和 ConversationContext
├── tools/                  工具接口和内置实现
├── permissions/            权限检查系统
├── session/                JSONL 会话持久化
├── terminal/               JLine REPL 和 ANSI 渲染
├── context/                系统提示词构建器
├── compact/                上下文压缩服务
├── commands/               斜杠命令处理器
├── skills/                 技能注册表和加载器
├── memory/                 KAIROS 跨会话内存
├── cost/                   Token 成本追踪
├── mcp/                    模型上下文协议集成
└── budget/                 Token 预算管理和熔断器
```

### AgentLoop 设计

AgentLoop 遵循稳定、极简的设计哲学："新能力叠加在循环外部，不改动循环内部。"模型负责推理，外部系统负责状态和边界。

```
用户输入
    ↓
ConversationContext.addMessage(UserMessage)
    ↓
┌─────────────── AgentLoop.run(ctx, listener) ───────────────┐
│                                                             │
│   while (true) {                                           │
│       1. 预算预检检查                                       │
│       2. LLMClient.stream(messages)                        │
│              → onToken(token) → 终端渲染                    │
│       3. ctx.messages.add(AiMessage)                       │
│       4. 记录实际用量（幂等）                               │
│       5. if (no toolCalls) break                           │
│       6. for each toolCall:                                │
│              PermissionChecker.check()                     │
│              ToolRegistry.execute()                        │
│              ctx.messages.add(ToolResult)                  │
│       7. continue                                          │
│   }                                                        │
└─────────────────────────────────────────────────────────────┘
```

### 关键不变量

1. **AgentLoop 不持有状态** — 所有状态存储在 `ConversationContext` 中
2. **新功能不修改循环** — 通过工具、提示词或外化状态添加
3. **只读工具绕过权限检查**
4. **流式 Token 实时渲染** — 从不等待完整完成

---

## 💰 Token 预算管理

mygo-code 实现了企业级 Token 预算控制，包含三个层级：

- **任务预算**: 每个任务的 Token 限制（默认：10,000 tokens）
- **会话预算**: 每个会话的 Token 限制（默认：50,000 tokens）
- **代理预算**: 整体代理 Token 限制（默认：10,000 tokens）

### 预算决策

| 决策 | 行为 |
|------|------|
| `ALLOW` | 正常继续 |
| `WARN` | 警告但继续 |
| `DELAY` | 背压延迟后继续 |
| `BLOCK` | 超出硬限制，终止 |

### 熔断器

当发生重复失败时，熔断器激活以防止资源浪费：
- **失败阈值**: 连续失败次数（默认：5）
- **重置超时**: 尝试恢复前的时间（默认：300秒）
- **半开请求**: 恢复期间的测试请求数（默认：3）

---

## 🧠 内存系统 (KAIROS)

KAIROS 内存系统实现跨会话学习和知识保留：

```
~/.mygocode/memory/
├── MEMORY.md                    # 整合索引（≤10k 字符）
└── logs/
    ├── 2026/
    │   └── 04/
    │       └── 2026-04-16.md   # 每日活动日志
```

### 使用方法

```bash
# 在会话中保存笔记
>>> /remember 了解到 BudgetManager 使用幂等键

# 查看整合的内存
>>> /memory

# 梦想整合（自动触发）
# 24小时后或5+次会话后，LLM 将最近的日志总结到 MEMORY.md
```

---

## 🔌 MCP 集成

模型上下文协议（MCP）允许连接外部工具服务器：

```yaml
# .mygocode.yaml
mcp_servers:
  - name: filesystem
    command: [npx, "-y", "@modelcontextprotocol/server-filesystem", "/path/to/workspace"]
  - name: git
    command: [npx, "-y", "@modelcontextprotocol/server-git"]
```

MCP 工具会自动发现并与内置工具一起注册。

---

## 📊 测试

```bash
# 运行所有测试
mvn test

# 运行特定测试类
mvn test -Dtest=BudgetManagerTest

# 生成覆盖率报告
mvn jacoco:report
open target/site/jacoco/index.html
```

### 测试覆盖

- **单元测试**: JUnit 5 + AssertJ + Mockito
- **集成测试**: AgentLoop 预算集成、并发场景
- **目标**: 核心逻辑 80%+ 覆盖率

---

## 📁 项目结构

```
mygo-code/
├── pom.xml                          # Maven 构建配置
├── .mygocode.yaml                   # 默认配置
├── architecture.md                  # 详细架构设计
├── feature-list.json                # 功能路线图
├── doc/
│   └── token-budget-minimal-design.md  # 预算系统设计文档
├── scripts/
│   └── demo_mcp_server.py           # MCP 服务器示例
├── src/
│   ├── main/java/com/anon/mygocode/
│   │   ├── Main.java                # 应用入口点
│   │   ├── budget/                  # Token 预算管理
│   │   ├── cli/                     # CLI 参数解析
│   │   ├── commands/                # 斜杠命令处理器
│   │   ├── compact/                 # 上下文压缩
│   │   ├── config/                  # 配置加载
│   │   ├── context/                 # 系统提示词构建
│   │   ├── cost/                    # 成本追踪
│   │   ├── engine/                  # 核心代理循环
│   │   ├── llm/                     # LLM 客户端抽象
│   │   ├── mcp/                     # MCP 集成
│   │   ├── memory/                  # KAIROS 内存服务
│   │   ├── permissions/             # 权限检查
│   │   ├── session/                 # 会话持久化
│   │   ├── skills/                  # 技能系统
│   │   ├── terminal/                # REPL 和渲染
│   │   └── tools/                   # 工具实现
│   ├── main/resources/
│   │   └── config.yml               # 默认配置模板
│   └── test/java/                   # 单元和集成测试
└── target/                          # 构建输出
```

---

## 🔧 开发指南

### 添加工具

1. 实现 `Tool` 接口
2. 在 `ToolRegistry.createDefault()` 中注册
3. 无需修改 AgentLoop

```java
public class MyCustomTool implements Tool {
    @Override
    public String getName() { return "my_tool"; }
    
    @Override
    public ToolResult execute(String inputJson) {
        // 实现逻辑
        return ToolResult.success("结果");
    }
}
```

### 添加技能

创建包含 `SKILL.md` 的技能目录：

```
.skills/my-skill/
├── SKILL.md    # 技能描述和说明
└── README.md   # 可选文档
```

技能会从工作区中的 `.skills/` 目录自动发现。

---

## 📝 配置参考

### AppConfig 字段

| 字段 | 类型 | 默认值 | 描述 |
|------|------|--------|------|
| `provider` | String | `"openai"` | LLM 提供者（`anthropic` 或 `openai`） |
| `model` | String | `"deepseek-chat"` | 模型名称 |
| `api_key` | String | - | API 密钥（或使用环境变量） |
| `base_url` | String | - | 自定义 API 端点 |
| `max_tokens` | int | `8192` | 最大输出 Token 数 |
| `memory_dir` | Path | `~/.mygocode/memory` | 内存存储目录 |
| `session_dir` | Path | `~/.mygocode/sessions` | 会话存储目录 |
| `auto_compact` | boolean | `true` | 启用自动压缩 |
| `budget_enabled` | boolean | `true` | 启用预算管理 |
| `budget_hard_limit` | boolean | `false` | 强制执行硬性预算限制 |
| `task_budget_tokens` | long | `10000` | 每个任务的 Token 预算 |
| `session_budget_tokens` | long | `50000` | 每个会话的 Token 预算 |
| `agent_budget_tokens` | long | `10000` | 整体代理 Token 预算 |

---

## 🤝 贡献指南

欢迎贡献！请遵循以下指南：

1. **Fork 仓库**
2. **创建功能分支**
   ```bash
   git checkout -b feature/my-feature
   ```
3. **进行修改**
4. **编写测试**
   ```bash
   mvn test
   ```
5. **使用规范格式提交**
   ```bash
   git commit -m "feat: 为 X 添加新工具"
   ```
6. **推送并创建 PR**

### 提交规范

遵循 [Conventional Commits](https://www.conventionalcommits.org/)：
- `feat:` 新功能
- `fix:` Bug 修复
- `docs:` 文档变更
- `refactor:` 代码重构
- `test:` 添加或更新测试
- `chore:` 维护任务

---

## 📄 许可证

MIT 许可证 — 详见 [LICENSE](LICENSE) 文件。

---

## 🙏 致谢

- 灵感来源于 [cc-mini](https://github.com/soyo-github/cc-mini) Python AI 代理
- 基于 [LangChain4j](https://langchain4j.dev/) 框架构建
- 终端 UI 由 [JLine 3](https://github.com/jline/jline3) 提供支持
- CLI 解析使用 [Picocli](https://picocli.info/)

---

<div align="center">

**it's mygo**

如果觉得有帮助，请给仓库点个 ⭐！

</div>
