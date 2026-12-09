package com.ledgerlite.enums;

/**
 * Discriminator for polymorphic Transaction persistence.
 * Owned by Member 1 (Core OOP, Domain & Exceptions).
 */
public enum TransactionType {
    EXPENSE("Expense"),
    RECURRING("Recurring Expense"),
    INCOME("Income");

    private final String displayName;

    TransactionType(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
