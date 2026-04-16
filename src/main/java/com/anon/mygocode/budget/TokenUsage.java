package com.anon.mygocode.budget;

public record TokenUsage(
        long inputTokens,
        long outputTokens,
        long cacheReadTokens,
        long cacheWriteTokens
) {
    public static TokenUsage of(long inputTokens, long outputTokens) {
        return new TokenUsage(inputTokens, outputTokens, 0, 0);
    }

    public long totalTokens() {
        return clamp(inputTokens) + clamp(outputTokens) + clamp(cacheReadTokens) + clamp(cacheWriteTokens);
    }

    private long clamp(long value) {
        return Math.max(0, value);
    }
}