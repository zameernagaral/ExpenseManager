package com.ledgerlite.model;

import com.ledgerlite.exception.InvalidTransactionException;

/**
 * Contract for self-validating domain objects.
 * Demonstrates interface default, static, and private helper methods.
 * Owned by Member 1 (Core OOP, Domain & Exceptions).
 */
public interface Validatable {

    void validate() throws InvalidTransactionException;

    default boolean isValid() {
        try {
            validate();
            return true;
        } catch (InvalidTransactionException e) {
            return false;
        }
    }

    static void requirePositive(long amountPaise, String fieldName) throws InvalidTransactionException {
        if (amountPaise <= 0L) {
            throw new InvalidTransactionException(fieldName, fieldName + " must be greater than zero.");
        }
    }

    static void requireNonBlank(String value, String fieldName, int maxLength) throws InvalidTransactionException {
        if (isBlankString(value)) {
            throw new InvalidTransactionException(fieldName, fieldName + " cannot be empty.");
        }
        if (value.trim().length() > maxLength) {
            throw new InvalidTransactionException(
                    fieldName,
                    fieldName + " exceeds maximum length of " + maxLength + " characters."
            );
        }
    }

    private static boolean isBlankString(String s) {
        return s == null || s.trim().isEmpty();
    }
}
