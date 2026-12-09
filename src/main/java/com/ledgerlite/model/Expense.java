package com.ledgerlite.model;

import com.ledgerlite.enums.ExpenseCategory;
import com.ledgerlite.enums.PaymentMode;
import com.ledgerlite.enums.TransactionType;
import com.ledgerlite.exception.InvalidTransactionException;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Locale;

/**
 * Standard one-time expense entry.
 * Owned by Member 1 (Core OOP, Domain & Exceptions).
 */
public class Expense extends Transaction {

    public Expense(
            Long id,
            long userId,
            ExpenseCategory category,
            PaymentMode paymentMode,
            long amountPaise,
            String note,
            LocalDate txDate,
            Instant createdAt,
            Instant updatedAt,
            Instant deletedAt
    ) {
        super(id, userId, category, paymentMode, amountPaise, note, txDate, createdAt, updatedAt, deletedAt);
    }

    public Expense(
            long userId,
            ExpenseCategory category,
            PaymentMode paymentMode,
            long amountPaise,
            String note,
            LocalDate txDate
    ) {
        this(null, userId, category, paymentMode, amountPaise, note, txDate, null, null, null);
    }

    @Override
    public TransactionType getType() {
        return TransactionType.EXPENSE;
    }

    @Override
    public long signedAmountPaise() {
        return -getAmountPaise();
    }

    @Override
    public void validate() throws InvalidTransactionException {
        super.validate();
        if (getCategory() == ExpenseCategory.ALLOWANCE) {
            throw new InvalidTransactionException("category", "Expenses must use an expense category, not Allowance.");
        }
    }

    @Override
    public String getSummaryLine() {
        return String.format(
                Locale.ROOT,
                "[EXPENSE] %s · %s · -₹%.2f (%s)",
                getTxDate(),
                getCategory().getDisplayName(),
                getAmountRupees(),
                getNote()
        );
    }
}
