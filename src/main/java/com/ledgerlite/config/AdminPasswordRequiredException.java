package com.ledgerlite.config;

/** Production initialization requires a private administrator password. */
public final class AdminPasswordRequiredException extends IllegalStateException {
    public AdminPasswordRequiredException(String message) {
        super(message);
    }
}
