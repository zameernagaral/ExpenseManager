# LedgerLite project guide

LedgerLite is a desktop app for students who want to track their allowance and spending. The repository is named **ExpenseManager**. You can record a payment, see how much of a category budget you have used, and check how much you can spend each day for the rest of the month.

## Who uses it

| Role | What they can do |
| --- | --- |
| Student | Record income and expenses, set monthly category limits, review charts, and import or export transactions. |
| Administrator | Manage student accounts, edit settings and legal documents, review audit logs and deletion requests, and back up the local SQLite database. |

## A simple example

Imagine you receive ₹6,000 for the month. You record it as income and enter expenses for food, transport, and books. If your total spending is ₹1,800, you have ₹4,200 remaining. With 15 days left including today, the **Overview** can show ₹280 left to spend per day. This example assumes your income is used as the allowance because you have no positive allowance configured.

Now imagine your **Food & Mess** budget is ₹1,000 and you have spent ₹800 on food. You are at 80%, the default warning threshold. If you try to save another ₹250 food expense, the projected total is ₹1,050. LedgerLite asks whether to **Add anyway**. You can accept and keep the record, or cancel and leave your total at ₹800.

## What each student screen does

| Screen | When to use it |
| --- | --- |
| **Overview** | Check the current month's allowance, spending, and daily runway. |
| **Transactions** | Add income or an expense. Filter by category or search notes. Use **Delete** and **Undo delete** while signed in, or use **Import CSV** and **Export CSV** to exchange files. Export uses the displayed, filtered list. |
| **Budgets** | Set a monthly spending limit for categories such as Food & Mess, Hostel & Rent, Transport, or Academics & Books. Check how much of a limit is used. |
| **Analytics** | Pick a month to see spending by category, cumulative spending, and budget versus actual. |

**Daily runway** means the amount still available from the monthly allowance, divided over the remaining days. The allowance can come from an account setting or, when no positive allowance is configured, from income recorded for the month. A negative remainder results in a zero daily runway. **Net balance** uses recorded income minus recorded expenses.

## Try the demo

1. Install JDK 21 and Maven and open a terminal at the repository root.
2. Launch the app with `mvn clean javafx:run`. The default development profile provides **Demo Student** and **Demo Admin** on the login screen. The default database file is `~/.ledgerlite/ledgerlite.db`. Local configuration can change the mode or path.
3. Choose **Demo Student**. On **Budgets**, check the existing Food & Mess spending and try setting a cap ₹50 above it. On **Transactions**, record a ₹100 food expense dated today to see the budget confirmation.
4. Open **Analytics** to review the effect of the expense. If you want to show undo, delete the example expense in **Transactions**, then click **Undo delete** before signing out.
5. Sign out and choose **Demo Admin**. Check the **Users**, **App Settings**, **Audit Logs**, and **Database** tabs. **Back up now** creates a SQLite snapshot.

Use a development database with demo data for screenshots and presentations. See the repository's `README.md` and `docs/DEPLOY.md` for installation and storage details.

## How it works under the hood

1. **JavaFX** draws the forms and charts. `SceneRouter` opens the screens for the signed-in role.
2. **Java services** check input and account permissions, compute spending totals, and decide when to show budget warnings.
3. **JDBC repositories** read and write local **SQLite** records. Each transaction and monthly budget belongs to a user. Values are stored in paise, so ₹125.50 is stored as 12,550 paise.
4. **Background workers** handle CSV import, CSV export, and backup tasks. A budget monitor can reevaluate budgets after ledger changes.

Passwords are verified using salted hashes. Student data is scoped to the signed-in account. SQLite keeps the application data on the device, and the admin can save snapshots for recovery. Each installed copy has its own local database.

## Where to look in the project

| If you want to understand | Start here |
| --- | --- |
| How to launch or install it | `README.md` and `docs/DEPLOY.md` |
| What happens when you add an expense | `ui/TransactionsView.java` → `service/LedgerService.java` → `repository/TransactionRepository.java` |
| How budgets and runway are calculated | `service/BudgetService.java` and `service/AnalyticsService.java` |
| Why student and admin screens differ | `ui/SceneRouter.java` and `service/SessionManager.java` |
| How the database is set up | `repository/DatabaseInitializer.java` |
| Which Java concepts to discuss in a viva | `VIVA_MAP.md` |

The Java files above are under `src/main/java/com/ledgerlite/`.

## Common teammate questions

**Does the app connect to a bank?** Students enter payments manually or import a compatible CSV. Cash, UPI, card, and bank transfer are payment labels.

**Does a rent entry repeat automatically?** The Java model can represent a recurring expense and calculate the next due date. Automatic posting is future work.

**Can a student go over a budget?** Yes. When a save would put spending above a category cap, the confirmation lets the student decide whether to save it.

**When would I use CSV versus a backup?** CSV is for viewing or exchanging transaction rows. A SQLite backup is a snapshot of the application database, including other records such as budgets and settings.

**What should I show first?** Start with Overview, enter one sample expense, and then show how the same expense appears in the category budget and Analytics.
