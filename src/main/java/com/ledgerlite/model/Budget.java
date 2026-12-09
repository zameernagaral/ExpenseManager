package com.ledgerlite.model;

import com.ledgerlite.enums.ExpenseCategory;
import com.ledgerlite.exception.InvalidTransactionException;

import java.time.Instant;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;

/**
 * Monthly category spending cap owned by a student.
 * Owned by Member 1 (Core OOP, Domain & Exceptions).
 */
public class Budget implements Identifiable<Long>, Validatable {

    private Long id;
    private long userId;
    private ExpenseCategory category;
    private String monthYear; // YYYY-MM
    private long limitPaise;
    private Instant createdAt;
    private Instant updatedAt;

    public Budget(
            Long id,
            long userId,
            ExpenseCategory category,
            String monthYear,
            long limitPaise,
            Instant createdAt,
            Instant updatedAt
    ) {
        this.id = id;
        this.userId = userId;
        this.category = category;
        this.monthYear = monthYear;
        this.limitPaise = limitPaise;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public Budget(long userId, ExpenseCategory category, YearMonth month, long limitPaise) {
        this(null, userId, category, month.toString(), limitPaise, null, null);
    }

    @Override
    public void validate() throws InvalidTransactionException {
        if (userId <= 0L) {
            throw new InvalidTransactionException("userId", "Budget must belong to a valid user.");
        }
        if (category == null || !category.isBudgetable()) {
            throw new InvalidTransactionException("category", "Budget category must be a valid expense category.");
        }
        Validatable.requirePositive(limitPaise, "limit");
        if (monthYear == null || monthYear.isBlank()) {
            throw new InvalidTransactionException("monthYear", "Month (YYYY-MM) is required.");
        }
        try {
            YearMonth.parse(monthYear);
        } catch (DateTimeParseException e) {
            throw new InvalidTransactionException("monthYear", "Month must follow YYYY-MM format.");
        }
    }

    @Override
    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public long getUserId() {
        return userId;
    }

    public ExpenseCategory getCategory() {
        return category;
    }

    public String getMonthYear() {
        return monthYear;
    }

    public long getLimitPaise() {
        return limitPaise;
    }

    public void setLimitPaise(long limitPaise) {
        this.limitPaise = limitPaise;
    }

    public double getLimitRupees() {
        return limitPaise / 100.0;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
