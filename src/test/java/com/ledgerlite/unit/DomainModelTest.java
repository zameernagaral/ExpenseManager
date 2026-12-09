package com.ledgerlite.unit;

import com.ledgerlite.enums.AlertLevel;
import com.ledgerlite.enums.ExpenseCategory;
import com.ledgerlite.enums.PaymentMode;
import com.ledgerlite.enums.TransactionType;
import com.ledgerlite.exception.InvalidTransactionException;
import com.ledgerlite.model.Expense;
import com.ledgerlite.model.Exportable;
import com.ledgerlite.model.Income;
import com.ledgerlite.model.RecurringExpense;
import com.ledgerlite.model.Transaction;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class DomainModelTest {

    @Test
    void polymorphicTransactionsComputeSignedCashflowAndSummaries() throws Exception {
        LocalDate today = LocalDate.now();
        Transaction expense = new Expense(1L, ExpenseCategory.FOOD, PaymentMode.UPI, 25_000L, "Canteen lunch", today);
        Transaction recurring = new RecurringExpense(1L, ExpenseCategory.RENT, PaymentMode.UPI, 450_000L, "PG rent", today, 30);
        Transaction income = new Income(1L, PaymentMode.BANK_TRANSFER, 1_200_000L, "Allowance", today);

        List<Transaction> entries = List.of(expense, recurring, income);
        long net = 0L;
        for (Transaction tx : entries) {
            tx.validate();
            net += tx.signedAmountPaise();
        }

        assertEquals(725_000L, net);
        assertEquals(TransactionType.EXPENSE, expense.getType());
        assertEquals(TransactionType.RECURRING, recurring.getType());
        assertEquals(TransactionType.INCOME, income.getType());
        assertTrue(recurring.getSummaryLine().contains("RECURRING/30d"));
        assertTrue(income.getSummaryLine().contains("+₹12000.00"));
    }

    @Test
    void rejectsNegativeZeroFutureDateAndBlankNote() {
        LocalDate today = LocalDate.now();

        Expense negative = new Expense(1L, ExpenseCategory.FOOD, PaymentMode.CASH, -500L, "Bad", today);
        assertThrows(InvalidTransactionException.class, negative::validate);

        Expense zero = new Expense(1L, ExpenseCategory.FOOD, PaymentMode.CASH, 0L, "Zero", today);
        assertThrows(InvalidTransactionException.class, zero::validate);

        Expense future = new Expense(1L, ExpenseCategory.FOOD, PaymentMode.CASH, 500L, "Future", today.plusDays(1));
        assertThrows(InvalidTransactionException.class, future::validate);

        Expense blankNote = new Expense(1L, ExpenseCategory.FOOD, PaymentMode.CASH, 500L, "   ", today);
        assertThrows(InvalidTransactionException.class, blankNote::validate);

        RecurringExpense badCycle = new RecurringExpense(1L, ExpenseCategory.RENT, PaymentMode.UPI, 10_000L, "Rent", today, 0);
        assertThrows(InvalidTransactionException.class, badCycle::validate);
        assertFalse(badCycle.isValid());
    }

    @Test
    void rfc4180CsvEscapesCommasAndQuotes() {
        Expense tx = new Expense(1L, ExpenseCategory.FOOD, PaymentMode.UPI, 14_500L, "Dosa, \"Special\" Chai", LocalDate.of(2026, 12, 1));
        tx.setId(42L);
        String row = tx.toCsvRow();

        assertEquals("id,date,type,category,payment_mode,amount_inr,recurrence_days,note", Exportable.csvHeader());
        assertTrue(row.endsWith(",\"Dosa, \"\"Special\"\" Chai\""));
        assertTrue(tx.isPersisted());
    }

    @Test
    void alertLevelThresholdsClassifyCorrectly() {
        assertEquals(AlertLevel.SAFE, AlertLevel.fromUtilization(79.9, 80));
        assertEquals(AlertLevel.WARNING_80, AlertLevel.fromUtilization(80.0, 80));
        assertEquals(AlertLevel.EXCEEDED, AlertLevel.fromUtilization(100.0, 80));
        assertEquals(AlertLevel.EXCEEDED, AlertLevel.fromUtilization(125.0, 80));
    }
}
