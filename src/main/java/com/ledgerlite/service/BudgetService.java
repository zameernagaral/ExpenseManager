package com.ledgerlite.service;

import com.ledgerlite.enums.AlertLevel;
import com.ledgerlite.enums.ExpenseCategory;
import com.ledgerlite.enums.UserRole;
import com.ledgerlite.exception.BudgetExceededException;
import com.ledgerlite.exception.DatabaseOperationException;
import com.ledgerlite.exception.InvalidTransactionException;
import com.ledgerlite.model.Budget;
import com.ledgerlite.model.Transaction;
import com.ledgerlite.model.User;
import com.ledgerlite.repository.AppSettingsRepository;
import com.ledgerlite.repository.BudgetRepository;
import com.ledgerlite.repository.TransactionRepository;

import java.time.YearMonth;
import java.util.HashMap;
import java.util.List;
import java.util.Optional;

/**
 * Monthly category budget engine with threshold evaluation (SAFE, WARNING_80, EXCEEDED).
 * Demonstrates HashMap aggregation and autoboxing (Unit 3 Collections).
 * Owned by Member 2 (JDBC, Generics, Collections, I/O & Threads).
 */
public class BudgetService {

    public static final int DEFAULT_WARNING_THRESHOLD_PCT = 80;

    private final BudgetRepository budgetRepository;
    private final TransactionRepository transactionRepository;
    private final AppSettingsRepository settingsRepository;
    private final SessionManager sessionManager;

    public BudgetService(
            BudgetRepository budgetRepository,
            TransactionRepository transactionRepository,
            AppSettingsRepository settingsRepository,
            SessionManager sessionManager
    ) {
        this.budgetRepository = budgetRepository;
        this.transactionRepository = transactionRepository;
        this.settingsRepository = settingsRepository;
        this.sessionManager = sessionManager;
    }

    public record BudgetStatus(
            ExpenseCategory category,
            long limitPaise,
            long spentPaise,
            long remainingPaise,
            double utilizationPct,
            AlertLevel alertLevel,
            boolean hasBudget
    ) {
        public double limitRupees() {
            return limitPaise / 100.0;
        }

        public double spentRupees() {
            return spentPaise / 100.0;
        }

        public double remainingRupees() {
            return remainingPaise / 100.0;
        }
    }

    public Budget upsertBudget(ExpenseCategory category, YearMonth month, long limitPaise)
            throws InvalidTransactionException, DatabaseOperationException {
        User student = sessionManager.requireRole(UserRole.STUDENT);
        Budget budget = new Budget(student.getId(), category, month, limitPaise);
        budget.validate();
        return budgetRepository.upsert(budget);
    }

    /**
     * Evaluates all budgetable categories for a given month, returning a HashMap.
     */
    public HashMap<ExpenseCategory, BudgetStatus> evaluateMonthlyBudgets(YearMonth month)
            throws DatabaseOperationException {
        User student = sessionManager.requireRole(UserRole.STUDENT);
        return evaluateMonthlyBudgetsForUser(student.getId(), month);
    }

    /**
     * Internal user-scoped evaluation usable by BudgetMonitorThread without violating role guards.
     */
    public HashMap<ExpenseCategory, BudgetStatus> evaluateMonthlyBudgetsForUser(long userId, YearMonth month)
            throws DatabaseOperationException {
        sessionManager.requireOwnership(userId);
        int warningPct = settingsRepository.getIntOrDefault("warning_threshold_pct", DEFAULT_WARNING_THRESHOLD_PCT);
        List<Budget> budgets = budgetRepository.findByUserAndMonth(userId, month);
        List<Transaction> monthTxs = transactionRepository.findByUserAndMonth(userId, month);

        HashMap<ExpenseCategory, Long> limits = new HashMap<>();
        for (Budget b : budgets) {
            limits.put(b.getCategory(), b.getLimitPaise());
        }

        // Autoboxing Long accumulator per ExpenseCategory
        HashMap<ExpenseCategory, Long> spent = new HashMap<>();
        for (Transaction tx : monthTxs) {
            if (tx.signedAmountPaise() < 0L) {
                spent.merge(tx.getCategory(), tx.getAmountPaise(), Long::sum);
            }
        }

        HashMap<ExpenseCategory, BudgetStatus> result = new HashMap<>();
        for (ExpenseCategory category : ExpenseCategory.budgetableCategories()) {
            long limitPaise = limits.getOrDefault(category, 0L);
            long spentPaise = spent.getOrDefault(category, 0L);
            boolean hasBudget = limitPaise > 0L;
            long remainingPaise = hasBudget ? limitPaise - spentPaise : 0L;
            double pct = hasBudget ? (spentPaise * 100.0) / limitPaise : 0.0;
            AlertLevel level = hasBudget ? AlertLevel.fromUtilization(pct, warningPct) : AlertLevel.SAFE;
            result.put(category, new BudgetStatus(
                    category, limitPaise, spentPaise, remainingPaise, pct, level, hasBudget
            ));
        }
        return result;
    }

    /**
     * Checks whether saving/updating an expense would push its category over 100% of its monthly cap.
     */
    public void checkBudgetImpact(Transaction tx, Long excludeTxId)
            throws BudgetExceededException, DatabaseOperationException {
        sessionManager.requireOwnership(tx.getUserId());
        if (tx.signedAmountPaise() >= 0L) {
            return; // Income does not consume a spending budget
        }
        YearMonth month = YearMonth.from(tx.getTxDate());
        Optional<Budget> maybeBudget = budgetRepository.findByUserCategoryMonth(
                tx.getUserId(), tx.getCategory(), month
        );
        if (maybeBudget.isEmpty()) {
            return;
        }
        long limitPaise = maybeBudget.get().getLimitPaise();
        long currentSpent = transactionRepository.sumCategoryExpenseForMonth(
                tx.getUserId(), tx.getCategory(), month, excludeTxId
        );
        long projected = currentSpent + tx.getAmountPaise();
        if (projected > limitPaise) {
            throw new BudgetExceededException(tx.getCategory(), limitPaise, projected);
        }
    }
}
