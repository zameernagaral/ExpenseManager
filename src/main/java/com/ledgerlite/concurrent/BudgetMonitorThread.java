package com.ledgerlite.concurrent;

import com.ledgerlite.enums.ExpenseCategory;
import com.ledgerlite.service.BudgetService;

import java.time.YearMonth;
import java.util.HashMap;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Background daemon Thread that recalculates monthly budget statuses whenever the ledger mutates.
 * Demonstrates Thread subclassing, synchronization, and graceful shutdown (Unit 4 Multithreading).
 * Owned by Member 2 (JDBC, Generics, Collections, I/O & Threads).
 */
public class BudgetMonitorThread extends Thread {

    private static final Logger LOGGER = Logger.getLogger(BudgetMonitorThread.class.getName());

    private record EvaluationRequest(long userId, YearMonth month) {
    }

    private final BudgetService budgetService;
    private final BlockingQueue<EvaluationRequest> queue = new LinkedBlockingQueue<>();
    private volatile boolean running = true;
    private volatile Consumer<HashMap<ExpenseCategory, BudgetService.BudgetStatus>> onEvaluated;

    public BudgetMonitorThread(BudgetService budgetService) {
        super("ledgerlite-budget-monitor");
        setDaemon(true);
        this.budgetService = budgetService;
    }

    public void setOnEvaluated(Consumer<HashMap<ExpenseCategory, BudgetService.BudgetStatus>> callback) {
        this.onEvaluated = callback;
    }

    public void requestEvaluation(long userId, YearMonth month) {
        if (running) {
            queue.offer(new EvaluationRequest(userId, month));
        }
    }

    public void shutdown() {
        running = false;
        interrupt();
    }

    @Override
    public void run() {
        while (running) {
            try {
                EvaluationRequest req = queue.take();
                HashMap<ExpenseCategory, BudgetService.BudgetStatus> statuses =
                        budgetService.evaluateMonthlyBudgetsForUser(req.userId(), req.month());
                Consumer<HashMap<ExpenseCategory, BudgetService.BudgetStatus>> cb = this.onEvaluated;
                if (cb != null) {
                    cb.accept(statuses);
                }
            } catch (InterruptedException e) {
                if (!running) {
                    Thread.currentThread().interrupt();
                    break;
                }
            } catch (Exception e) {
                com.ledgerlite.config.ErrorMonitor.capture(e);
                LOGGER.log(Level.WARNING, "BudgetMonitorThread evaluation error", e);
            }
        }
    }
}
