package com.anon.mygocode.budget;

import java.util.concurrent.ConcurrentHashMap;

public class InMemoryIdempotencyStore implements IdempotencyStore {

    private final ConcurrentHashMap<String, Boolean> processed = new ConcurrentHashMap<>();

    @Override
    public boolean markIfAbsent(String idempotencyKey) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new IllegalArgumentException("idempotencyKey must not be blank");
        }
        return processed.putIfAbsent(idempotencyKey, Boolean.TRUE) == null;
    }
}