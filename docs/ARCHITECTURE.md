# LedgerLite — System Architecture

## Stack & Commands
- **Track:** Track 3 — Standalone Desktop Full-Stack + Admin (JavaFX 21 + Embedded SQLite).
- **Runtime & UI:** Java 21 LTS target bytecode (compatible with JDK 21–27), JavaFX 21 (`javafx-controls`, `javafx-fxml`, `javafx-graphics`), single stylesheet `resources/styles/monochrome-ledger.css`.
- **Backend & DB:** Pure Java OOP Service/Repository layers + SQLite (`org.xerial:sqlite-jdbc`) via `java.sql.*` JDBC (`PreparedStatement`, `setAutoCommit(false)`, `PRAGMA foreign_keys = ON`, WAL mode).
- **Auth & Security:** PBKDF2WithHmacSHA256 password hashing (per-user salt) + in-memory `SessionManager` + SQLite `sessions` table. Strict boot-time config validation (`AppConfig` crashes loudly on invalid/unwritable storage path).
- **Storage & Logging:** `~/.ledgerlite/ledgerlite.db`, `~/.ledgerlite/backups/` (max 5 rolling backups), `~/.ledgerlite/logs/app.log` (`java.util.logging`).
- **Approved Packages:** `org.openjfx:javafx-controls`, `org.openjfx:javafx-fxml`, `org.openjfx:javafx-graphics`, `org.xerial:sqlite-jdbc`, `org.junit.jupiter:junit-jupiter` (JUnit 5).
- **Commands:**
  - `DEV_CMD`: `mvn javafx:run` (supports `--seed` / `--reset` CLI args)
  - `BUILD_CMD`: `mvn clean compile`
  - `TEST_CMD`: `mvn test`
  - `VQL_CMD`: `mvn test -Dtest=*UiSmokeTest,*RoleIsolationTest` (headless/automated verification)

## System & Data-Flow Diagram
```mermaid
flowchart LR
  UI["JavaFX Views & CSS<br/>Login / Student / Admin"] --> CTRL["Controllers & SceneRouter<br/>Role-Isolated Navigation"]
  CTRL --> SVC["OOP Services<br/>Auth / Ledger / Budget / Analytics / Admin"]
  CTRL --> BG["Multithreaded Workers<br/>BudgetMonitor / CsvWorker / BackupWorker"]
  SVC --> REPO["GenericRepository &lt;T, ID&gt;<br/>JDBC PreparedStatement + ACID"]
  BG --> IO["Java Byte Streams<br/>BufferedInput/OutputStream"]
  REPO --> DB[("SQLite ~/.ledgerlite/ledgerlite.db<br/>FKs, Indexes, Soft Deletes")]
  IO --> FS["Local Filesystem<br/>CSV &amp; ~/.ledgerlite/backups/"]
```

## 3-Member Viva Package Ownership
- **Member 1 (Core OOP, Domain & Exceptions):** `com.ledgerlite.model` (`Transaction`, `Expense`, `RecurringExpense`, `Income`, `Budget`, `User`), `com.ledgerlite.enums` (`ExpenseCategory`, `PaymentMode`, `UserRole`, `AlertLevel`), `com.ledgerlite.exception` (`InvalidTransactionException`, `BudgetExceededException`, `AuthenticationException`, `DatabaseOperationException`), interfaces (`Exportable`, `Validatable`, `Identifiable` with `default`/`static`/`private` methods).
- **Member 2 (JDBC, Generics, Collections, I/O & Threads):** `com.ledgerlite.repository` (`GenericRepository<T, ID>`, SQLite repos, `DatabaseInitializer`), `com.ledgerlite.service` (`OperationResult<T>`, `Pair<K, V>`, `HashMap`/`TreeMap`/`LinkedList`/`TreeSet`/`Iterator`), `com.ledgerlite.io` (`CsvStreamHandler`), `com.ledgerlite.concurrent` (`BackgroundTaskManager`, `BudgetMonitorThread`, `DatabaseBackupWorker`).
- **Member 3 (JavaFX UI, CSS, Charts & Controllers):** `com.ledgerlite.ui` (`AppShell`, `SceneRouter`, `RunwayStrip`), `com.ledgerlite.controller` (`LoginController`, `StudentDashboardController`, `AdminConsoleController`), `resources/styles/monochrome-ledger.css`.

## SQLite Database Schema Plan
All tables enforce `PRIMARY KEY`, `FOREIGN KEY ... ON DELETE RESTRICT`, `NOT NULL`, `created_at`/`updated_at` ISO timestamps, and `deleted_at` soft deletes where applicable.
- `users (id, username UNIQUE, full_name, password_hash, password_salt, role CHECK('STUDENT','ADMIN'), monthly_allowance, is_active, consent_accepted_at, created_at, deleted_at)`
- `sessions (id, user_id FK, token UNIQUE, created_at, expires_at, revoked_at)`
- `transactions (id, user_id FK, type CHECK('EXPENSE','RECURRING','INCOME'), category, payment_mode, amount_paise, note, tx_date, recurrence_days, created_at, updated_at, deleted_at)` — Indexes: `(user_id, tx_date DESC)`, `(user_id, category, deleted_at)`
- `budgets (id, user_id FK, category, month_year, limit_paise, created_at, updated_at)` — `UNIQUE(user_id, category, month_year)`
- `app_settings (setting_key PRIMARY KEY, setting_value, updated_by FK, updated_at)`
- `legal_documents (slug PRIMARY KEY, title, body_markdown, updated_by FK, updated_at)`
- `data_deletion_requests (id, user_id FK, reason, status CHECK('PENDING','COMPLETED','DISMISSED'), requested_at, resolved_at)`
- `audit_logs (id, actor_user_id FK, action, entity_type, entity_id, details, created_at)` — Index: `(created_at DESC)`

## Service & Controller Contract (Desktop Equivalent of API)
| Domain | Operation | Role Guard | DB / Thread Behavior |
| :--- | :--- | :--- | :--- |
| **Auth** | `login(user, pass)` / `registerStudent(...)` / `logout()` | Public / Auth | PBKDF2 verify; returns `UserRole` for strict route dispatch; writes `sessions` & `audit_logs`. |
| **Ledger** | `addTransaction` / `updateTransaction` / `softDelete` / `undoLastDelete` / `filterTransactions` | `STUDENT` only | `PreparedStatement` ACID write; `LinkedList` undo stack; triggers `BudgetMonitorThread`. |
| **Budgets** | `upsertBudget` / `evaluateMonthlyBudgets(month)` | `STUDENT` only | Upsert on `UNIQUE(user_id, category, month_year)`; returns `HashMap<ExpenseCategory, BudgetStatus>`. |
| **Analytics** | `getMonthlySummary(month)` / `getDailyCumulative(month)` / `getActiveMonths()` | `STUDENT` only | `Iterator<Transaction>` traversal, `TreeMap<LocalDate, Double>`, `TreeSet<String>`. |
| **I/O** | `exportCsvAsync(file, list)` / `importCsvAsync(file)` | `STUDENT` only | Background `Thread` + `synchronized` file lock + `BufferedOutputStream`/`BufferedInputStream`. |
| **Admin** | `listUsers` / `toggleUserActive` / `updateSetting` / `updateLegalDoc` / `resetAndReseedDemo` / `backupDbAsync` | `ADMIN` only | Every mutation writes `audit_logs`; backup runs on `DatabaseBackupWorker`. |
