# LedgerLite — Master Project Checklist (10-Step Plan)

- [x] **Step 1 — `/plan`**: Define PRD, Architecture (Mermaid + SQLite schema + 3-member split), User Flows, DB-seeded Content, and Tasks.
- [x] **Step 2 — `/design`**: Define Swiss monochrome JavaFX visual system (`docs/DESIGN.md`), color/spacing/typography tokens, Monthly Runway Strip spec, and UI verification checklist (`vql.json`).
- [ ] **Step 3 — `/scaffold`**: Create Maven `pom.xml` (Java 21 + JavaFX 21 + sqlite-jdbc + JUnit 5), 3-member package layout, `AppConfig`, `AppShell` (unified 56px top navbar), `SceneRouter`, `monochrome-ledger.css`, and initial JUnit test harness.
- [ ] **Step 4 — `/backend`**: Implement Member 1 (Domain models, inheritance hierarchy, interfaces, enums, custom exceptions) & Member 2 (SQLite schema + `DatabaseInitializer` + seed data, `GenericRepository<T, ID>`, PBKDF2 `AuthService`, `LedgerService`, `BudgetService`, `AnalyticsService`, `CsvStreamHandler`, `BackgroundTaskManager` threads) + JUnit unit/integration/role-isolation tests.
- [ ] **Step 5 — `/build-ui`**: Implement Member 3 (`LoginView`, `StudentDashboardView` with Overview + Runway Strip, Transactions + Undo, Budgets + threshold gauges, Analytics 3-chart suite, and CSV import/export dialogs) wired 100% to live SQLite services.
- [ ] **Step 6 — `/admin`**: Implement strict role-isolated `AdminConsoleView` inside the exact same 56px top navbar (Users CRUD/toggle, App Settings editor, Legal Docs editor, Audit Logs table, 1-click Reset & Reseed Viva Demo Data, SQLite Backup trigger).
- [ ] **Step 7 — `/feature`**: `[SKIPPED - All 5 core slices are covered in Steps 4–6 for the v1 academic viva scope; run only if an extra slice is added later.]`
- [ ] **Step 8 — `/critique`**: Single-pass Swiss ledger visual polish on `monochrome-ledger.css`, chart legibility, keyboard focus rings, human copy audit, and zero-bleed role routing verification.
- [ ] **Step 9 — `/harden`**: Security & edge-case pass (PBKDF2 verification, SQL injection via `PreparedStatement` audit, transaction rollback tests, thread-safety stress test, CSV edge cases, JUnit full suite green) + `VIVA_MAP.md` syllabus cross-reference.
- [ ] **Step 10 — `/deploy`**: Local desktop distribution guide (`README.md`, `VIVA_MAP.md`, `mvn clean javafx:run` verification on macOS/Windows/Linux, clean first-launch DB seeding check).
