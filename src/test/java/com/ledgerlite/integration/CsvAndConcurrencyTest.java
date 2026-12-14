package com.ledgerlite.integration;

import com.ledgerlite.concurrent.DatabaseBackupWorker;
import com.ledgerlite.config.AppConfig;
import com.ledgerlite.config.ServiceRegistry;
import com.ledgerlite.enums.ExpenseCategory;
import com.ledgerlite.enums.PaymentMode;
import com.ledgerlite.exception.DatabaseOperationException;
import com.ledgerlite.model.Expense;
import com.ledgerlite.model.Transaction;
import com.ledgerlite.service.BudgetService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class CsvAndConcurrencyTest {

    private ServiceRegistry bootstrapTemp(Path tempDir) throws Exception {
        AppConfig config = AppConfig.loadAndValidate(
                Map.of(),
                Map.of("LEDGERLITE_ENV", "development", "LEDGERLITE_HOME", tempDir.toString()),
                new Properties()
        );
        return ServiceRegistry.bootstrap(config);
    }

    @Test
    void csvExportImportRoundTripAndAtomicRollbackOnMalformedRow(@TempDir Path tempDir) throws Exception {
        ServiceRegistry reg = bootstrapTemp(tempDir);
        try {
            var auth = reg.getAuthService().login("aarav", "student123");
            long userId = auth.user().getId();

            // Add transaction with commas and quotes in note
            reg.getLedgerService().addTransaction(
                    new Expense(0L, ExpenseCategory.FOOD, PaymentMode.CASH, 12_500L, "Idli, \"Vada\" & Coffee", LocalDate.now()),
                    true
            );
            List<Transaction> before = reg.getLedgerService().filterTransactions(null);

            // Async CSV export via BackgroundTaskManager + join()
            Path csvFile = tempDir.resolve("export.csv");
            AtomicInteger exportedCount = new AtomicInteger(-1);
            AtomicReference<Throwable> exportErr = new AtomicReference<>();
            Thread exportThread = reg.getBackgroundTaskManager().exportCsvAsync(
                    csvFile, before, exportedCount::set, exportErr::set
            );
            exportThread.join(5_000);
            assertFalse(exportThread.isAlive());
            assertNull(exportErr.get());
            assertEquals(before.size(), exportedCount.get());
            assertTrue(Files.size(csvFile) > 0);

            // Re-import exported CSV cleanly
            AtomicReference<List<Transaction>> importedRef = new AtomicReference<>();
            AtomicReference<Throwable> importErr = new AtomicReference<>();
            Thread importThread = reg.getBackgroundTaskManager().importCsvAsync(
                    csvFile, userId, importedRef::set, importErr::set
            );
            importThread.join(5_000);
            assertNull(importErr.get());
            assertEquals(before.size(), importedRef.get().size());

            int countAfterValidImport = reg.getLedgerService().filterTransactions(null).size();

            // Malformed CSV (row 1 valid, row 2 negative amount) must fail & roll back atomically
            Path badCsv = tempDir.resolve("malformed.csv");
            String badContent = """
                    id,date,type,category,payment_mode,amount_inr,recurrence_days,note
                    ,2026-12-01,EXPENSE,FOOD,UPI,150.00,,Valid Row Should Roll Back
                    ,2026-12-02,EXPENSE,FOOD,UPI,-99.00,,Invalid Negative Row
                    """;
            Files.writeString(badCsv, badContent, StandardCharsets.UTF_8);

            assertThrows(DatabaseOperationException.class,
                    () -> reg.getCsvStreamHandler().importTransactions(badCsv, userId));

            // Force a second-row FK failure after SQLite has actually inserted the first row.
            var repo = new com.ledgerlite.repository.TransactionRepository(reg.getConnectionManager());
            var valid = new Expense(userId, ExpenseCategory.FOOD, PaymentMode.UPI, 100, "Lunch", LocalDate.now());
            var orphan = new Expense(99999L, ExpenseCategory.FOOD, PaymentMode.UPI, 100, "Dinner", LocalDate.now());
            assertThrows(DatabaseOperationException.class, () -> repo.saveAllAtomic(List.of(valid, orphan)));

            // Row count must be unchanged (zero partial writes)
            assertEquals(countAfterValidImport, reg.getLedgerService().filterTransactions(null).size());
        } finally {
            reg.shutdown();
        }
    }

    @Test
    void backupWorkerEnforcesRollingFiveBackupRetentionAndBudgetMonitorRuns(@TempDir Path tempDir) throws Exception {
        ServiceRegistry reg = bootstrapTemp(tempDir);
        try {
            assertThrows(com.ledgerlite.exception.UnauthorizedRoleException.class,
                    () -> reg.getBackgroundTaskManager().backupDatabaseAsync(null, null));
            reg.getAuthService().login("admin", "admin123");
            // Trigger 7 backups sequentially (with tiny pause for unique millisecond filenames)
            for (int i = 0; i < 7; i++) {
                AtomicReference<Path> created = new AtomicReference<>();
                AtomicReference<Throwable> err = new AtomicReference<>();
                Thread t = reg.getBackgroundTaskManager().backupDatabaseAsync(created::set, err::set);
                t.join(5_000);
                assertNull(err.get());
                assertNotNull(created.get());
                assertTrue(Files.isRegularFile(created.get()));
                Thread.sleep(15);
            }

            long backupFiles = Files.list(reg.getConfig().getBackupDir())
                    .filter(p -> p.getFileName().toString().startsWith("ledgerlite-backup-"))
                    .count();
            assertEquals(DatabaseBackupWorker.MAX_ROLLING_BACKUPS, backupFiles);

            // Verify BudgetMonitorThread notifies listener when student adds a transaction
            CountDownLatch latch = new CountDownLatch(1);
            AtomicReference<HashMap<ExpenseCategory, BudgetService.BudgetStatus>> callbackResult = new AtomicReference<>();
            reg.getAuthService().logout();
            reg.getBackgroundTaskManager().getBudgetMonitorThread().setOnEvaluated(map -> {
                callbackResult.set(map);
                latch.countDown();
            });

            reg.getAuthService().login("aarav", "student123");
            reg.getLedgerService().addTransaction(
                    new Expense(0L, ExpenseCategory.TRANSPORT, PaymentMode.UPI, 5_000L, "Metro ticket", LocalDate.now()),
                    true
            );
            assertTrue(latch.await(5, TimeUnit.SECONDS), "BudgetMonitorThread should evaluate on ledger mutation");
            assertNotNull(callbackResult.get());
            assertTrue(callbackResult.get().containsKey(ExpenseCategory.TRANSPORT));
        } finally {
            reg.shutdown();
        }
    }

    @Test
    void validatesCsvBeforeWritingAndGuardsSpreadsheetCells(@TempDir Path dir) throws Exception {
        var reg = bootstrapTemp(dir);
        try {
            long id = reg.getAuthService().login("aarav", "student123").user().getId();
            Path csv = dir.resolve("input.csv");
            var handler = reg.getCsvStreamHandler();
            for (String bad : List.of("binary" + (char) 0, "x".repeat(5 * 1024 * 1024 + 1),
                    ",2025-01-01,EXPENSE,FOOD,UPI,1e9999999,,note",
                    ",2025-01-01,EXPENSE,FOOD,UPI,10,,\"open")) {
                Files.writeString(csv, bad);
                assertThrows(DatabaseOperationException.class, () -> handler.importTransactions(csv, id));
            }
            var tx = new Expense(id, ExpenseCategory.FOOD, PaymentMode.UPI, 100, "=1+1", LocalDate.now());
            handler.exportTransactions(csv, List.of(tx));
            assertTrue(Files.readString(csv).contains("'=1+1"));
            tx.setUserId(id + 1);
            assertThrows(com.ledgerlite.exception.UnauthorizedRoleException.class,
                    () -> handler.exportTransactions(csv, List.of(tx)));
        } finally {
            reg.shutdown();
        }
    }

    @Test
    void shutdownWaitsForBudgetMonitor(@TempDir Path dir) throws Exception {
        var reg = bootstrapTemp(dir);
        var monitor = reg.getBackgroundTaskManager().getBudgetMonitorThread();
        var evaluationStarted = new CountDownLatch(1);
        var shutdownRequested = new CountDownLatch(1);
        var finishEvaluation = new java.util.concurrent.CompletableFuture<Void>();
        try (var executor = java.util.concurrent.Executors.newSingleThreadExecutor()) {
            long userId = reg.getAuthService().login("aarav", "student123").user().getId();
            monitor.setOnEvaluated(statuses -> {
                evaluationStarted.countDown();
                try {
                    new CountDownLatch(1).await();
                } catch (InterruptedException ignored) {
                    shutdownRequested.countDown();
                    finishEvaluation.join();
                }
            });
            monitor.requestEvaluation(userId, java.time.YearMonth.now());
            try {
                assertTrue(evaluationStarted.await(5, TimeUnit.SECONDS));
                var shutdown = executor.submit(reg::shutdown);
                assertTrue(shutdownRequested.await(5, TimeUnit.SECONDS));
                assertThrows(java.util.concurrent.TimeoutException.class,
                        () -> shutdown.get(100, TimeUnit.MILLISECONDS));
                finishEvaluation.complete(null);
                shutdown.get(5, TimeUnit.SECONDS);
                assertFalse(monitor.isAlive());
            } finally {
                finishEvaluation.complete(null);
            }
        } finally {
            reg.shutdown();
        }
    }

    @Test
    void concurrentWritesPreserveRowsAndRejectStaleEdits(@TempDir Path dir) throws Exception {
        var reg = bootstrapTemp(dir);
        try (var pool = java.util.concurrent.Executors.newFixedThreadPool(4)) {
            long userId = reg.getAuthService().login("aarav", "student123").user().getId();
            var ledger = reg.getLedgerService();
            int initial = ledger.filterTransactions(null).size();
            var writes = new java.util.ArrayList<java.util.concurrent.Future<Transaction>>();
            for (int i = 0; i < 24; i++) {
                writes.add(pool.submit(() -> ledger.addTransaction(new Expense(userId + 1,
                        ExpenseCategory.FOOD, PaymentMode.UPI, 100, "Lunch", LocalDate.now()), true)));
            }
            for (var write : writes) assertEquals(userId, write.get(10, TimeUnit.SECONDS).getUserId());
            assertEquals(initial + 24, ledger.filterTransactions(null).size());
            var first = ledger.filterTransactions(null).getFirst();
            var stale = ledger.filterTransactions(null).getFirst();
            first.setNote("Updated");
            ledger.updateTransaction(first, true);
            assertThrows(com.ledgerlite.exception.InvalidTransactionException.class,
                    () -> ledger.updateTransaction(stale, true));
            Long cursor = null;
            var ids = new java.util.HashSet<Long>();
            for (;;) {
                var page = ledger.filterTransactions(new com.ledgerlite.service.LedgerService.TransactionFilter(
                        null, null, null, null, null, cursor, 5));
                if (page.isEmpty()) break;
                for (var tx : page) assertTrue(ids.add(tx.getId()));
                cursor = page.getLast().getId();
            }
            assertEquals(initial + 24, ids.size());
        } finally {
            reg.shutdown();
        }
    }
}
