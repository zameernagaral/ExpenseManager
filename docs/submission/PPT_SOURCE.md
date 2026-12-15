# LedgerLite PowerPoint source

**Presentation title** — LedgerLite — A Personal Expense and Budget Manager for Students

**Cover details** — [Team members and roll numbers], [Department], [College], [Course], [Project guide]

## Prompt to paste into an AI presentation generator

> Create a 12-slide, widescreen college project presentation about LedgerLite from the slide brief below. Aim for 7–9 minutes including the demo. Use a clean ledger-inspired design with high contrast, readable type, and a restrained accent for budget warnings. Give each slide a short heading, up to four brief points or a diagram, and one or two speaker-note sentences. Use only supplied screenshots of the real JavaFX desktop app, or leave labeled placeholders. Keep the ₹ worked example labeled illustrative. Use the test scenarios as coverage and add pass counts only when I supply a verified run. Keep the cover details editable and present proposed features as future scope.

## Slide brief

| Slide | On-screen content | Visual and speaker notes |
| --- | --- | --- |
| 1. LedgerLite | Personal Expense and Budget Manager for Students. Add the college and team details. | Show a small Overview screenshot or the project title alone. Introduce LedgerLite as a standalone JavaFX desktop app. |
| 2. The problem | Small payments across cash, UPI, card, and bank transfer add up. Students need a way to answer where their allowance went and what they can spend for the rest of the month. | Show examples such as mess, transport, and books. Explain why a list of expenses is more useful when paired with limits and a monthly summary. |
| 3. The solution | Record transactions, set monthly category budgets, review spending, and exchange CSV files. | Use a four-step flow from entry to review. Introduce the student and administrator roles. |
| 4. Student workspace | Overview shows monthly runway. Transactions provides entry, filtering, delete and undo, and CSV. Budgets tracks category caps. Analytics shows category, cumulative, and budget-versus-actual charts. | Use the Overview screenshot plus small labels for the four tabs. Explain that runway is an amount per remaining day. |
| 5. Budget logic in action | ₹6,000 income, ₹1,800 spent, ₹4,200 remaining, 15 days left → ₹280/day. Food & Mess at ₹800/₹1,000 is at 80%. A ₹250 food expense would take it to ₹1,050 and ask for confirmation. | Label these illustrative figures. Show an 80% bar and a marker beyond the limit. The app defaults to an 80% warning and asks for confirmation when a save would exceed the cap. |
| 6. Architecture and stack | Java 21, JavaFX 21, Maven, SQLite via JDBC, and JUnit 5. | Diagram `JavaFX + SceneRouter → Services → JDBC repositories → SQLite`. Add a branch for background CSV and backups. Explain that SQLite is embedded and stores the ledger locally. |
| 7. Database and Java concepts | Users own transactions, budgets, and sessions. Each monthly budget is unique by user, category, and month. Integer paise represents money. | Place the simplified ER diagram beside `Transaction → Income / Expense` and `Expense → RecurringExpense`. Mention `GenericRepository<T, ID>`, `TreeMap` for cumulative dates, or `LinkedList` for undo in the notes. |
| 8. Administrator workspace | Manage student accounts and settings, review audit logs, check database health, and create a backup. | Use the Users or Database screenshot. Explain that role checks are enforced in navigation and service calls. |
| 9. Demo | Demo Student → Budgets → Transactions → Analytics → sign out → Demo Admin. | Show a food budget, add an expense, and point to a changed chart or budget. If time permits, show delete and undo or filtered CSV export. Keep screenshots ready as the fallback. |
| 10. Testing | Validation and budget checks, role and ownership checks, CSV rollback, backup retention, and JavaFX flows. | Use a small scenario/expected outcome table. Name `LedgerBudgetAnalyticsTest`, `RoleIsolationTest`, and `CsvAndConcurrencyTest` in the notes. |
| 11. Limitations and future scope | Current scope is local desktop budgeting with manual or CSV entry. Possible next steps include secure device sync, an edit form, and automated recurring entries. | Keep future work separate from the implemented features. |
| 12. Conclusion and questions | LedgerLite connects daily expense logging to monthly budgeting and gives administrators tools to maintain the local application. | Leave the Overview screen visible if available. Add brief references to the repository, `pom.xml`, and `VIVA_MAP.md` in the footer or presenter notes. |

## Demo preparation

- Open the source-run development build with JDK 21 and Maven using `mvn clean javafx:run` from the repository root. The development login has **Demo Student** and **Demo Admin** buttons.
- Use demo data. The development database may already contain food entries, so check the current Food & Mess total before setting the cap. Set the cap ₹50 above the current total and enter a new ₹100 food expense dated today. The projected spending will exceed the cap by ₹50 and the dialog will offer **Add anyway**.
- After adding the transaction, open **Analytics** and show **Spend by category**, **Cumulative spend**, and **Budget vs actual**. Sign out before switching roles. Open **Database** as admin to show **Back up now**.
- Rehearse once. Carry demo screenshots in case the presentation machine cannot launch JavaFX.

## Screenshot list to send with this file

| Local file, if available | Suggested use |
| --- | --- |
| `shots/desktop-overview.png` | Title or student workspace |
| `shots/desktop-transactions.png` | Entry form, filters, and CSV controls |
| `shots/desktop-budgets.png` | Utilization and category caps |
| `shots/desktop-analytics.png` | The three analytics charts |
| `shots/desktop-admin-users.png` or `shots/desktop-admin-database.png` | Admin workspace |

The `shots/` folder is local and ignored by Git. Attach the images separately when sharing this Markdown, or capture fresh screenshots from the demo.
