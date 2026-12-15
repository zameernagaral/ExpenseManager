# LedgerLite college project report source

**Suggested title** — LedgerLite — A Personal Expense and Budget Manager for Students

**Repository** — ExpenseManager

**Submission details** — [College], [Department], [Course], [Academic year], [Team members and roll numbers], [Project guide]

## Prompt to paste into an AI report generator

> Write a college software project report titled “LedgerLite — A Personal Expense and Budget Manager for Students” using this Markdown document as the factual source. Follow the college template if I provide one. Otherwise, include a cover page, abstract, table of contents, introduction, requirements, system design, implementation, testing, limitations, future scope, conclusion, and references. Use formal, clear language. Include a role comparison, a system architecture diagram, a simplified ER diagram, a test case table, and captioned screenshot placeholders. Retain placeholders for unknown submission details and measured results. Distinguish documented test coverage from observed test results, and label the worked example as illustrative. Cite the supplied repository files and only include external references that I provide or that you verify. Keep planned features in Future Scope.

## Abstract material

LedgerLite is a standalone JavaFX desktop application that helps students track income and spending against a monthly allowance. It lets students categorize transactions, set monthly category budgets, see how much they can spend per day, review spending charts, and exchange transactions through CSV. A separate administrator workspace supports account management, app settings, audit review, and local database backup. The application stores data in embedded SQLite through JDBC. It demonstrates object-oriented Java, relational design, collections, exception handling, byte-stream file I/O, and background processing in a single application.

## Problem, objectives, and scope

Students often have to reconcile spending across cash, UPI, card, and bank transfer. A record of individual payments helps answer what was spent, while monthly totals and category limits help answer how much remains. The project brings these tasks together in a local ledger.

- Record income and expenses with an amount, payment mode, note, and date. Expenses have a spending category.
- Track category limits by month and give the student feedback before an entry would take spending over a limit.
- Summarize recorded income, expenses, and the amount available per remaining day.
- Search transaction notes, filter by category, recover a recent deletion, and import or export CSV data.
- Give administrators a separate workspace for maintaining the application and safeguarding its local database.
- Support persistence across launches, input validation, role-based access, and responsive file operations.

| Actor | Main screens | Implemented activities |
| --- | --- | --- |
| Visitor | Login and registration | Sign in, register a student account, and read legal information. Development builds offer seeded demo accounts. |
| Student | Overview, Transactions, Budgets, Analytics | Add income and expenses, search and filter, delete and undo in the current session, exchange CSV, set category limits, and review monthly spending. |
| Administrator | Users, App Settings, Audit Logs, Database | Create and activate or deactivate student accounts, manage the deletion-request queue, change settings and legal documents, review audit events, check database health, and create backups. Development mode includes a demo-data reset. |

The domain and service layers support a recurring expense record with an interval and transaction updates. The Transactions screen exposes manual income and expense entry, deletion, and undo. Automatic recurring entries and an edit form are candidates for future work.

## Technology and architecture

| Technology | Project use |
| --- | --- |
| Java 21 | Language and Maven compiler target |
| JavaFX 21.0.5 and CSS | Desktop screens, forms, navigation, tables, and charts |
| SQLite through Xerial JDBC 3.47.1.0 | Embedded database and prepared SQL statements |
| Maven | Dependency management, compilation, app launch, and tests |
| JUnit Jupiter 5.11.4 | Unit, integration, and JavaFX UI checks |

Versions come from the checked-in `pom.xml`.

Use this diagram as an architecture figure. The layers run inside the desktop application.

```mermaid
flowchart LR
    U["Student or admin"] --> V["JavaFX views and SceneRouter"]
    V --> S["Auth, Ledger, Budget, Analytics and Admin services"]
    S --> R["Repositories via JDBC"]
    R --> D[("Local SQLite database")]
    V --> W["BackgroundTaskManager"]
    S -->|Queue budget evaluation| W
    W --> C["CSV stream handler"]
    C --> R
    C --> F["Local CSV files"]
    W --> B["DatabaseBackupWorker"]
    B --> D
    B --> P["Local backup snapshots"]
```

| Implementation area | Repository evidence |
| --- | --- |
| Application boot and wiring | `MainApp.java`, `config/AppConfig.java`, `config/ServiceRegistry.java` |
| Role-based navigation and authentication | `ui/SceneRouter.java`, `service/AuthService.java`, `service/SessionManager.java`, `service/PasswordHasher.java` |
| Transaction model and OOP | `model/Transaction.java`, `model/Income.java`, `model/Expense.java`, `model/RecurringExpense.java`, `model/Exportable.java` |
| Ledger rules, budgets and reporting | `service/LedgerService.java`, `service/BudgetService.java`, `service/AnalyticsService.java`, `ui/AnalyticsView.java` |
| Generic CRUD, schema and persistence | `repository/GenericRepository.java`, `repository/DatabaseInitializer.java`, `repository/DatabaseConnectionManager.java`, `repository/TransactionRepository.java` |
| CSV, workers and backups | `io/CsvStreamHandler.java`, `concurrent/BackgroundTaskManager.java`, `concurrent/BudgetMonitorThread.java`, `concurrent/DatabaseBackupWorker.java` |

Java paths in this table are relative to `src/main/java/com/ledgerlite/`.

## Database design

Use a simplified ER diagram with `users` at the center. Draw one-to-many links to `transactions`, `budgets`, `sessions`, and `data_deletion_requests` through `user_id`. Audit records can reference a user through `actor_user_id`. Settings and legal documents can reference a user through `updated_by`.

