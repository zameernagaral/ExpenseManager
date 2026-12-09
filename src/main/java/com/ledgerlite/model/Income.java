package com.ledgerlite.model;

import com.ledgerlite.enums.ExpenseCategory;
import com.ledgerlite.enums.PaymentMode;
import com.ledgerlite.enums.TransactionType;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Locale;

/**
 * Positive cash inflow (monthly allowance, stipend, scholarship, refund).
 * Owned by Member 1 (Core OOP, Domain & Exceptions).
 */
public class Income extends Transaction {

    public Income(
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
        super(id, userId, category != null ? category : ExpenseCategory.ALLOWANCE,
                paymentMode, amountPaise, note, txDate, createdAt, updatedAt, deletedAt);
    }

    public Income(
            long userId,
            PaymentMode paymentMode,
            long amountPaise,
            String note,
            LocalDate txDate
    ) {
        this(null, userId, ExpenseCategory.ALLOWANCE, paymentMode, amountPaise, note, txDate, null, null, null);
    }

    @Override
    public TransactionType getType() {
        return TransactionType.INCOME;
    }

    @Override
    public long signedAmountPaise() {
        return getAmountPaise();
    }

    @Override
    public String getSummaryLine() {
        return String.format(
                Locale.ROOT,
                "[INCOME] %s · %s · +₹%.2f (%s)",
                getTxDate(),
                getCategory().getDisplayName(),
                getAmountRupees(),
                getNote()
        );
    }
}
