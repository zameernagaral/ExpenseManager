package com.ledgerlite.repository;

import com.ledgerlite.exception.DatabaseOperationException;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * Embedded SQLite JDBC connection factory enforcing foreign keys, WAL mode, and busy timeout.
 * Provides live health ping metrics equivalent to /api/v1/healthz.
 * Owned by Member 2 (JDBC, Generics, Collections, I/O & Threads).
 */
public final class DatabaseConnectionManager {

    private final Path dbPath;
    private final String jdbcUrl;

    public DatabaseConnectionManager(Path dbPath) {
        this.dbPath = dbPath.toAbsolutePath().normalize();
        this.jdbcUrl = "jdbc:sqlite:" + this.dbPath;
    }

    public Path getDbPath() {
        return dbPath;
    }

    public String getJdbcUrl() {
        return jdbcUrl;
    }

    /**
     * Opens a properly configured SQLite JDBC connection with foreign keys and WAL enabled.
     */
    public Connection getConnection() throws DatabaseOperationException {
        try {
            Connection conn = DriverManager.getConnection(jdbcUrl);
            try (Statement st = conn.createStatement()) {
                st.execute("PRAGMA foreign_keys = ON;");
                st.execute("PRAGMA journal_mode = WAL;");
                st.execute("PRAGMA synchronous = NORMAL;");
                st.execute("PRAGMA busy_timeout = 5000;");
            }
            return conn;
        } catch (SQLException e) {
            throw new DatabaseOperationException("Failed to open SQLite connection at " + dbPath, e);
        }
    }

    /**
     * Live DB health ping measuring round-trip latency and SQLite engine version.
     */
    public DatabaseHealth ping() throws DatabaseOperationException {
        long startNanos = System.nanoTime();
        try (Connection conn = getConnection();
             Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT sqlite_version() AS version, 1 AS ok")) {
            if (!rs.next() || rs.getInt("ok") != 1) {
                throw new DatabaseOperationException("SQLite health check returned unexpected result.");
            }
            String version = rs.getString("version");
            long latencyMs = Math.max(0L, (System.nanoTime() - startNanos) / 1_000_000L);
            return new DatabaseHealth(true, "SQLite", version, latencyMs, dbPath.toString());
        } catch (SQLException e) {
            throw new DatabaseOperationException("SQLite health check failed.", e);
        }
    }

    public record DatabaseHealth(
            boolean connected,
            String engine,
            String version,
            long latencyMs,
            String dbPath
    ) {
    }
}
