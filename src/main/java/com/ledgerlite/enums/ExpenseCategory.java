package com.ledgerlite.enums;

import java.util.Arrays;
import java.util.List;

/**
 * Expense and ledger categories.
 * Owned by Member 1 (Core OOP, Domain & Exceptions).
 */
public enum ExpenseCategory {
    FOOD("Food & Mess", true),
    RENT("Hostel & Rent", true),
    TRANSPORT("Transport", true),
    ACADEMICS("Academics & Books", true),
    PERSONAL("Personal", true),
    UTILITIES("Utilities & Wi-Fi", true),
    ENTERTAINMENT("Entertainment", true),
    ALLOWANCE("Allowance & Income", false);

    private final String displayName;
    private final boolean budgetable;

    ExpenseCategory(String displayName, boolean budgetable) {
        this.displayName = displayName;
        this.budgetable = budgetable;
    }

    public String getDisplayName() {
        return displayName;
    }

    public boolean isBudgetable() {
        return budgetable;
    }

    public static List<ExpenseCategory> budgetableCategories() {
        return Arrays.stream(values()).filter(ExpenseCategory::isBudgetable).toList();
    }
}
