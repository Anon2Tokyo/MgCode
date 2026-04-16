# Memory 文件生成机制

## 概述

本项目实现了类似 cc-mini 的 KAIROS memory 系统，支持跨会话记忆持久化。

## Memory 文件结构

```
{memoryDir}/
├── MEMORY.md                    # 索引文件（最大 10k 字符，加载到 system prompt）
└── logs/
    └── YYYY/
        └── MM/
            └── DD.md           # 每日日志（追加模式）
```

## 文件生成时机

### 1. 每日日志文件 (`logs/YYYY/MM/DD.md`)

**自动生成** - 在以下两个时机触发：

#### a) AI 回复中包含 `<memory>` 标签时
- **位置**: `Repl.handleUserMessage()` 方法末尾（第 243-256 行）
- **流程**:
  ```java
  // 每轮对话结束后
  if (lastMsg instanceof AiMessage aiMsg && aiMsg.text() != null) {
      var memories = MemoryService.extractMemoryTags(aiMsg.text());
      for (String memory : memories) {
          memoryService.appendToDailyLog(memory);  // 写入当日日志
      }
  }
  ```
- **示例**: AI 回复包含 `<memory>用户偏好 Python</memory>` → 自动保存到日志

#### b) 用户执行 `/remember` 命令时
- **位置**: `Repl.handleRemember()` 方法（第 287-297 行）
- **用法**: `/remember 这是要记住的内容`
- **效果**: 直接追加到当日日志文件

### 2. MEMORY.md 索引文件

**不会自动生成**，需要手动或通过工具更新：

- **手动更新**: 调用 `MemoryService.updateMemoryIndex(content)`
- **未来扩展**: 可实现 `/dream` 命令（类似 cc-mini），用 LLM 整理日志并生成索引

## 核心代码

### MemoryService.extractMemoryTags()
```java
public static List<String> extractMemoryTags(String text) {
    // 正则匹配: <memory>(.*?)</memory>
    // 返回所有标签内容列表
}
```

### MemoryService.appendToDailyLog()
```java
public void appendToDailyLog(String entry) throws IOException {
    Path logFile = dailyLogFile();  // logs/YYYY/MM/DD.md
    String timestamp = LocalDateTime.now().format(TIME_FMT);
    String line = "- [" + timestamp + "] " + entry + "\n";
    
    if (!Files.exists(logFile)) {
        Files.writeString(logFile, "# " + date + "\n\n" + line);
    } else {
        Files.writeString(logFile, line, StandardOpenOption.APPEND);
    }
}
```

## 使用示例

### 场景 1: AI 自动提取记忆
```
用户: 我更喜欢用 Python 写脚本
AI: 好的，我记住了。
<memory>用户偏好使用 Python 编写脚本而非其他语言</memory>

→ 自动保存到: logs/2026/04/07.md
```

### 场景 2: 手动记录记忆
```
用户: /remember 项目使用 PostgreSQL 数据库

→ 直接保存到: logs/2026/04/07.md
```

### 场景 3: 查看记忆索引
```
用户: /memory

输出: 
MEMORY.md:
(显示当前索引内容，如果不存在则提示"No memories consolidated yet.")
```

## 与 cc-mini 的对比

| 特性 | cc-mini | mygo-code |
|------|---------|-----------|
| `<memory>` 标签提取 | ✅ | ✅ |
| `/remember` 命令 | ✅ | ✅ |
| `/memory` 命令 | ✅ | ✅ |
| 每日日志自动保存 | ✅ | ✅ |
| Auto-dream 自动整理 | ✅ | ❌ (待实现) |
| `/dream` 手动整理 | ✅ | ❌ (待实现) |

## 后续优化方向

1. **实现 `/dream` 命令**: 调用 LLM 整理日志，生成结构化 topic 文件和 MEMORY.md
2. **Auto-dream**: 满足条件时自动触发 consolidation（时间间隔 + 新会话数）
3. **记忆类型分类**: user/feedback/project/reference 四种类型
4. **记忆检索**: 根据上下文自动加载相关记忆到 system prompt
