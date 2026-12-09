package com.ledgerlite.model;

import com.ledgerlite.enums.ExpenseCategory;
import com.ledgerlite.enums.PaymentMode;
import com.ledgerlite.enums.TransactionType;
import com.ledgerlite.exception.InvalidTransactionException;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Locale;

/**
 * Recurring expense (e.g., hostel rent, mess fee, Wi-Fi bill) extending Expense.
 * Demonstrates multi-level inheritance, super() chaining, and method overriding.
 * Owned by Member 1 (Core OOP, Domain & Exceptions).
 */
public class RecurringExpense extends Expense {

    private int recurrenceDays;

    public RecurringExpense(
            Long id,
            long userId,
            ExpenseCategory category,
            PaymentMode paymentMode,
            long amountPaise,
            String note,
            LocalDate txDate,
            int recurrenceDays,
            Instant createdAt,
            Instant updatedAt,
            Instant deletedAt
    ) {
        super(id, userId, category, paymentMode, amountPaise, note, txDate, createdAt, updatedAt, deletedAt);
        this.recurrenceDays = recurrenceDays;
    }

    public RecurringExpense(
            long userId,
            ExpenseCategory category,
            PaymentMode paymentMode,
            long amountPaise,
            String note,
            LocalDate txDate,
            int recurrenceDays
    ) {
        this(null, userId, category, paymentMode, amountPaise, note, txDate, recurrenceDays, null, null, null);
    }

    @Override
    public TransactionType getType() {
        return TransactionType.RECURRING;
    }

    @Override
    public int getRecurrenceDays() {
        return recurrenceDays;
    }

    public void setRecurrenceDays(int recurrenceDays) {
        this.recurrenceDays = recurrenceDays;
    }

    public LocalDate nextDueDate() {
        return getTxDate() != null ? getTxDate().plusDays(recurrenceDays) : null;
    }

    @Override
    public void validate() throws InvalidTransactionException {
        super.validate();
        if (recurrenceDays < 1 || recurrenceDays > 366) {
            throw new InvalidTransactionException(
                    "recurrenceDays",
                    "Recurrence interval must be between 1 and 366 days."
            );
        }
    }

    @Override
    public String getSummaryLine() {
        return String.format(
                Locale.ROOT,
                "[RECURRING/%dd] %s · %s · -₹%.2f (%s)",
                recurrenceDays,
                getTxDate(),
                getCategory().getDisplayName(),
                getAmountRupees(),
                getNote()
        );
    }
}
