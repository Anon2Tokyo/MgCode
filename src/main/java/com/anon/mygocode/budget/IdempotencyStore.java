package com.anon.mygocode.budget;

public interface IdempotencyStore {
    /**
     * @return true if key was absent and is now marked as processed.
     */
    boolean markIfAbsent(String idempotencyKey);
}