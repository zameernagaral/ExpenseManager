# LedgerLite

LedgerLite is a JavaFX expense tracker for students managing a monthly allowance. Log transactions, set category budgets, see what is left for the month, and export a CSV. An admin can manage accounts and back up the local SQLite database.

**Live demo** — [Link slot for a recorded walkthrough or GitHub Release](#screenshots)

## Stack

Java 21, JavaFX 21, SQLite via JDBC, Maven and JUnit 5. Ledger and account data stay on the computer running the app.

## Install on Mac or Windows

When installer assets are available on [GitHub Releases](https://github.com/zameernagaral/ExpenseManager/releases), choose the DMG for your Mac (Apple Silicon or Intel) or the EXE for Windows x64. The installer includes Java. On a fresh install, LedgerLite asks you to choose an admin password.

The v1.0.6 installers were published without distribution signing or macOS notarization, so Windows SmartScreen or macOS Gatekeeper can block them at launch. If your device blocks the installer, use **Source code (zip)** from the [v1.0.6 release](https://github.com/zameernagaral/ExpenseManager/releases/tag/v6-app) and follow **Run from source** below. On a managed college device, use IT-approved tools or an approved demo machine.

## Run from source

Install JDK 21 and Maven, then run from the repository root.

```sh
mvn clean javafx:run
```

The default development profile creates `~/.ledgerlite/ledgerlite.db` and offers **Demo Student** and **Demo Admin** buttons. Use a separate directory for production data. See the [desktop release guide](docs/DEPLOY.md) for production setup, backup and recovery.

## Architecture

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

## Tests

```sh
mvn test
mvn test '-Dtest=*UiSmokeTest,*RoleIsolationTest'
```

JavaFX tests require a graphical session. CI uses Xvfb on Linux.

## Screenshots

<!-- Add screenshots using demo data, with alt text. -->
- **Student overview** — Add a screenshot showing the monthly runway and budget totals.
- **Admin console** — Add a screenshot showing the separate admin navigation.

[Architecture notes](docs/ARCHITECTURE.md) · [Hardening report](docs/HARDEN-REPORT.md) · [Viva map](VIVA_MAP.md)
