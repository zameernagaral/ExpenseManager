# LedgerLite — User Flows & Acceptance Criteria

## Strict Role Routing Matrix (Zero Cross-Role Bleed)
| Role | Landing View | Allowed Navigation Tabs | Forbidden Access |
| :--- | :--- | :--- | :--- |
| **Visitor (Unauthenticated)** | `LoginView` | Sign In, Register Student, 1-Click Demo Student / Demo Admin, Legal/About modal | Any dashboard, analytics, CSV, or admin view |
| **Student (`UserRole.STUDENT`)** | `StudentDashboardView` | Top Navbar: `Overview`, `Transactions`, `Budgets`, `Analytics` + User Badge & `Sign Out` | `AdminConsoleView`, user management, `app_settings`, `audit_logs`, DB reset |
| **Admin (`UserRole.ADMIN`)** | `AdminConsoleView` | Top Navbar: `Users`, `App Settings`, `Audit Logs`, `Database` + Admin Badge & `Sign Out` | Personal expense entry, student budgets, student charts, undo stack |

*Unified Shell Rule:* Both `StudentDashboardView` and `AdminConsoleView` render inside the exact same 56px `#FFFFFF` top navigation bar (`1px solid #E5E5E5` bottom border, `LEDGERLITE` left wordmark, underlined horizontal center tabs, right user pill + `Sign Out`).

## Core User Journeys

1. **Authentication & Role Dispatch**
   - Visitor opens app -> `DatabaseInitializer` creates/seeds `~/.ledgerlite/ledgerlite.db` if missing -> `LoginView` loads.
   - Visitor clicks **Demo Student** (auto-fills `aarav` / `student123`) or **Demo Admin** (`admin` / `admin123`), or enters credentials -> `AuthService.login()` verifies PBKDF2 hash -> `SceneRouter` inspects `user.getRole()` and routes `STUDENT -> StudentDashboardView` or `ADMIN -> AdminConsoleView`.
2. **Logging an Expense & Live Budget Feedback (Slices 1 & 2)**
   - Student opens `Overview` or `Transactions` -> enters amount, category, payment mode, note, date -> submits.
   - `LedgerService` validates (`InvalidTransactionException` shown inline on error) -> checks category budget -> if crossing 100%, raises `BudgetExceededException` showing a non-crashing confirmation banner ("Save Anyway" vs. "Cancel") -> persists to SQLite -> `BudgetMonitorThread` recalculates gauges & updates Monthly Runway Strip (`₹/day remaining`) via `Platform.runLater()`.
   - Student deletes a row -> soft-deletes in SQLite, pushes onto `LinkedList<Transaction>` undo stack -> clicking **Undo Delete** restores the record cleanly.
3. **Analytics & Filtered CSV I/O (Slices 3 & 4)**
   - Student switches to `Analytics` -> selects active month from `TreeSet<String>` dropdown -> sees synchronized `PieChart`, `BarChart`, `LineChart`, and 4 KPI cards.
   - Student clicks **Export CSV** or **Import CSV** -> file chooser opens -> `CsvStreamHandler` runs on a background `Thread` with subtle top-bar progress -> UI stays responsive -> toast confirms row count.
4. **Admin Control Plane & Viva Reset (Slice 5)**
   - Admin signs in -> lands directly on `AdminConsoleView` -> creates/toggles student accounts, edits app title/currency/warning threshold/legal docs -> every change writes to `audit_logs`.
   - Admin clicks **Reset & Reseed Viva Demo Data** (with confirmation dialog) or **Export SQLite Backup** -> completes cleanly and logs audit event.

## Acceptance Criteria (Definition of Done)
- **Slice 1:** Add/edit/filter/soft-delete/undo all persist across app restarts; invalid amount/empty note/future date triggers `InvalidTransactionException` with inline feedback and zero stack-trace crashes.
- **Slice 2:** Budgets persist per `(user_id, category, month_year)`; 80% shows `#D97706` (`WARNING_80`), >=100% shows `#DC2626` (`EXCEEDED`) and triggers `BudgetExceededException` confirmation flow.
- **Slice 3:** All 3 JavaFX charts and Monthly Runway Strip update immediately after any add/edit/delete/undo; uses explicit `Iterator<Transaction>` and `TreeSet<String>`.
- **Slice 4:** CSV export produces valid RFC-4180 files via `BufferedOutputStream`; malformed CSV import rolls back cleanly via `DatabaseOperationException` without corrupting DB; UI remains interactive during I/O.
- **Slice 5:** Admin login NEVER shows student tabs; student login NEVER shows admin tabs; editing `app_settings` updates header/currency/thresholds live on next load without code changes.
