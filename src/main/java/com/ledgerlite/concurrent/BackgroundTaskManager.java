package com.ledgerlite.concurrent;

import com.ledgerlite.io.CsvStreamHandler;
import com.ledgerlite.model.Transaction;
import com.ledgerlite.repository.DatabaseConnectionManager;
import com.ledgerlite.service.BudgetService;

import com.ledgerlite.service.SessionManager;
import com.ledgerlite.enums.UserRole;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;

/**
 * Coordinates background worker threads (BudgetMonitorThread, CSV I/O threads, DatabaseBackupWorker).
 * Exposes Thread handles so callers and tests can inspect isAlive() and call join().
 * Owned by Member 2 (JDBC, Generics, Collections, I/O & Threads).
 */
public final class BackgroundTaskManager {

    private final BudgetMonitorThread budgetMonitorThread;
    private final CsvStreamHandler csvStreamHandler;
    private final DatabaseConnectionManager connectionManager;
    private final Path backupDir;
    private final SessionManager sessions;

    public BackgroundTaskManager(
            BudgetService budgetService,
            CsvStreamHandler csvStreamHandler,
            DatabaseConnectionManager connectionManager,
            Path backupDir, SessionManager sessions
    ) {
        this.sessions = sessions;
        this.budgetMonitorThread = new BudgetMonitorThread(budgetService);
        this.csvStreamHandler = csvStreamHandler;
        this.connectionManager = connectionManager;
        this.backupDir = backupDir;
    }

    public synchronized void start() {
        if (!budgetMonitorThread.isAlive()) {
            budgetMonitorThread.start();
        }
    }

    public BudgetMonitorThread getBudgetMonitorThread() {
        return budgetMonitorThread;
    }

    public Thread exportCsvAsync(
            Path targetFile,
            List<Transaction> transactions,
            Consumer<Integer> onSuccess,
            Consumer<Throwable> onFailure
    ) {
        Thread worker = new Thread(() -> {
            try {
                int count = csvStreamHandler.exportTransactions(targetFile, transactions);
                if (onSuccess != null) {
                    onSuccess.accept(count);
                }
            } catch (Throwable t) {
                com.ledgerlite.config.ErrorMonitor.capture(t);
                if (onFailure != null) {
                    onFailure.accept(t);
                }
            }
        }, "ledgerlite-csv-export");
        worker.setDaemon(true);
        worker.start();
        return worker;
    }

    public Thread importCsvAsync(
            Path sourceFile,
            long userId,
            Consumer<List<Transaction>> onSuccess,
            Consumer<Throwable> onFailure
    ) {
        Thread worker = new Thread(() -> {
            try {
                List<Transaction> imported = csvStreamHandler.importTransactions(sourceFile, userId);
                if (onSuccess != null) {
                    onSuccess.accept(imported);
                }
            } catch (Throwable t) {
                com.ledgerlite.config.ErrorMonitor.capture(t);
                if (onFailure != null) {
                    onFailure.accept(t);
                }
            }
        }, "ledgerlite-csv-import");
        worker.setDaemon(true);
        worker.start();
        return worker;
    }

    public Thread backupDatabaseAsync(Consumer<Path> onSuccess, Consumer<Throwable> onFailure) {
        sessions.requireRole(UserRole.ADMIN);
        DatabaseBackupWorker runnable = new DatabaseBackupWorker(connectionManager, backupDir, onSuccess, onFailure);
        Thread worker = new Thread(runnable, "ledgerlite-db-backup");
        worker.setDaemon(true);
        worker.start();
        return worker;
    }

    public void shutdown() {
        budgetMonitorThread.shutdown();
        if (Thread.currentThread() == budgetMonitorThread) {
            return;
        }

        // Wait for in-flight SQLite reads to close before callers clean up storage.
        boolean interrupted = false;
        try {
            while (budgetMonitorThread.isAlive()) {
                try {
                    budgetMonitorThread.join();
                } catch (InterruptedException e) {
                    interrupted = true;
                }
            }
        } finally {
            if (interrupted) {
                Thread.currentThread().interrupt();
            }
        }
    }
}
