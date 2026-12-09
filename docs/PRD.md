# LedgerLite — Product Requirements Document (PRD)

**Summary:** Minimalist JavaFX + SQLite desktop expense tracker and monthly budget analytics app for college students, structured across 3 clean package domains to demonstrate every Unit 1–5 Java OOP concept in a 3-member university viva.

- **Status:** Non-Commercial / Academic Mini-Project (3rd-Semester Java OOP AAT, 3-member team, ₹0 cost, MIT License).
- **Target Audience:** College students (hostel/PG residents & day scholars) tracking daily spending against monthly allowances, plus a local Admin managing student accounts, global settings, and demo data.
- **Primary Visitor Action:** Sign in from `LoginView` (or click 1-click **Demo Student** / **Demo Admin** quick-fill) to log an expense and immediately see live monthly budget gauges, the Monthly Runway Strip, and JavaFX analytics charts update.
- **Success Criteria:** Runs offline via `mvn javafx:run` on macOS/Windows/Linux with zero server setup; auto-creates & seeds `~/.ledgerlite/ledgerlite.db` on first run; enforces SQLite FK/unique constraints; exports/imports RFC-4180 CSV via Java I/O threads; handles invalid inputs & budget overruns via custom exceptions without crashing; maps all 5 syllabus units in `VIVA_MAP.md`.

## Feature Slices (Max 5, 100% DB-Backed)

| Slice | Name | Core Scope & Java Syllabus Mapping |
| :--- | :--- | :--- |
| **1** | **Smart Expense Ledger & Undo Stack** | Add, edit, filter (category, mode, date range, `String` keyword), and soft-delete `Expense` / `RecurringExpense` / `Income` (`abstract Transaction`, `super`, overriding, dynamic dispatch). 1-click Undo Delete via `LinkedList<Transaction>`. Throws `InvalidTransactionException`. |
| **2** | **Monthly Budgets & Threshold Engine** | Set monthly caps per `ExpenseCategory` enum (`FOOD`, `RENT`, `TRANSPORT`, `ACADEMICS`, `PERSONAL`, `UTILITIES`, `ENTERTAINMENT`). Progress bars with `AlertLevel` (`SAFE`, `WARNING_80`, `EXCEEDED`). Aggregates via `HashMap`/`TreeMap` + autoboxing; triggers `BudgetExceededException` confirmation banner. |
| **3** | **Interactive JavaFX Analytics** | Real-time `PieChart` (category spend), `BarChart` (budget vs. actual), `LineChart` (daily cumulative spend), Monthly Runway Strip (`₹/day remaining`), and 4 KPI cards. Uses `GenericRepository<T, ID>`, `Iterator<Transaction>`, and `TreeSet<String>` active months. |
| **4** | **Threaded CSV I/O & Local Backup** | Export filtered/monthly CSV and import validated CSV rows using `BufferedOutputStream`/`FileOutputStream` & `BufferedInputStream`/`FileInputStream` on background `Thread`/`Runnable` with `synchronized` locks, `isAlive()`, `join()`, and rollback via `DatabaseOperationException`. |
| **5** | **Dynamic Admin Console & Demo Mode** | Strict Admin route: create/deactivate student accounts, edit `app_settings` (title, subtitle, currency, warning %, legal/about text), inspect `audit_logs`, trigger 1-click **Reset & Reseed Viva Demo Data**, and run **Export SQLite Backup** (retains latest 5). |

## Out of Scope (v1)
Cloud sync, UPI/bank SMS auto-scraping, mobile apps, live multi-currency forex APIs, OCR receipt scanning, and email/push notifications.

## Legal, Privacy & Academic Trust Scope
- **Offline-Only Storage:** All data stays locally in `~/.ledgerlite/ledgerlite.db`; zero telemetry or third-party trackers.
- **DB-Editable Legal Dialogs:** Privacy & Local-Storage Notice, Terms of Academic Use, and Team/Project Info stored in `legal_documents` & `app_settings` (editable in `AdminConsoleView`, accessible from `LoginView` and dashboard footer).
- **Explicit Consent & Deletion:** Account registration requires an unchecked local-storage acknowledgment checkbox; students can submit a self-serve local **Data Deletion Request** (logged in `data_deletion_requests` and actionable by Admin).
- **Honesty & Accessibility:** Zero fake reviews/stats; WCAG AA contrast on `#FFFFFF`/`#111111` Swiss monochrome palette; full keyboard tab navigation.
