# Token 预算机制最小改动设计（mygo-code）

## 1. 目标与边界

- 目标：在不引入 Temporal 的前提下，为 `mygo-code` 增加企业级可运营的 Token/成本预算控制。
- 最小改动原则：
  - 不重写 `AgentLoop` 主流程，只在关键点前后挂预算检查和记账。
  - 保持 `LLMClient` 抽象，扩展返回值以携带 usage 元数据。
  - 预算状态优先单进程内存实现；可选落盘用于会话恢复。

## 2. 与现有代码的接线点

- 主循环入口：`src/main/java/com/anon/mygocode/engine/AgentLoop.java`
- LLM 抽象：`src/main/java/com/anon/mygocode/llm/LLMClient.java`
- Provider 实现：
  - `src/main/java/com/anon/mygocode/llm/provider/OpenAiLLMClient.java`
  - `src/main/java/com/anon/mygocode/llm/provider/AnthropicLLMClient.java`
- 配置：
  - `src/main/java/com/anon/mygocode/config/AppConfig.java`
  - `src/main/java/com/anon/mygocode/config/ConfigLoader.java`
- 会话元数据：
  - `src/main/java/com/anon/mygocode/session/SessionMeta.java`
  - `src/main/java/com/anon/mygocode/session/SessionStore.java`
- 成本计算基础：`src/main/java/com/anon/mygocode/cost/CostTracker.java`

## 3. 新增包与类（最小集合）

建议新增包：`com.anon.mygocode.budget`

### 3.1 枚举与值对象

```java
package com.anon.mygocode.budget;

public enum BudgetDecision {
    ALLOW,   // 正常通过
    WARN,    // 接近阈值，提示但继续
    DELAY,   // 触发背压，延迟后继续
    BLOCK    // 超出硬限制，终止
}
```

```java
package com.anon.mygocode.budget;

public enum BudgetScope {
    TASK,
    SESSION,
    AGENT
}
```

```java
package com.anon.mygocode.budget;

public record TokenUsage(
        long inputTokens,
        long outputTokens,
        long cacheReadTokens,
        long cacheWriteTokens
) {
    public long totalTokens() {
        return Math.max(0, inputTokens) + Math.max(0, outputTokens)
                + Math.max(0, cacheReadTokens) + Math.max(0, cacheWriteTokens);
    }
}
```

```java
package com.anon.mygocode.budget;

public record BudgetKey(
        String sessionId,
        String taskId,
        String agentId
) {}
```

```java
package com.anon.mygocode.budget;

import java.util.List;

public record BudgetCheckResult(
        BudgetDecision decision,
        long delayMs,
        List<String> warnings,
        String reason
) {
    public boolean canProceed() {
        return decision != BudgetDecision.BLOCK;
    }
}
```

```java
package com.anon.mygocode.budget;

public record BudgetSnapshot(
        long taskUsedTokens,
        long taskLimitTokens,
        long sessionUsedTokens,
        long sessionLimitTokens,
        long agentUsedTokens,
        long agentLimitTokens,
        double estimatedCostUsd,
        double actualCostUsd
) {}
```

### 3.2 策略与状态

```java
package com.anon.mygocode.budget;

public record BudgetPolicy(
        boolean enabled,
        boolean hardLimit,
        double warningThreshold,      // 0.8 = 80%
        double backpressureThreshold, // 0.8 = 80%
        int maxBackpressureDelayMs,
        long defaultTaskBudgetTokens,
        long defaultSessionBudgetTokens,
        long defaultAgentBudgetTokens
) {}
```

