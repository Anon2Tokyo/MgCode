package com.anon.mygocode.config;

/**
 * Model pricing in USD per 1K tokens.
 */
public record PricingEntry(
        double inputPer1k,
        double outputPer1k
) {}

