package com.ledgerlite.service;

import com.ledgerlite.enums.ExpenseCategory;
import com.ledgerlite.enums.UserRole;
import com.ledgerlite.exception.DatabaseOperationException;
import com.ledgerlite.model.Transaction;
import com.ledgerlite.model.User;
import com.ledgerlite.repository.TransactionRepository;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Analytics & Monthly Runway calculation engine.
 * Explicitly demonstrates Iterator<Transaction>, HashMap, TreeMap, and TreeSet (Unit 3 Collections).
 * Owned by Member 2 (JDBC, Generics, Collections, I/O & Threads).
 */
public class AnalyticsService {

    private final TransactionRepository transactionRepository;
    private final BudgetService budgetService;
    private final SessionManager sessionManager;

    public AnalyticsService(
            TransactionRepository transactionRepository,
            BudgetService budgetService,
            SessionManager sessionManager
    ) {
        this.transactionRepository = transactionRepository;
        this.budgetService = budgetService;
        this.sessionManager = sessionManager;
    }

    public record MonthlySummary(
            YearMonth month,
            long totalIncomePaise,
            long totalExpensePaise,
            long netBalancePaise,
            long monthlyAllowancePaise,
            long remainingAllowancePaise,
            int daysRemainingInMonth,
            long dailyRunwayPaise,
            int transactionCount,
            HashMap<ExpenseCategory, Long> categorySpendPaise,
            HashMap<ExpenseCategory, BudgetService.BudgetStatus> budgetStatuses
    ) {
        public double totalIncomeRupees() {
            return totalIncomePaise / 100.0;
        }

        public double totalExpenseRupees() {
            return totalExpensePaise / 100.0;
        }

        public double netBalanceRupees() {
            return netBalancePaise / 100.0;
        }

        public double dailyRunwayRupees() {
            return dailyRunwayPaise / 100.0;
        }
    }

    public MonthlySummary getMonthlySummary(YearMonth month) throws DatabaseOperationException {
        User student = sessionManager.requireRole(UserRole.STUDENT);
        List<Transaction> txs = transactionRepository.findByUserAndMonth(student.getId(), month);

        long totalIncome = 0L;
        long totalExpense = 0L;
        HashMap<ExpenseCategory, Long> categoryTotals = new HashMap<>();

        // Explicit Iterator<Transaction> traversal (Unit 3 syllabus requirement)
        Iterator<Transaction> it = txs.iterator();
        while (it.hasNext()) {
            Transaction tx = it.next();
            long signed = tx.signedAmountPaise();
            if (signed >= 0L) {
                totalIncome += signed;
            } else {
                long amt = tx.getAmountPaise();
                totalExpense += amt;
                categoryTotals.merge(tx.getCategory(), amt, Long::sum);
            }
        }

        long effectiveAllowance = student.getMonthlyAllowancePaise() > 0L
                ? student.getMonthlyAllowancePaise()
                : totalIncome;
        long remainingAllowance = effectiveAllowance - totalExpense;
        int daysRemaining = computeDaysRemaining(month, LocalDate.now());
        long dailyRunway = daysRemaining > 0 ? Math.max(0L, remainingAllowance) / daysRemaining : 0L;

        HashMap<ExpenseCategory, BudgetService.BudgetStatus> budgets =
                budgetService.evaluateMonthlyBudgetsForUser(student.getId(), month);

        return new MonthlySummary(
                month,
                totalIncome,
                totalExpense,
                totalIncome - totalExpense,
                effectiveAllowance,
                remainingAllowance,
                daysRemaining,
                dailyRunway,
                txs.size(),
                categoryTotals,
                budgets
        );
    }

    /**
     * Returns chronologically sorted daily cumulative spending for a month using TreeMap.
     */
    public TreeMap<LocalDate, Long> getDailyCumulative(YearMonth month) throws DatabaseOperationException {
        User student = sessionManager.requireRole(UserRole.STUDENT);
        List<Transaction> txs = transactionRepository.findByUserAndMonth(student.getId(), month);

        TreeMap<LocalDate, Long> dailySpend = new TreeMap<>();
        Iterator<Transaction> it = txs.iterator();
        while (it.hasNext()) {
            Transaction tx = it.next();
            if (tx.signedAmountPaise() < 0L) {
                dailySpend.merge(tx.getTxDate(), tx.getAmountPaise(), Long::sum);
            }
        }

        TreeMap<LocalDate, Long> cumulative = new TreeMap<>();
        long running = 0L;
        for (var entry : dailySpend.entrySet()) {
            running += entry.getValue();
            cumulative.put(entry.getKey(), running);
        }
        return cumulative;
    }

    /**
     * Returns sorted distinct active months (YYYY-MM) using TreeSet, always including current month.
     */
    public TreeSet<String> getActiveMonths() throws DatabaseOperationException {
        User student = sessionManager.requireRole(UserRole.STUDENT);
        TreeSet<String> months = transactionRepository.findActiveMonths(student.getId());
        months.add(YearMonth.now().toString());
        return months;
    }

    static int computeDaysRemaining(YearMonth month, LocalDate today) {
        YearMonth current = YearMonth.from(today);
        if (month.isBefore(current)) {
            return 0;
        }
        if (month.isAfter(current)) {
            return month.lengthOfMonth();
        }
        return Math.max(1, month.lengthOfMonth() - today.getDayOfMonth() + 1);
    }
}