```java
package com.anon.mygocode.budget;

public class BudgetState {
    private long taskUsedTokens;
    private long sessionUsedTokens;
    private long agentUsedTokens;
    private double estimatedCostUsd;
    private double actualCostUsd;

    public long getTaskUsedTokens() { return taskUsedTokens; }
    public long getSessionUsedTokens() { return sessionUsedTokens; }
    public long getAgentUsedTokens() { return agentUsedTokens; }
    public double getEstimatedCostUsd() { return estimatedCostUsd; }
    public double getActualCostUsd() { return actualCostUsd; }

    public void addEstimated(long tokens, double costUsd, BudgetScope scope) {
        if (scope == BudgetScope.TASK) taskUsedTokens += tokens;
        if (scope == BudgetScope.SESSION) sessionUsedTokens += tokens;
        if (scope == BudgetScope.AGENT) agentUsedTokens += tokens;
        estimatedCostUsd += costUsd;
    }

    public void addActual(long taskTokens, long sessionTokens, long agentTokens, double costUsd) {
        taskUsedTokens += taskTokens;
        sessionUsedTokens += sessionTokens;
        agentUsedTokens += agentTokens;
        actualCostUsd += costUsd;
    }
}
```

### 3.3 幂等与存储抽象

```java
package com.anon.mygocode.budget;

public interface IdempotencyStore {
    boolean markIfAbsent(String idempotencyKey);
}
```

```java
package com.anon.mygocode.budget;

import java.util.concurrent.ConcurrentHashMap;

public class InMemoryIdempotencyStore implements IdempotencyStore {
    private final ConcurrentHashMap<String, Boolean> processed = new ConcurrentHashMap<>();

    @Override
    public boolean markIfAbsent(String idempotencyKey) {
        return processed.putIfAbsent(idempotencyKey, Boolean.TRUE) == null;
    }
}
```

```java
package com.anon.mygocode.budget;

public interface BudgetRepository {
    BudgetState getOrCreate(BudgetKey key, BudgetPolicy policy);
    BudgetSnapshot snapshot(BudgetKey key, BudgetPolicy policy);
}
```

```java
package com.anon.mygocode.budget;

import java.util.concurrent.ConcurrentHashMap;

public class InMemoryBudgetRepository implements BudgetRepository {
    private final ConcurrentHashMap<BudgetKey, BudgetState> states = new ConcurrentHashMap<>();

    @Override
    public BudgetState getOrCreate(BudgetKey key, BudgetPolicy policy) {
        return states.computeIfAbsent(key, k -> new BudgetState());
    }

    @Override
    public BudgetSnapshot snapshot(BudgetKey key, BudgetPolicy policy) {
        BudgetState s = states.getOrDefault(key, new BudgetState());
        return new BudgetSnapshot(
                s.getTaskUsedTokens(), policy.defaultTaskBudgetTokens(),
                s.getSessionUsedTokens(), policy.defaultSessionBudgetTokens(),
                s.getAgentUsedTokens(), policy.defaultAgentBudgetTokens(),
                s.getEstimatedCostUsd(), s.getActualCostUsd()
        );
    }
}
```

### 3.4 预算管理器

```java
package com.anon.mygocode.budget;

public interface BudgetManager {

    BudgetCheckResult preflight(
            BudgetKey key,
            long estimatedInputTokens,
            long estimatedOutputTokens,
            String model
    );

    void recordActual(
            BudgetKey key,
            TokenUsage usage,
            String model,
            String idempotencyKey
    );

    BudgetSnapshot snapshot(BudgetKey key);
}
```

