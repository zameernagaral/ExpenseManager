package com.ledgerlite.exception;

/**
 * Thrown when a transaction fails domain validation (negative/zero amount, empty note, future date, etc.).
 * Owned by Member 1 (Core OOP, Domain & Exceptions).
 */
public class InvalidTransactionException extends Exception {

    private final String field;

    public InvalidTransactionException(String message) {
        this("transaction", message);
    }

    public InvalidTransactionException(String field, String message) {
        super(message);
        this.field = field;
    }

    public String getField() {
        return field;
    }
}
