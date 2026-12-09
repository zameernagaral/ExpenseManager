package com.ledgerlite.exception;

/**
 * Thrown when a SQLite JDBC operation, migration, backup, or CSV import transaction fails.
 * Owned by Member 1 (Core OOP, Domain & Exceptions).
 */
public class DatabaseOperationException extends Exception {

    public DatabaseOperationException(String message) {
        super(message);
    }

    public DatabaseOperationException(String message, Throwable cause) {
        super(message, cause);
    }
}