| Table | Purpose and selected attributes |
| --- | --- |
| `users` | Account identity, unique username, role, salted password hash, allowance, and active state |
| `transactions` | Each user's income or spending records, with type, category, amount in paise, payment mode, date, note, and optional recurrence interval. A deletion timestamp supports soft deletion. |
| `budgets` | Monthly category cap in paise, unique by `user_id`, `category`, and `month_year` |
| `sessions` | User session token, expiry, and revocation timestamp |
| `app_settings` | Named configuration values such as the warning threshold |
| `legal_documents` | Editable legal content stored as Markdown |
| `data_deletion_requests` | Request reason, status, and handling timestamps |
| `audit_logs` | Recorded actions with actor, action, entity, and timestamp |
| `schema_migrations` | Tracks applied database schema versions |

SQLite foreign keys protect relationships and indexes support common lookups, including transactions by user and date. The application stores money as integer paise and formats it in rupees for display.

## Implementation details and worked example

- **OOP.** Abstract `Transaction` provides shared fields and behavior. `Income` and `Expense` extend it, and `RecurringExpense` extends `Expense`. Overridden methods express transaction type, signed amount, and validation. `Exportable` defines CSV behavior.
- **Access control.** Authentication verifies salted PBKDF2-HMAC-SHA256 password hashes. Session and service checks restrict role-specific actions and student-owned data. The router presents the tabs for the active role.
- **Save and delete.** The student submits a transaction through JavaFX. The ledger service validates it, checks role and ownership, evaluates budget impact, and persists it via JDBC. A deletion marks the database record as deleted, and a session-local `LinkedList` undo stack supports restoration.
- **Budget evaluation.** Utilization is category spending divided by the category limit, multiplied by 100. The default warning threshold is 80%, and utilization of 100% or more falls in the exceeded status. The save confirmation appears when the projected spend is strictly above the cap. Income is excluded from spending totals.
- **Allowance and charts.** Net balance is recorded income minus expenses. Daily runway is the nonnegative remaining allowance divided by the remaining days, including today for the current month. The application uses the configured positive allowance when available, or recorded income otherwise. Analytics presents spending by category, cumulative spend by day, and budget versus actual.
- **Collections.** Analytics aggregates with `HashMap`, traverses transactions with an `Iterator`, orders daily spending with `TreeMap`, and maintains distinct ordered months with `TreeSet`.
- **File operations and threads.** CSV export writes the currently filtered transaction list. Import validates UTF-8 rows and saves them as an atomic batch. Workers handle CSV and database backups, and a budget monitor queues recalculation work. SQLite backups use `VACUUM INTO` and rolling retention keeps up to five snapshots.

**Illustrative example.** Suppose a student logs ₹6,000 in income, has no separately configured allowance, has spent ₹1,800 this month, and has 15 days left including today. The remaining allowance is ₹4,200 and the daily runway is ₹280. If ₹800 of the spending is in Food & Mess with a ₹1,000 limit, the category is at 80%. An additional ₹250 food expense would make the category total ₹1,050 and trigger confirmation. If accepted, total expenses become ₹2,050 and the remaining allowance becomes ₹3,950.

## Testing and report evidence

From the project root, run `mvn test` with JDK 21 and Maven. JavaFX tests require a graphical session. The repository's Linux CI uses Xvfb for UI coverage.

| Test scenario | Expected result | Existing automated evidence |
| --- | --- | --- |
| Sign in as a student or an admin | The correct landing screen opens and the other role's routes are blocked. | `RoleIsolationTest`, `StudentUiFlowTest` |
| Attempt a cross-account transaction change | Ownership checks deny the operation. | `AuthAndRoleSecurityTest` |
| Add an expense over a category cap | The save requires explicit confirmation. | `LedgerBudgetAnalyticsTest` |
| Delete a transaction and undo | The transaction disappears from active results and returns on undo. | `LedgerBudgetAnalyticsTest` |
| Import CSV with a malformed row | The batch is rejected without partially importing records. | `CsvAndConcurrencyTest` |
| Run backups repeatedly | The worker retains up to five rolling backups. | `CsvAndConcurrencyTest` |
| Change admin settings or edit legal content | Changes persist and relevant actions appear in the audit trail. | `AdminUiFlowTest` |
| Initialize and inspect SQLite | Migrations apply and the database health check succeeds. | `DatabaseMigrationTest` |

During preparation on 15 December 2026, all 23 unit and integration tests passed on macOS with OpenJDK 27, compiling for Java 21. The selected suites were `com.ledgerlite.unit.**`, `com.ledgerlite.integration.**`, and `ErrorMonitorTest`. The JavaFX suite could not complete in that session because the graphics toolkit had no usable screen. For the submission, record the environment, command, and results of your own run with JDK 21 and a graphical session.

Use demo screenshots of Overview, Transactions, Budgets, Analytics, and the admin area as implementation evidence. Some JavaFX tests generate images under the local `shots/` folder, which is ignored by Git. Use those images if available, or capture the same views from the demo.

## Limitations, future scope, and conclusion

LedgerLite works with a local desktop database and manual entry or CSV import. Potential future work includes secure multi-device sync, automatic recurring transaction creation, an edit form, and bank statement integration. Present these as extensions.

For the conclusion, explain how the project connects recording, budgeting, and review. The student can enter an expense, see its effect on a category limit and the month's spending, and export the ledger. The administrator can maintain the local application and back up its database.

Use `README.md`, `pom.xml`, `VIVA_MAP.md`, `docs/DEPLOY.md`, the Java classes listed above, and the JUnit test sources as references. For the final report, add figure numbers, screenshot captions, and any bibliography entries required by the college.
