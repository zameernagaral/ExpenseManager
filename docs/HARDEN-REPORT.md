# LedgerLite hardening · 14 December 2026

Audited JavaFX and embedded SQLite on macOS against the PRD, architecture and user flows. Only `main` and `origin/main` were available. Development and production configurations were exercised in temporary databases. No branch comparison or live user database inspection was possible.

## Security and operations

- **Critical fixed** — production previously accepted public demo passwords and allowed demo reset. Set `LEDGERLITE_ENV=production` and supply a unique `LEDGERLITE_ADMIN_PASSWORD` of 16+ characters on first launch or legacy demo upgrade. Remove the variable after successful initialization. Back up before upgrading. The upgrade rotates the default admin password, disables the original default demo student and revokes their sessions. New production databases start with one admin and no transactions. Development remains the default and includes public demo credentials. Keep demo and production databases separate.
- **High fixed** — restricted backup to admins, enforced student ownership for budgets and CSV, checked persisted session expiry/revocation and prevented reassignment of role or established user ID. Deletion now matches a pending request to its student and commits resolution, soft deletion and revocation together. Replays fail.
- **Data integrity** — removed unsafe raw WAL copies and whitespace-sensitive backup pruning. Hardened CSV parsing, limited numeric precision and prefixed formula-like exported notes with an apostrophe. That prefix remains on reimport. Login throttling allows ten failures in a rolling minute per app process.
- **Scans** — Gitleaks history (9 commits) and source scan clean. Semgrep p/java ran 60 rules on 77 files with zero findings. OSV querybatch returned no matches for 13 resolved Maven coordinates including tests. Native components were not independently scanned. No local `.env` was present. The example has no active placeholders. No private key, bundled production password or mock storage fallback was found. Public demo strings remain in the desktop binary.
- **Monitoring** — omit `SENTRY_DSN` for offline use. A hosted HTTPS DSN enables asynchronous [Sentry envelopes](https://develop.sentry.dev/sdk/foundations/envelopes/) for JavaFX boundary, initialization and worker errors. Payload contains exception class and event metadata. The receiver can see source IP. Disabled mode, host validation and payload redaction tested. No live event sent. No server or new dependencies.

## 14 database checks

| # | Check | Result |
|---|---|---|
| 1 | Environment separation | Config modes tested. Paths are operator-controlled and can coincide. |
| 2 | Foreign-key indexes | Added settings editor, legal editor and audit actor indexes. Verified on launch. |
| 3 | Filter indexes | User/date, category, month, deletion status and audit date covered. Substring search can scan. |
| 4 | N+1 | Reviewed list joins and monthly aggregation. No per-row read loop found. No global query trace. |
| 5 | Connections | Short-lived JDBC connections, WAL and 5 s busy timeout. No pool. |
| 6 | Tenant isolation | Service role and owner checks tested. SQLite has no native RLS. Anyone with filesystem access can bypass app roles. |
| 7 | Validation | Bound values, domain validation and SQL checks. Tested injection-shaped login, malformed CSV, binary input and 5 MiB cap. |
| 8 | Migration | Tested v1 → v0 → v1 on disposable data. Down drops tables and cannot restore records. |
| 9 | Recovery | Seven shell backups retained five. Restored copy passed integrity and FK checks. Scripts require sqlite3. |
| 10 | Atomicity | Verified second-row FK failure rolls back the batch. |
| 11 | Concurrency | Four writers inserted 24 rows. Transaction edits check updated_at. Stale edit rejected. SQLite serializes writers. |
| 12 | Constraints | Unique username, session token and budget key. Per-connection FK enforcement tested. |
| 13 | Soft deletes | Ledger undo and account deactivation tested. Backups and local records persist. |
| 14 | Pagination | Cursor now follows descending date and ID. Five-row pages exhausted without gaps or duplicates. |

## 20 privacy, trust and accessibility checks

1. Privacy notice available with runtime reporting state.
2. Academic terms available. MIT claim lacks a root license file.
3. Cookie policy inapplicable. No cookies.
4. Cookie banner inapplicable. No browser storage.
5. Refunds inapplicable. No payments.
6. Self-registration requires unchecked consent. Admin-created accounts record creation time without a separate student acknowledgment.
7. Local identity and ledger fields reviewed. Audit records and exports have no automatic expiry.
8. Dependency tree reviewed. No analytics SDK.
9. Destructive actions have confirmation dialogs. No coercive UI found.
10. No hidden fees found.
11. No reviews or testimonials found.
12. Corrected permanent-erasure claims. Review customized legacy legal text before release.
13. Text controls and accessible labels present. Chart alternatives not fully verified.
14. Default text colors on white measured 4.83–18.88 to 1. Custom accents and all states unverified.
15. Primary keyboard focus and Escape handling checked. Full keyboard and assistive technology audit outstanding.
16. Academic team contact and About link in shell. No commercial business identity.
17. College audience. No child-specific collection identified.
18. Email unsubscribe inapplicable. No email.
19. Bundled Archivo and IBM Plex fonts have OFL files.
20. Student request and admin resolution tested through services. Approval closes access and retains data. No permanent erasure or backup purge.

## Build and desktop validation

`mvn clean compile` passed. `mvn test` passed 33/33. Production `mvn javafx:run` started in an isolated process group and stopped before `mvn test '-Dtest=*UiSmokeTest,*RoleIsolationTest'` passed 4/4. JavaFX emitted native-access and deprecated Unsafe warnings. The dev-kit container stayed within 360, 390, 768, 1024 and 1440 px. Below the 960 px window minimum these are synthetic checks. They do not establish zero clipping on every screen.

Anonymous and wrong-role calls throw authorization exceptions. Admin lands on `/admin/users` with admin tabs only. Production blocks `/dev/kit` through the router. View factories defer admin construction. No separate browser bundle.

No HTTP preview, Vitest, Playwright application, HTTP headers/statuses, NoSQL, DOM, CSRF, web uploads, webhooks, Stripe, web image pipeline or indexable pages exist. curl header checks, Lighthouse metrics, web SEO and structured data are inapplicable. Desktop tests do not yield web scores.
