package com.ledgerlite.exception;

import com.ledgerlite.enums.ExpenseCategory;

/**
 * Thrown when an expense would push a category over 100% of its monthly budget.
 * Carries structured amounts so the UI can display a non-crashing confirmation banner.
 * Owned by Member 1 (Core OOP, Domain & Exceptions).
 */
public class BudgetExceededException extends Exception {

    private final ExpenseCategory category;
    private final long limitPaise;
    private final long projectedPaise;
    private final long overagePaise;

    public BudgetExceededException(ExpenseCategory category, long limitPaise, long projectedPaise) {
        super(String.format(
                "%s budget exceeded: projected ₹%.2f against limit ₹%.2f (over by ₹%.2f).",
                category.getDisplayName(),
                projectedPaise / 100.0,
                limitPaise / 100.0,
                Math.max(0L, projectedPaise - limitPaise) / 100.0
        ));
        this.category = category;
        this.limitPaise = limitPaise;
        this.projectedPaise = projectedPaise;
        this.overagePaise = Math.max(0L, projectedPaise - limitPaise);
    }

    public ExpenseCategory getCategory() {
        return category;
    }

    public long getLimitPaise() {
        return limitPaise;
    }

    public long getProjectedPaise() {
        return projectedPaise;
    }

    public long getOveragePaise() {
        return overagePaise;
    }
}
