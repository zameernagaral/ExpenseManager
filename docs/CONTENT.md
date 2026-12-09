# LedgerLite — Seed Content & Legal Copy (DB-Backed)

*All strings below are seeded into SQLite (`app_settings` and `legal_documents`) by `DatabaseInitializer` on first launch and edited live in `AdminConsoleView`. Never hardcode copy or demo records inside JavaFX UI views.*

## `app_settings` Initial Seed Values
| `setting_key` | Default Seed Value |
| :--- | :--- |
| `app_title` | `LEDGERLITE` |
| `app_subtitle` | `Student Expense & Monthly Budget Ledger` |
| `institution_label` | `3rd-Semester Java OOP Academic Project` |
| `currency_symbol` | `₹` |
| `warning_threshold_pct` | `80` |
| `login_headline` | `Track every rupee before the month runs out.` |
| `login_subcopy` | `A quiet, offline desktop ledger for hostel meals, rent, books, and monthly allowances.` |
| `footer_contact` | `Academic Project Team · MIT License · Local Offline Storage` |

## Demo Accounts Seeded on First Launch (Presentation Mode)
- **Demo Student:** `aarav` / `student123` (Full Name: `Aarav Sharma`, Role: `STUDENT`, Monthly Allowance: `₹12,000`)
  - Seeded with 18 realistic college student transactions across the current & previous month (Hostel Mess Fee, Auto to Campus, Lab Record Book, PG Wi-Fi Share, Canteen Lunch, Monthly Allowance Credit, etc.) and 7 category budgets so charts and gauges look realistic immediately.
- **Demo Admin:** `admin` / `admin123` (Full Name: `System Administrator`, Role: `ADMIN`)

## `legal_documents` Seed Content (Editable in Admin Console)

### `privacy` — Privacy & Local-Storage Notice
> LedgerLite runs completely offline on your computer. Your account details, transactions, budgets, and CSV exports are stored locally in `~/.ledgerlite/ledgerlite.db` and `~/.ledgerlite/backups/`. No data is sent to any external server, analytics service, or third party. Passwords are stored using salted PBKDF2-HMAC-SHA256 hashing. You may request account and data deletion at any time from your profile menu, or delete the `~/.ledgerlite` folder directly.

### `terms` — Terms of Academic Use
> LedgerLite is an open-source academic project released under the MIT License for personal student budgeting and university coursework evaluation. It is provided as-is without financial advice or warranty. Verify exported CSV files before using them for reimbursement or accounting.

### `about` — Project & Team Details
> Built by a 3-member student team for the 3rd-Semester Object-Oriented Java Programming AAT using Java 21, JavaFX 21, and embedded SQLite JDBC. Zero cloud dependencies, zero external trackers, and full local control over your ledger.