```java
package com.anon.mygocode.budget;

import com.anon.mygocode.cost.CostTracker;
import java.util.List;

public class DefaultBudgetManager implements BudgetManager {

    private final BudgetPolicy policy;
    private final BudgetRepository repository;
    private final IdempotencyStore idempotencyStore;
    private final CostTracker costTracker;

    public DefaultBudgetManager(
            BudgetPolicy policy,
            BudgetRepository repository,
            IdempotencyStore idempotencyStore,
            CostTracker costTracker
    ) {
        this.policy = policy;
        this.repository = repository;
        this.idempotencyStore = idempotencyStore;
        this.costTracker = costTracker;
    }

    @Override
    public BudgetCheckResult preflight(BudgetKey key, long estIn, long estOut, String model) {
        if (!policy.enabled()) {
            return new BudgetCheckResult(BudgetDecision.ALLOW, 0, List.of(), null);
        }
        BudgetState state = repository.getOrCreate(key, policy);
        long estimatedTotal = Math.max(0, estIn) + Math.max(0, estOut);

        long projectedTask = state.getTaskUsedTokens() + estimatedTotal;
        long projectedSession = state.getSessionUsedTokens() + estimatedTotal;
        long projectedAgent = state.getAgentUsedTokens() + estimatedTotal;

        boolean overHard = projectedTask > policy.defaultTaskBudgetTokens()
                || projectedSession > policy.defaultSessionBudgetTokens()
                || projectedAgent > policy.defaultAgentBudgetTokens();
        if (overHard && policy.hardLimit()) {
            return new BudgetCheckResult(BudgetDecision.BLOCK, 0, List.of(), "budget exceeded");
        }

        double ratio = Math.max(
                (double) projectedTask / Math.max(1, policy.defaultTaskBudgetTokens()),
                Math.max(
                        (double) projectedSession / Math.max(1, policy.defaultSessionBudgetTokens()),
                        (double) projectedAgent / Math.max(1, policy.defaultAgentBudgetTokens())
                )
        );

        if (ratio >= policy.backpressureThreshold()) {
            long delay = calculateBackpressureDelay(ratio, policy.maxBackpressureDelayMs());
            return new BudgetCheckResult(BudgetDecision.DELAY, delay, List.of("high budget pressure"), null);
        }
        if (ratio >= policy.warningThreshold()) {
            return new BudgetCheckResult(BudgetDecision.WARN, 0, List.of("approaching budget limit"), null);
        }
        return new BudgetCheckResult(BudgetDecision.ALLOW, 0, List.of(), null);
    }

    @Override
    public void recordActual(BudgetKey key, TokenUsage usage, String model, String idempotencyKey) {
        if (!policy.enabled()) return;
        if (!idempotencyStore.markIfAbsent(idempotencyKey)) return;

        BudgetState state = repository.getOrCreate(key, policy);
        CostTracker.Usage costUsage = new CostTracker.Usage(
                usage.inputTokens(), usage.outputTokens(), usage.cacheReadTokens(), usage.cacheWriteTokens());
        double deltaCost = estimateCost(model, costUsage);
        long total = usage.totalTokens();
        state.addActual(total, total, total, deltaCost);
    }

    @Override
    public BudgetSnapshot snapshot(BudgetKey key) {
        return repository.snapshot(key, policy);
    }

    private long calculateBackpressureDelay(double ratio, int maxDelayMs) {
        if (ratio >= 1.0) return maxDelayMs;
        if (ratio >= 0.95) return 1500;
        if (ratio >= 0.90) return 750;
        if (ratio >= 0.85) return 300;
        if (ratio >= 0.80) return 50;
        return 0;
    }

    // 第一版可先复用 CostTracker 价格表，后续独立 PricingService
    private double estimateCost(String model, CostTracker.Usage usage) {
        CostTracker tmp = new CostTracker();
        tmp.addUsage(model, usage, 0);
        return tmp.getTotalCostUsd();
    }
}
```

## 4. LLM 抽象扩展（关键最小改动）

### 4.1 新增返回类型

```java
package com.anon.mygocode.llm;

import com.anon.mygocode.budget.TokenUsage;
import dev.langchain4j.data.message.AiMessage;

public record LlmCallResult(
        AiMessage aiMessage,
        TokenUsage usage,
        long latencyMs,
        String providerRequestId
) {}
```

### 4.2 修改接口签名

```java
package com.anon.mygocode.llm;

import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.data.message.ChatMessage;
import java.util.List;
import java.util.function.Consumer;

public interface LLMClient {
    LlmCallResult streamGenerate(
            List<ChatMessage> messages,
            List<ToolSpecification> tools,
            Consumer<String> onToken
    );

    String getModelName();
    String getProviderName();
}
```

## 5. AgentLoop 改造签名（不改主流程骨架）

