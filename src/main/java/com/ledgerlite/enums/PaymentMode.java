package com.ledgerlite.enums;

/**
 * Payment mode for ledger transactions.
 * Owned by Member 1 (Core OOP, Domain & Exceptions).
 */
public enum PaymentMode {
    UPI("UPI"),
    CASH("Cash"),
    CARD("Card"),
    BANK_TRANSFER("Bank Transfer");

    private final String displayName;

    PaymentMode(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
