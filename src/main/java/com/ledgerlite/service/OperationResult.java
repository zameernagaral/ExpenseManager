package com.ledgerlite.service;

import java.util.Optional;

/**
 * Generic service result wrapper demonstrating parameterized types (Unit 3 Generics).
 * Owned by Member 2 (JDBC, Generics, Collections, I/O & Threads).
 */
public final class OperationResult<T> {

    private final boolean success;
    private final T data;
    private final String message;

    private OperationResult(boolean success, T data, String message) {
        this.success = success;
        this.data = data;
        this.message = message;
    }

    public static <T> OperationResult<T> ok(T data, String message) {
        return new OperationResult<>(true, data, message);
    }

    public static <T> OperationResult<T> ok(T data) {
        return new OperationResult<>(true, data, "OK");
    }

    public static <T> OperationResult<T> fail(String message) {
        return new OperationResult<>(false, null, message);
    }

    public boolean isSuccess() {
        return success;
    }

    public Optional<T> getData() {
        return Optional.ofNullable(data);
    }

    public String getMessage() {
        return message;
    }
}
