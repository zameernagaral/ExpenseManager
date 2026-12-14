# LedgerLite viva cross-reference

Working map based on the repository examples. Java paths start at `src/main/java/com/ledgerlite/`.

| Unit | Demonstration | Verification |
|---|---|---|
| 1 | Trace construction and validation in `model/Transaction.java` and `model/Expense.java`. | DomainModelTest |
| 2 | Compare overrides in `model/Income.java` and `model/RecurringExpense.java`. Follow `exception/BudgetExceededException.java` to the confirmation handler. | LedgerBudgetAnalyticsTest |
| 3 | Follow typed CRUD in `repository/GenericRepository.java` and Iterator, TreeMap and TreeSet in `service/AnalyticsService.java`. | LedgerBudgetAnalyticsTest |
| 4 | Trace buffered file I/O in `io/CsvStreamHandler.java`, worker coordination and synchronized backup in `concurrent/DatabaseBackupWorker.java`. | CsvAndConcurrencyTest |
| 5 | Trace JavaFX role routing in `ui/SceneRouter.java` and JDBC transactions in `repository/TransactionRepository.java`. | RoleIsolationTest, DatabaseMigrationTest |