```java
package com.anon.mygocode.engine;

import com.anon.mygocode.budget.BudgetKey;
import com.anon.mygocode.budget.BudgetManager;
import com.anon.mygocode.budget.BudgetCheckResult;
import com.anon.mygocode.budget.BudgetDecision;
import com.anon.mygocode.llm.LlmCallResult;

public class AgentLoop {
    private final BudgetManager budgetManager; // 新增

    public AgentLoop(
            LLMClient llmClient,
            ToolRegistry toolRegistry,
            PermissionChecker permissionChecker,
            BudgetManager budgetManager // 新增
    ) { ... }

    public void run(ConversationContext context, AgentEventListener listener) { ... }

    // 新增：估算输入输出token（可先沿用 compact 的 chars/4）
    long estimateInputTokens(ConversationContext context) { ... }

    // 新增：统一幂等键生成
    String buildIdempotencyKey(BudgetKey key, int turnIndex, int llmCallSeq, String model) { ... }
}
```

### `run` 中建议流程

1. `preflight`（估算）
2. `DELAY` 则 `Thread.sleep(delayMs)`（CLI 单线程可接受）
3. `BLOCK` 则向 listener 输出可操作提示并停止本轮
4. 调用 `llmClient.streamGenerate` 拿 `LlmCallResult`
5. `recordActual` 记账（幂等）
6. 继续原先工具调用循环

## 6. 配置字段扩展签名

### 6.1 AppConfig 新增

```java
@Builder.Default
private boolean budgetEnabled = true;

@Builder.Default
private boolean budgetHardLimit = false;

@Builder.Default
private long taskBudgetTokens = 10_000;

@Builder.Default
private long sessionBudgetTokens = 50_000;

@Builder.Default
private long agentBudgetTokens = 10_000;

@Builder.Default
private double budgetWarningThreshold = 0.8;

@Builder.Default
private double budgetBackpressureThreshold = 0.8;

@Builder.Default
private int budgetMaxBackpressureDelayMs = 5_000;
```

### 6.2 ConfigLoader YAML 读取新增 key

- `budget_enabled`
- `budget_hard_limit`
- `task_budget_tokens`
- `session_budget_tokens`
- `agent_budget_tokens`
- `budget_warning_threshold`
- `budget_backpressure_threshold`
- `budget_max_backpressure_delay_ms`

## 7. Session 元数据扩展（可选，但建议）

`SessionMeta` 增加：

```java
@Builder.Default
private long tokensUsed = 0;

@Builder.Default
private double costUsd = 0.0;
```

用途：`/status` 或 `/session` 命令直接展示当前会话预算消耗。

## 8. 最小开发顺序（建议）

1. 新增 `budget` 包的 DTO + `BudgetManager` + in-memory 存储。
2. 修改 `LLMClient` 返回 `LlmCallResult`，OpenAI/Anthropic provider 先返回 usage=0（占位），保证编译通过。
3. 在 `AgentLoop` 接入 `preflight` + `recordActual`。
4. 将 provider usage 提取补全（能取则用实测，不能取则回退估算）。
5. `AppConfig/ConfigLoader` 加预算配置。
6. `Repl /status` 输出预算快照。

## 9. 测试清单（最低必须）

- `BudgetManagerTest`
  - 阈值前 `ALLOW`
  - 超 warning `WARN`
  - 超 backpressure `DELAY`
  - hardLimit 超限 `BLOCK`
- `BudgetIdempotencyTest`
  - 同 key 二次 `recordActual` 不重复计费
- `AgentLoopBudgetIntegrationTest`
  - `BLOCK` 时不发 LLM 调用
  - `ALLOW` 时会走调用并记账
- `ConfigLoaderBudgetTest`
  - YAML 到 `AppConfig` 的 budget 字段映射正确

---

这套方案对应你当前项目特点：在不改架构骨架的前提下，补齐企业级“成本防火墙”的关键能力（分层预算、背压、幂等记账、可配置化）。
