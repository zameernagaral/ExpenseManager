# Release LedgerLite

LedgerLite is a JavaFX desktop app with embedded SQLite. The source release runs with JDK 21 and Maven on macOS, Windows or Linux. DMG and EXE installers bundle their own Java runtime.

## Build downloadable installers

1. On GitHub, open **Actions → Desktop installers → Run workflow** and select the branch containing the packaging changes.
2. When all three jobs pass, download and unzip the **Artifacts** for macOS Apple Silicon, macOS Intel and Windows x64. Each artifact contains the installer.
3. Smoke-test the installers on their target platforms. Use a new release tag on the same commit as the successful build and attach the DMG and EXE files under **Assets**.

On macOS, open the DMG, drag LedgerLite into Applications and open it from there. On Windows, run the EXE and launch LedgerLite from the Start menu.

## If the installer is blocked

The [v1.0.6 release](https://github.com/zameernagaral/ExpenseManager/releases/tag/v6-app) contains the Windows x64 EXE and separate DMGs for Apple Silicon and Intel Macs. The build does not apply a Windows distribution signature or an Apple Developer ID signature and notarization. SmartScreen can warn that the EXE is unrecognized after download, and Gatekeeper can block the Mac app.

For the college demo, download **Source code (zip)** from the same release and extract it. With JDK 21 and Maven installed, open a terminal in the extracted directory containing `pom.xml` and run:

```sh
mvn clean javafx:run
```

The default source-run profile offers **Demo Student** and **Demo Admin**. On a managed machine, use IT-approved tools or present from an approved demo machine.

## Sign future public releases

- **Windows.** Authenticode-sign and timestamp the app executable and the finished installer with a trusted publisher identity. Verify the signature and smoke-test a browser-downloaded copy on a clean Windows machine. A newly signed build can still trigger SmartScreen until it earns reputation. See [Microsoft's SmartScreen distribution guidance](https://learn.microsoft.com/en-us/windows/apps/package-and-deploy/smartscreen-reputation).
- **macOS.** Sign the app and DMG with Developer ID, submit the DMG to Apple for notarization, and staple the notarization ticket before publishing. Verify and test both architectures on their target platforms. See [Apple's Mac distribution guide](https://developer.apple.com/documentation/xcode/packaging-mac-software-for-distribution).

## Installed app setup

Installed copies default to production and store data under `~/.ledgerlite-production` in the user's home directory. On a fresh database, choose an admin password of at least 16 characters in the setup dialog, then sign in as `admin`. Existing production databases use their existing password.

To build locally, run `bash scripts/package-desktop.sh dmg macOS-Apple-Silicon` on Apple Silicon or `bash scripts/package-desktop.sh exe Windows-x64` from Git Bash on Windows with WiX 3 on PATH. Use JDK 21 and Maven. Find the package under `target/installers/`.

## Production readiness

| Check | Result |
|---|---|
| Durable storage | Use a writable, persistent local directory owned by the desktop user. Keep its database separate from the development database. Ephemeral hosting would discard SQLite data. |
| Production endpoints | Config has no localhost dependency. Optional error reporting uses a hosted HTTPS Sentry DSN. |
| Hosting plan and usage | The PRD describes an academic, non-commercial project. No host is configured. Vercel Hobby is limited to personal, non-commercial use. See [Vercel Fair Use Guidelines](https://vercel.com/docs/limits/fair-use-guidelines). |
| Managed database | Inapplicable. This build creates the schema and seeds content in SQLite at startup. There is no pooled `DATABASE_URL` or Supabase project subject to free-tier pausing. |
| Cloud IAM and billing | Inapplicable. No AWS or GCP resources are used. |
| Redistribution | The terms reference MIT, but the repository lacks a root license file. Confirm the project license before publishing a distributable release. Bundled font licenses are in `src/main/resources/fonts/LICENSES/`. |

A cloud DB, hosted HTTPS app, custom domain and HTTP smoke checks require a web application and storage adapter.

## Desktop environment variables

Set these in the user's launch environment or an ignored `.env` beside `pom.xml`. Copy the names only. Default paths follow `LEDGERLITE_HOME` when the other path variables are omitted.

| Variable | Production value |
|---|---|
| `LEDGERLITE_ENV` | `production` |
| `LEDGERLITE_HOME` | A separate persistent directory, for example `~/.ledgerlite-production` |
| `LEDGERLITE_DB_PATH` | Optional path override for the SQLite file |
| `LEDGERLITE_BACKUP_DIR` | Optional directory override for rolling backups |
| `LEDGERLITE_LOG_DIR` | Optional directory override for local logs |
| `LEDGERLITE_REDUCE_MOTION` | Optional `true` or `false` |
| `LEDGERLITE_ADMIN_PASSWORD` | Required on first production launch or legacy demo upgrade. Remove after initialization. |
| `SENTRY_DSN` | Optional hosted HTTPS DSN from the Sentry project. Omit for offline operation. |

Generate a fresh admin password in a private terminal with `openssl rand -hex 32`. Store it in your password manager and use it as `LEDGERLITE_ADMIN_PASSWORD`. SQLite session tokens are generated by the app. There is no additional signing or encryption key to configure.

## Launch and local verification

Run `mvn clean javafx:run` from the release checkout. Startup applies migrations and initializes an empty production database with one admin account and the default settings. Existing production databases retain their data. To upgrade an older demo database intentionally, take a backup before the first production launch.

Verify that **Admin → Database** shows SQLite connected, that production blocks the development kit, and that the admin login opens **Users** with admin navigation. Open **App Settings** to change the application title temporarily, return to the shell to check it, and restore the original title.

## Backup and restore

These shell examples require Bash and the SQLite CLI. On Windows, the app's **Admin → Database → Back up now** action creates the same kind of snapshot. Keep a separate copy of important backups because rolling retention holds five snapshots.

```sh
export LEDGERLITE_DB_PATH="$HOME/.ledgerlite-production/ledgerlite.db"
export LEDGERLITE_BACKUP_DIR="$HOME/.ledgerlite-production/backups"
bash scripts/db-backup.sh
bash scripts/db-restore-test.sh
```

Export the actual paths even when they are already in the app's `.env`. The shell scripts use environment variables directly. The restore test writes a disposable copy.

For a real restore, close all LedgerLite windows and save a fresh backup of the current database if readable. In a separate directory, place a copy of the selected backup under the name `ledgerlite-restore.db`. Run these commands from that directory with the absolute `LEDGERLITE_DB_PATH` still exported. Continue only if the integrity check prints `ok` and the foreign-key check prints no rows.

```sh
sqlite3 -readonly ledgerlite-restore.db 'PRAGMA integrity_check; PRAGMA foreign_key_check;'
sqlite3 -bail "${LEDGERLITE_DB_PATH:?Set the absolute database path}" '.restore ledgerlite-restore.db'
```

Open LedgerLite again and verify the restored data.

## Roll back the app

With the app closed, open a clean checkout and run `git switch --detach v4-hardened`. If the new release changed the SQLite schema, restore the matching pre-upgrade backup before running the earlier build. Launch it with `mvn clean javafx:run` and the intended production settings. Avoid the down migration for recovering records because it drops tables.
