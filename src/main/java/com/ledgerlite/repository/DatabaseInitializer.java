package com.ledgerlite.repository;

import com.ledgerlite.config.AdminPasswordRequiredException;
import com.ledgerlite.enums.ExpenseCategory;
import com.ledgerlite.enums.PaymentMode;
import com.ledgerlite.enums.TransactionType;
import com.ledgerlite.enums.UserRole;
import com.ledgerlite.exception.DatabaseOperationException;
import com.ledgerlite.service.PasswordHasher;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;

/**
 * Manages reversible SQLite schema migrations (migrateUp / migrateDown),
 * idempotent first-launch seeding, and Admin 1-click viva demo reset.
 * Owned by Member 2 (JDBC, Generics, Collections, I/O & Threads).
 */
public final class DatabaseInitializer {

    private static final Logger LOGGER = Logger.getLogger(DatabaseInitializer.class.getName());
    public static final int LATEST_SCHEMA_VERSION = 1;

    private final DatabaseConnectionManager connectionManager;

    private final boolean production;
    private final String adminPassword;

    public DatabaseInitializer(DatabaseConnectionManager connectionManager) {
        this(connectionManager, false, "");
    }

    public DatabaseInitializer(DatabaseConnectionManager connectionManager, boolean production, String adminPassword) {
        this.production = production;
        this.adminPassword = adminPassword;
        this.connectionManager = connectionManager;
    }

    /**
     * Runs forward migrations and seeds initial demo/content data if database is empty.
     */
    public void initializeAndSeed() throws DatabaseOperationException {
        migrateUp();
        seedIfEmpty();
    }

