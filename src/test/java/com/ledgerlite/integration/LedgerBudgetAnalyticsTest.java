package com.ledgerlite.integration;

import com.ledgerlite.config.AppConfig;
import com.ledgerlite.config.ServiceRegistry;
import com.ledgerlite.enums.AlertLevel;
import com.ledgerlite.enums.ExpenseCategory;
import com.ledgerlite.enums.PaymentMode;
import com.ledgerlite.exception.BudgetExceededException;
import com.ledgerlite.model.Expense;
import com.ledgerlite.model.Transaction;
import com.ledgerlite.service.AnalyticsService;
import com.ledgerlite.service.BudgetService;
import com.ledgerlite.service.LedgerService;
import com.ledgerlite.service.OperationResult;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.TreeMap;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.*;

class LedgerBudgetAnalyticsTest {

    private ServiceRegistry bootstrapTemp(Path tempDir) throws Exception {
        AppConfig config = AppConfig.loadAndValidate(
                Map.of(),
                Map.of("LEDGERLITE_ENV", "development", "LEDGERLITE_HOME", tempDir.toString()),
                new Properties()
        );
        return ServiceRegistry.bootstrap(config);
    }

    @Test
    void crudFilterSoftDeleteUndoAndBudgetExceededFlow(@TempDir Path tempDir) throws Exception {
        ServiceRegistry reg = bootstrapTemp(tempDir);
        try {
            reg.getAuthService().login("aarav", "student123");
            YearMonth currentMonth = YearMonth.now();

            // Set tight budget of ₹500 for ENTERTAINMENT (seeded spend is ₹380 -> 76%)
            reg.getBudgetService().upsertBudget(ExpenseCategory.ENTERTAINMENT, currentMonth, 50_000L);

            // Adding ₹200 pushes total to ₹580 > ₹500 -> must throw BudgetExceededException
            Expense overBudget = new Expense(0L, ExpenseCategory.ENTERTAINMENT, PaymentMode.UPI,
                    20_000L, "Concert ticket", LocalDate.now());
            BudgetExceededException ex = assertThrows(
                    BudgetExceededException.class,
                    () -> reg.getLedgerService().addTransaction(overBudget, false)
            );
            assertEquals(ExpenseCategory.ENTERTAINMENT, ex.getCategory());
            assertEquals(8_000L, ex.getOveragePaise());

            // Saving with allowBudgetOverride=true succeeds
            Transaction saved = reg.getLedgerService().addTransaction(overBudget, true);
            assertNotNull(saved.getId());

            // Filter by keyword + category
            List<Transaction> filtered = reg.getLedgerService().filterTransactions(
                    new LedgerService.TransactionFilter(
                            ExpenseCategory.ENTERTAINMENT, null, null, null, "concert", null, 20
                    )
            );
            assertEquals(1, filtered.size());

            // Soft-delete pushes onto LinkedList undo stack
            assertTrue(reg.getLedgerService().softDelete(saved.getId()));
            assertEquals(1, reg.getLedgerService().getUndoStackSize());
            assertTrue(reg.getLedgerService().filterTransactions(
                    new LedgerService.TransactionFilter(null, null, null, null, "concert", null, 20)
            ).isEmpty());

            // Undo Delete restores transaction cleanly
            OperationResult<Transaction> restored = reg.getLedgerService().undoLastDelete();
            assertTrue(restored.isSuccess());
            assertEquals(0, reg.getLedgerService().getUndoStackSize());
            assertEquals(1, reg.getLedgerService().filterTransactions(
                    new LedgerService.TransactionFilter(null, null, null, null, "concert", null, 20)
            ).size());

            // Evaluate budgets & analytics
            HashMap<ExpenseCategory, BudgetService.BudgetStatus> statuses =
                    reg.getBudgetService().evaluateMonthlyBudgets(currentMonth);
            assertEquals(AlertLevel.EXCEEDED, statuses.get(ExpenseCategory.ENTERTAINMENT).alertLevel());

            AnalyticsService.MonthlySummary summary = reg.getAnalyticsService().getMonthlySummary(currentMonth);
            assertTrue(summary.totalExpensePaise() > 0L);
            assertTrue(summary.daysRemainingInMonth() >= 1);

            TreeMap<LocalDate, Long> cumulative = reg.getAnalyticsService().getDailyCumulative(currentMonth);
            assertFalse(cumulative.isEmpty());
            long prev = 0L;
            for (long val : cumulative.values()) {
                assertTrue(val >= prev, "Daily cumulative spending must be monotonically non-decreasing");
                prev = val;
            }

            TreeSet<String> activeMonths = reg.getAnalyticsService().getActiveMonths();
            assertTrue(activeMonths.size() >= 2);
            assertTrue(activeMonths.contains(currentMonth.toString()));
            assertTrue(activeMonths.contains(currentMonth.minusMonths(1).toString()));
        } finally {
            reg.shutdown();
        }
    }
}
