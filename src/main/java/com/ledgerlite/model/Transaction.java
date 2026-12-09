package com.ledgerlite.model;

import com.ledgerlite.enums.ExpenseCategory;
import com.ledgerlite.enums.PaymentMode;
import com.ledgerlite.enums.TransactionType;
import com.ledgerlite.exception.InvalidTransactionException;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Locale;
import java.util.Objects;

/**
 * Abstract base class for all ledger entries (Expense, RecurringExpense, Income).
 * Demonstrates inheritance, abstraction, encapsulation, polymorphism, and exact integer paise math.
 * Owned by Member 1 (Core OOP, Domain & Exceptions).
 */
public abstract class Transaction implements Identifiable<Long>, Validatable, Exportable {

    public static final int MAX_NOTE_LENGTH = 240;
    public static final long MAX_AMOUNT_PAISE = 100_000_000_00L; // ₹10 crore sanity ceiling

    private Long id;
    private long userId;
    private ExpenseCategory category;
    private PaymentMode paymentMode;
    private long amountPaise;
    private String note;
    private LocalDate txDate;
    private Instant createdAt;
    private Instant updatedAt;
    private Instant deletedAt;

    protected Transaction(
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
        this.id = id;
        this.userId = userId;
        this.category = category;
        this.paymentMode = paymentMode;
        this.amountPaise = amountPaise;
        this.note = note != null ? note.trim() : null;
        this.txDate = txDate;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
        this.deletedAt = deletedAt;
    }

    public abstract TransactionType getType();

    /**
     * Polymorphic cashflow impact: negative for expenses, positive for income.
     */
    public abstract long signedAmountPaise();

    /**
     * Polymorphic human-readable summary line.
     */
    public abstract String getSummaryLine();

    /**
     * Recurrence interval in days (0 for non-recurring transactions).
     */
    public int getRecurrenceDays() {
        return 0;
    }

    @Override
    public void validate() throws InvalidTransactionException {
        if (userId <= 0L) {
            throw new InvalidTransactionException("userId", "Transaction must belong to a valid user.");
        }
        Validatable.requirePositive(amountPaise, "amount");
        if (amountPaise > MAX_AMOUNT_PAISE) {
            throw new InvalidTransactionException("amount", "Amount exceeds maximum allowed limit.");
        }
        if (category == null) {
            throw new InvalidTransactionException("category", "Category is required.");
        }
        if (paymentMode == null) {
            throw new InvalidTransactionException("paymentMode", "Payment mode is required.");
        }
        Validatable.requireNonBlank(note, "note", MAX_NOTE_LENGTH);
        if (txDate == null) {
            throw new InvalidTransactionException("txDate", "Transaction date is required.");
        }
        if (txDate.isAfter(LocalDate.now())) {
            throw new InvalidTransactionException("txDate", "Transaction date cannot be in the future.");
        }
    }

    @Override
    public String toCsvRow() {
        String idStr = id != null ? String.valueOf(id) : "";
        String amountInr = String.format(Locale.ROOT, "%.2f", amountPaise / 100.0);
        String recurrenceStr = getRecurrenceDays() > 0 ? String.valueOf(getRecurrenceDays()) : "";
        return String.join(",",
                idStr,
                txDate != null ? txDate.toString() : "",
                getType().name(),
                category != null ? category.name() : "",
                paymentMode != null ? paymentMode.name() : "",
                amountInr,
                recurrenceStr,
                escapeCsv(note)
        );
    }

    public double getAmountRupees() {
        return amountPaise / 100.0;
    }

    public boolean isDeleted() {
        return deletedAt != null;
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

    public void setUserId(long userId) {
        this.userId = userId;
    }

    public ExpenseCategory getCategory() {
        return category;
    }

    public void setCategory(ExpenseCategory category) {
        this.category = category;
    }

    public PaymentMode getPaymentMode() {
        return paymentMode;
    }

    public void setPaymentMode(PaymentMode paymentMode) {
        this.paymentMode = paymentMode;
    }

    public long getAmountPaise() {
        return amountPaise;
    }

    public void setAmountPaise(long amountPaise) {
        this.amountPaise = amountPaise;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note != null ? note.trim() : null;
    }

    public LocalDate getTxDate() {
        return txDate;
    }

    public void setTxDate(LocalDate txDate) {
        this.txDate = txDate;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }

    public Instant getDeletedAt() {
        return deletedAt;
    }

    public void setDeletedAt(Instant deletedAt) {
        this.deletedAt = deletedAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Transaction that)) return false;
        return Objects.equals(id, that.id) && userId == that.userId
                && amountPaise == that.amountPaise && category == that.category
                && paymentMode == that.paymentMode && Objects.equals(note, that.note)
                && Objects.equals(txDate, that.txDate) && getType() == that.getType();
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, userId, getType(), category, paymentMode, amountPaise, note, txDate);
    }
}