    /**
     * Applies forward schema migration (v1) inside an ACID transaction.
     */
    public void migrateUp() throws DatabaseOperationException {
        try (Connection conn = connectionManager.getConnection()) {
            conn.setAutoCommit(false);
            try {
                try (Statement st = conn.createStatement()) {
                    st.execute("""
                            CREATE TABLE IF NOT EXISTS schema_migrations (
                                version INTEGER PRIMARY KEY,
                                description TEXT NOT NULL,
                                applied_at TEXT NOT NULL
                            );
                            """);
                }

                if (getCurrentSchemaVersion(conn) < 1) {
                    applyMigrationV1Up(conn);
                    try (PreparedStatement ps = conn.prepareStatement(
                            "INSERT INTO schema_migrations (version, description, applied_at) VALUES (?, ?, ?)")) {
                        ps.setInt(1, 1);
                        ps.setString(2, "Initial LedgerLite schema with FKs, indexes, soft deletes, and audit logs");
                        ps.setString(3, Instant.now().toString());
                        ps.executeUpdate();
                    }
                }
                try (Statement st = conn.createStatement()) {
                    st.execute("CREATE INDEX IF NOT EXISTS idx_settings_editor ON app_settings(updated_by)");
                    st.execute("CREATE INDEX IF NOT EXISTS idx_legal_editor ON legal_documents(updated_by)");
                    st.execute("CREATE INDEX IF NOT EXISTS idx_audit_actor ON audit_logs(actor_user_id)");
                }
                conn.commit();
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new DatabaseOperationException("Failed to run schema migration up.", e);
        }
    }

    /**
     * Reverts schema migration (v1 -> v0) inside an ACID transaction.
     * Used for reversible migration verification in tests.
     */
    public void migrateDown() throws DatabaseOperationException {
        try (Connection conn = connectionManager.getConnection()) {
            conn.setAutoCommit(false);
            try {
                try (Statement st = conn.createStatement()) {
                    st.execute("DROP TABLE IF EXISTS audit_logs;");
                    st.execute("DROP TABLE IF EXISTS data_deletion_requests;");
                    st.execute("DROP TABLE IF EXISTS legal_documents;");
                    st.execute("DROP TABLE IF EXISTS app_settings;");
                    st.execute("DROP TABLE IF EXISTS budgets;");
                    st.execute("DROP TABLE IF EXISTS transactions;");
                    st.execute("DROP TABLE IF EXISTS sessions;");
                    st.execute("DROP TABLE IF EXISTS users;");
                    st.execute("DELETE FROM schema_migrations WHERE version = 1;");
                }
                conn.commit();
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new DatabaseOperationException("Failed to rollback schema migration down.", e);
        }
    }

    public int getCurrentSchemaVersion() throws DatabaseOperationException {
        try (Connection conn = connectionManager.getConnection()) {
            return getCurrentSchemaVersion(conn);
        } catch (SQLException e) {
            throw new DatabaseOperationException("Failed to read schema version.", e);
        }
    }

    private int getCurrentSchemaVersion(Connection conn) throws SQLException {
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(
                     "SELECT COALESCE(MAX(version), 0) AS ver FROM schema_migrations")) {
            return rs.next() ? rs.getInt("ver") : 0;
        } catch (SQLException e) {
            return 0;
        }
    }

    private void applyMigrationV1Up(Connection conn) throws SQLException {
        try (Statement st = conn.createStatement()) {
            st.execute("""
                    CREATE TABLE IF NOT EXISTS users (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        username TEXT NOT NULL UNIQUE,
                        full_name TEXT NOT NULL,
                        password_hash TEXT NOT NULL,
                        password_salt TEXT NOT NULL,
                        role TEXT NOT NULL CHECK (role IN ('STUDENT', 'ADMIN')),
                        monthly_allowance INTEGER NOT NULL DEFAULT 0 CHECK (monthly_allowance >= 0),
                        is_active INTEGER NOT NULL DEFAULT 1 CHECK (is_active IN (0, 1)),
                        consent_accepted_at TEXT NOT NULL,
                        created_at TEXT NOT NULL,
                        deleted_at TEXT NULL
                    );
                    """);

            st.execute("""
                    CREATE TABLE IF NOT EXISTS sessions (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        user_id INTEGER NOT NULL,
                        token TEXT NOT NULL UNIQUE,
                        created_at TEXT NOT NULL,
                        expires_at TEXT NOT NULL,
                        revoked_at TEXT NULL,
                        FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE RESTRICT
                    );
                    """);

            st.execute("""
                    CREATE TABLE IF NOT EXISTS transactions (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        user_id INTEGER NOT NULL,
                        type TEXT NOT NULL CHECK (type IN ('EXPENSE', 'RECURRING', 'INCOME')),
                        category TEXT NOT NULL,
                        payment_mode TEXT NOT NULL,
                        amount_paise INTEGER NOT NULL CHECK (amount_paise > 0),
                        note TEXT NOT NULL,
                        tx_date TEXT NOT NULL,
                        recurrence_days INTEGER NOT NULL DEFAULT 0 CHECK (recurrence_days >= 0),
                        created_at TEXT NOT NULL,
                        updated_at TEXT NOT NULL,
                        deleted_at TEXT NULL,
                        FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE RESTRICT
                    );
                    """);

            st.execute("""
                    CREATE TABLE IF NOT EXISTS budgets (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        user_id INTEGER NOT NULL,
                        category TEXT NOT NULL,
                        month_year TEXT NOT NULL,
                        limit_paise INTEGER NOT NULL CHECK (limit_paise > 0),
                        created_at TEXT NOT NULL,
                        updated_at TEXT NOT NULL,
                        UNIQUE (user_id, category, month_year),
                        FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE RESTRICT
                    );
                    """);

            st.execute("""
                    CREATE TABLE IF NOT EXISTS app_settings (
                        setting_key TEXT PRIMARY KEY,
                        setting_value TEXT NOT NULL,
                        updated_by INTEGER NULL,
                        updated_at TEXT NOT NULL,
                        FOREIGN KEY (updated_by) REFERENCES users(id) ON DELETE RESTRICT
                    );
                    """);

            st.execute("""
                    CREATE TABLE IF NOT EXISTS legal_documents (
                        slug TEXT PRIMARY KEY,
                        title TEXT NOT NULL,
                        body_markdown TEXT NOT NULL,
                        updated_by INTEGER NULL,
                        updated_at TEXT NOT NULL,
                        FOREIGN KEY (updated_by) REFERENCES users(id) ON DELETE RESTRICT
                    );
                    """);

            st.execute("""
                    CREATE TABLE IF NOT EXISTS data_deletion_requests (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        user_id INTEGER NOT NULL,
                        reason TEXT NOT NULL,
                        status TEXT NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'COMPLETED', 'DISMISSED')),
                        requested_at TEXT NOT NULL,
                        resolved_at TEXT NULL,
                        FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE RESTRICT
                    );
                    """);

            st.execute("""
                    CREATE TABLE IF NOT EXISTS audit_logs (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        actor_user_id INTEGER NULL,
                        action TEXT NOT NULL,
                        entity_type TEXT NOT NULL,
                        entity_id TEXT NULL,
                        details TEXT NOT NULL,
                        created_at TEXT NOT NULL,
                        FOREIGN KEY (actor_user_id) REFERENCES users(id) ON DELETE RESTRICT
                    );
                    """);

            // Performance indexes on every foreign key, filter, and sort column
            st.execute("CREATE INDEX IF NOT EXISTS idx_sessions_user_id ON sessions(user_id);");
            st.execute("CREATE INDEX IF NOT EXISTS idx_tx_user_date ON transactions(user_id, tx_date DESC);");
            st.execute("CREATE INDEX IF NOT EXISTS idx_tx_user_cat_del ON transactions(user_id, category, deleted_at);");
            st.execute("CREATE INDEX IF NOT EXISTS idx_budgets_user_month ON budgets(user_id, month_year);");
            st.execute("CREATE INDEX IF NOT EXISTS idx_deletion_user ON data_deletion_requests(user_id, status);");
            st.execute("CREATE INDEX IF NOT EXISTS idx_audit_created_desc ON audit_logs(created_at DESC);");
        }
    }

    /**
     * Idempotent seed: inserts demo Admin, demo Student (18 transactions + 7 budgets),
     * app_settings, and legal_documents only if users table is empty.
     */
    public void seedIfEmpty() throws DatabaseOperationException {
        try (Connection conn = connectionManager.getConnection()) {
            conn.setAutoCommit(false);
            try {
                if (countUsers(conn) > 0) {
                    if (production) secureLegacyAccounts(conn);
                    conn.commit();
                    return;
                }
                if (production && adminPassword.length() < 16) {
                    throw new AdminPasswordRequiredException("Set LEDGERLITE_ADMIN_PASSWORD (16+ characters) for first production launch.");
                }
                seedAll(conn, null);
                conn.commit();
                LOGGER.info("Initialized LedgerLite database.");
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new DatabaseOperationException("Failed to seed initial LedgerLite data.", e);
        }
    }

    /**
     * Admin 1-click Reset & Reseed Viva Demo Data inside a single ACID transaction.
     */
    public void resetAndReseedDemo(Long triggeringAdminId) throws DatabaseOperationException {
        if (production) throw new IllegalStateException("Demo reset is disabled in production.");
        try (Connection conn = connectionManager.getConnection()) {
            conn.setAutoCommit(false);
            try {
                try (Statement st = conn.createStatement()) {
                    st.execute("DELETE FROM audit_logs;");
                    st.execute("DELETE FROM data_deletion_requests;");
                    st.execute("DELETE FROM legal_documents;");
                    st.execute("DELETE FROM app_settings;");
                    st.execute("DELETE FROM budgets;");
                    st.execute("DELETE FROM transactions;");
                    st.execute("DELETE FROM sessions;");
                    st.execute("DELETE FROM users;");
                }
                seedAll(conn, triggeringAdminId);
                conn.commit();
                LOGGER.info("Reset and reseeded LedgerLite viva demo dataset.");
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new DatabaseOperationException("Failed to reset and reseed demo data.", e);
        }
    }

    private int countUsers(Connection conn) throws SQLException {
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM users")) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }

    // Older releases seeded development credentials even in production.
    private void secureLegacyAccounts(Connection conn) throws SQLException {
        // Both demo users were created at exactly the same instant. Ignore later registrations.
        for (String name : List.of("admin", "aarav")) {
            try (PreparedStatement account = conn.prepareStatement(
                    """
                    SELECT id, password_hash, password_salt FROM users
                    WHERE username = ? AND deleted_at IS NULL
                      AND created_at = (SELECT created_at FROM users WHERE username = 'admin' AND role = 'ADMIN')
                    """)) {
                account.setString(1, name);
                long id;
                boolean admin = name.equals("admin");
                try (ResultSet rs = account.executeQuery()) {
                    if (!rs.next() || !PasswordHasher.verifyPassword(admin ? "admin123" : "student123",
                            rs.getString(2), rs.getString(3))) continue;
                    id = rs.getLong(1);
                }
                if (admin && adminPassword.length() < 16) {
                    throw new AdminPasswordRequiredException("Set LEDGERLITE_ADMIN_PASSWORD (16+ characters) to replace the demo password.");
                }
                var hash = PasswordHasher.hashPassword(admin ? adminPassword : PasswordHasher.generateOpaqueToken());
                try (PreparedStatement update = conn.prepareStatement(
                        "UPDATE users SET password_hash = ?, password_salt = ?, is_active = is_active AND ? WHERE id = ?");
                     PreparedStatement revoke = conn.prepareStatement(
                        "UPDATE sessions SET revoked_at = ? WHERE user_id = ? AND revoked_at IS NULL")) {
                    update.setString(1, hash.hashBase64());
                    update.setString(2, hash.saltBase64());
                    update.setBoolean(3, admin);
                    update.setLong(4, id);
                    update.executeUpdate();
                    revoke.setString(1, Instant.now().toString());
                    revoke.setLong(2, id);
                    revoke.executeUpdate();
                }
            }
        }
    }

    private void seedAll(Connection conn, Long reseededByOldId) throws SQLException {
        Instant now = Instant.now();
        long adminId = insertUser(conn, "admin", "System Administrator", production ? adminPassword : "admin123", UserRole.ADMIN, 0L, now);

        seedAppSettings(conn, adminId, now);
        seedLegalDocuments(conn, adminId, now);
        if (!production) {
            long aaravId = insertUser(conn, "aarav", "Aarav Sharma", "student123", UserRole.STUDENT, 1_200_000L, now);
            seedDemoTransactions(conn, aaravId, now);
            seedDemoBudgets(conn, aaravId, now);
        }

        try (PreparedStatement ps = conn.prepareStatement("""
                INSERT INTO audit_logs (actor_user_id, action, entity_type, entity_id, details, created_at)
                VALUES (?, ?, ?, ?, ?, ?)
                """)) {
            ps.setLong(1, adminId);
            ps.setString(2, reseededByOldId == null ? "DB_SEEDED" : "DEMO_RESET_RESEEDED");
            ps.setString(3, "SYSTEM");
            ps.setString(4, "v1");
            ps.setString(5, production ? "Initialized admin and content." : "Seeded demo accounts (aarav, admin), 18 transactions, 7 budgets, settings, and legal docs.");
            ps.setString(6, now.toString());
            ps.executeUpdate();
        }
    }

    private long insertUser(
            Connection conn,
            String username,
            String fullName,
            String rawPassword,
            UserRole role,
            long monthlyAllowancePaise,
            Instant now
    ) throws SQLException {
        PasswordHasher.SaltedHash salted = PasswordHasher.hashPassword(rawPassword);
        try (PreparedStatement ps = conn.prepareStatement("""
                INSERT INTO users (username, full_name, password_hash, password_salt, role,
                                   monthly_allowance, is_active, consent_accepted_at, created_at)
                VALUES (?, ?, ?, ?, ?, ?, 1, ?, ?)
                """, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, PasswordHasher.normalizeUsername(username));
            ps.setString(2, fullName);
            ps.setString(3, salted.hashBase64());
            ps.setString(4, salted.saltBase64());
            ps.setString(5, role.name());
            ps.setLong(6, monthlyAllowancePaise);
            ps.setString(7, now.toString());
            ps.setString(8, now.toString());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    return keys.getLong(1);
                }
            }
        }
        throw new SQLException("Failed to retrieve generated user ID for " + username);
    }

    private void seedAppSettings(Connection conn, long adminId, Instant now) throws SQLException {
        Map<String, String> defaults = new LinkedHashMap<>();
        defaults.put("app_title", "LEDGERLITE");
        defaults.put("app_subtitle", "Student Expense & Monthly Budget Ledger");
        defaults.put("institution_label", "3rd-Semester Java OOP Academic Project");
        defaults.put("currency_symbol", "₹");
        defaults.put("warning_threshold_pct", "80");
        defaults.put("login_headline", "Track every rupee before the month runs out.");
        defaults.put("login_subcopy", "A quiet, offline desktop ledger for hostel meals, rent, books, and monthly allowances.");
        defaults.put("footer_contact", "Academic Project Team · MIT License · Local Offline Storage");

        try (PreparedStatement ps = conn.prepareStatement("""
                INSERT INTO app_settings (setting_key, setting_value, updated_by, updated_at)
                VALUES (?, ?, ?, ?)
                """)) {
            for (Map.Entry<String, String> entry : defaults.entrySet()) {
                ps.setString(1, entry.getKey());
                ps.setString(2, entry.getValue());
                ps.setLong(3, adminId);
                ps.setString(4, now.toString());
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    private void seedLegalDocuments(Connection conn, long adminId, Instant now) throws SQLException {
        Object[][] docs = {
                {
                        "privacy",
                        "Privacy & Local-Storage Notice",
                        "LedgerLite works offline. Account details, transactions and budgets stay on this computer. "
                                + "CSV files are saved where you choose. "
                                + "Passwords are stored "
                                + "using salted PBKDF2-HMAC-SHA256 hashing. You may request account deactivation at any time "
                                + "from Account and privacy on your Overview page."
                },
                {
                        "terms",
                        "Terms of Academic Use",
                        "LedgerLite is an open-source academic project released under the MIT License for personal student "
                                + "budgeting and university coursework evaluation. It is provided as-is without financial advice or "
                                + "warranty. Verify exported CSV files before using them for reimbursement or accounting."
                },
                {
                        "about",
                        "Project & Team Details",
                        "Built by a 3-member student team for the 3rd-Semester Object-Oriented Java Programming AAT using "
                                + "Java 21, JavaFX 21, and embedded SQLite JDBC. Zero cloud dependencies, zero external trackers, "
                                + "and full local control over your ledger."
                }
        };

        try (PreparedStatement ps = conn.prepareStatement("""
                INSERT INTO legal_documents (slug, title, body_markdown, updated_by, updated_at)
                VALUES (?, ?, ?, ?, ?)
                """)) {
            for (Object[] doc : docs) {
                ps.setString(1, (String) doc[0]);
                ps.setString(2, (String) doc[1]);
                ps.setString(3, (String) doc[2]);
                ps.setLong(4, adminId);
                ps.setString(5, now.toString());
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    private void seedDemoTransactions(Connection conn, long aaravId, Instant now) throws SQLException {
        LocalDate today = LocalDate.now();
        YearMonth currentMonth = YearMonth.from(today);
        YearMonth prevMonth = currentMonth.minusMonths(1);

        // Clamp day-of-month so dates are never in the future
        int maxDay = today.getDayOfMonth();
        LocalDate cur1 = currentMonth.atDay(1);
        LocalDate cur2 = currentMonth.atDay(Math.min(2, maxDay));
        LocalDate cur3 = currentMonth.atDay(Math.min(3, maxDay));
        LocalDate cur4 = currentMonth.atDay(Math.min(4, maxDay));
        LocalDate cur5 = currentMonth.atDay(Math.min(5, maxDay));
        LocalDate cur6 = currentMonth.atDay(Math.min(6, maxDay));
        LocalDate cur7 = currentMonth.atDay(Math.min(7, maxDay));
        LocalDate cur8 = currentMonth.atDay(Math.min(8, maxDay));
        LocalDate cur9 = currentMonth.atDay(Math.min(9, maxDay));

        record SeedTx(TransactionType type, ExpenseCategory cat, PaymentMode mode,
                      long paise, String note, LocalDate date, int recDays) {}

        SeedTx[] rows = {
                // Current month (12 transactions)
                new SeedTx(TransactionType.INCOME, ExpenseCategory.ALLOWANCE, PaymentMode.BANK_TRANSFER,
                        1_200_000L, "Monthly Allowance Credit", cur1, 0),
                new SeedTx(TransactionType.RECURRING, ExpenseCategory.RENT, PaymentMode.UPI,
                        450_000L, "PG Room Rent (2-Sharing)", cur1, 30),
                new SeedTx(TransactionType.RECURRING, ExpenseCategory.FOOD, PaymentMode.UPI,
                        280_000L, "Hostel Mess Monthly Pass", cur2, 30),
                new SeedTx(TransactionType.RECURRING, ExpenseCategory.UTILITIES, PaymentMode.UPI,
                        45_000L, "PG Wi-Fi Share", cur2, 30),
                new SeedTx(TransactionType.EXPENSE, ExpenseCategory.ACADEMICS, PaymentMode.CARD,
                        68_000L, "Java Complete Reference & Lab Record Book", cur3, 0),
                new SeedTx(TransactionType.EXPENSE, ExpenseCategory.TRANSPORT, PaymentMode.UPI,
                        24_000L, "BMTC Student Bus Pass Top-up", cur4, 0),
                new SeedTx(TransactionType.EXPENSE, ExpenseCategory.FOOD, PaymentMode.CASH,
                        14_500L, "Canteen Masala Dosa & Filter Coffee", cur5, 0),
                new SeedTx(TransactionType.EXPENSE, ExpenseCategory.TRANSPORT, PaymentMode.UPI,
                        11_000L, "Auto to Campus (Rainy Morning)", cur6, 0),
                new SeedTx(TransactionType.EXPENSE, ExpenseCategory.PERSONAL, PaymentMode.UPI,
                        32_000L, "Laundry & Toiletries Restock", cur6, 0),
                new SeedTx(TransactionType.EXPENSE, ExpenseCategory.ENTERTAINMENT, PaymentMode.UPI,
                        38_000L, "Weekend Multiplex Ticket & Snacks", cur7, 0),
                new SeedTx(TransactionType.EXPENSE, ExpenseCategory.FOOD, PaymentMode.UPI,
                        29_000L, "Evening Canteen Snacks with Lab Group", cur8, 0),
                new SeedTx(TransactionType.EXPENSE, ExpenseCategory.ACADEMICS, PaymentMode.CASH,
                        18_500L, "Spiral Binding & AAT Printouts", cur9, 0),

                // Previous month (6 transactions)
                new SeedTx(TransactionType.INCOME, ExpenseCategory.ALLOWANCE, PaymentMode.BANK_TRANSFER,
                        1_200_000L, "Previous Month Allowance", prevMonth.atDay(1), 0),
                new SeedTx(TransactionType.RECURRING, ExpenseCategory.RENT, PaymentMode.UPI,
                        450_000L, "PG Room Rent (Previous Month)", prevMonth.atDay(2), 30),
                new SeedTx(TransactionType.RECURRING, ExpenseCategory.FOOD, PaymentMode.UPI,
                        280_000L, "Hostel Mess Monthly Pass", prevMonth.atDay(3), 30),
                new SeedTx(TransactionType.EXPENSE, ExpenseCategory.TRANSPORT, PaymentMode.UPI,
                        42_000L, "Campus Commute & Metro Card", prevMonth.atDay(10), 0),
                new SeedTx(TransactionType.EXPENSE, ExpenseCategory.UTILITIES, PaymentMode.UPI,
                        55_000L, "PG Wi-Fi & Electricity Split", prevMonth.atDay(15), 0),
                new SeedTx(TransactionType.EXPENSE, ExpenseCategory.PERSONAL, PaymentMode.CARD,
                        64_000L, "Haircut & Hostel Desk Lamp", prevMonth.atDay(22), 0)
        };

        try (PreparedStatement ps = conn.prepareStatement("""
                INSERT INTO transactions (user_id, type, category, payment_mode, amount_paise,
                                          note, tx_date, recurrence_days, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """)) {
            for (SeedTx row : rows) {
                ps.setLong(1, aaravId);
                ps.setString(2, row.type().name());
                ps.setString(3, row.cat().name());
                ps.setString(4, row.mode().name());
                ps.setLong(5, row.paise());
                ps.setString(6, row.note());
                ps.setString(7, row.date().toString());
                ps.setInt(8, row.recDays());
                ps.setString(9, now.toString());
                ps.setString(10, now.toString());
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    private void seedDemoBudgets(Connection conn, long aaravId, Instant now) throws SQLException {
        String currentMonthStr = YearMonth.now().toString();
        Map<ExpenseCategory, Long> caps = new LinkedHashMap<>();
        caps.put(ExpenseCategory.FOOD, 350_000L);          // ₹3,500 (spent ₹3,235 -> ~92% WARNING_80)
        caps.put(ExpenseCategory.RENT, 450_000L);          // ₹4,500 (spent ₹4,500 -> 100% EXCEEDED)
        caps.put(ExpenseCategory.TRANSPORT, 80_000L);      // ₹800
        caps.put(ExpenseCategory.ACADEMICS, 120_000L);     // ₹1,200
        caps.put(ExpenseCategory.PERSONAL, 80_000L);       // ₹800
        caps.put(ExpenseCategory.UTILITIES, 60_000L);      // ₹600
        caps.put(ExpenseCategory.ENTERTAINMENT, 60_000L);  // ₹600

        try (PreparedStatement ps = conn.prepareStatement("""
                INSERT INTO budgets (user_id, category, month_year, limit_paise, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?)
                """)) {
            for (Map.Entry<ExpenseCategory, Long> entry : caps.entrySet()) {
                ps.setLong(1, aaravId);
                ps.setString(2, entry.getKey().name());
                ps.setString(3, currentMonthStr);
                ps.setLong(4, entry.getValue());
                ps.setString(5, now.toString());
                ps.setString(6, now.toString());
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }
}
