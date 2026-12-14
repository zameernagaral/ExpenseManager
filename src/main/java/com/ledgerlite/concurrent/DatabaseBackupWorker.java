package com.ledgerlite.concurrent;

import com.ledgerlite.exception.DatabaseOperationException;
import com.ledgerlite.repository.DatabaseConnectionManager;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Stream;

/**
 * Runnable worker that creates a consistent SQLite snapshot using VACUUM INTO
 * and enforces rolling retention of at most 5 backup files in ~/.ledgerlite/backups/.
 * Demonstrates Runnable + synchronized backup lock (Unit 4 Multithreading).
 * Owned by Member 2 (JDBC, Generics, Collections, I/O & Threads).
 */
public class DatabaseBackupWorker implements Runnable {

    private static final Logger LOGGER = Logger.getLogger(DatabaseBackupWorker.class.getName());
    public static final int MAX_ROLLING_BACKUPS = 5;
    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS");
    private static final Object BACKUP_LOCK = new Object();

    private final DatabaseConnectionManager connectionManager;
    private final Path backupDir;
    private final Consumer<Path> onSuccess;
    private final Consumer<Throwable> onFailure;

    public DatabaseBackupWorker(
            DatabaseConnectionManager connectionManager,
            Path backupDir,
            Consumer<Path> onSuccess,
            Consumer<Throwable> onFailure
    ) {
        this.connectionManager = connectionManager;
        this.backupDir = backupDir;
        this.onSuccess = onSuccess;
        this.onFailure = onFailure;
    }

    @Override
    public void run() {
        try {
            Path created = executeBackupSync();
            if (onSuccess != null) {
                onSuccess.accept(created);
            }
        } catch (Throwable t) {
            com.ledgerlite.config.ErrorMonitor.capture(t);
            LOGGER.log(Level.WARNING, "SQLite backup worker failed", t);
            if (onFailure != null) {
                onFailure.accept(t);
            }
        }
    }

    public Path executeBackupSync() throws DatabaseOperationException {
        synchronized (BACKUP_LOCK) {
            try {
                Files.createDirectories(backupDir);
                String fileName = "ledgerlite-backup-" + LocalDateTime.now().format(TS_FMT) + ".db";
                Path destination = backupDir.resolve(fileName).toAbsolutePath().normalize();
                String escaped = destination.toString().replace("'", "''");

                try (Connection conn = connectionManager.getConnection();
                     Statement st = conn.createStatement()) {
                    st.execute("VACUUM INTO '" + escaped + "';");
                }

                pruneOldBackups();
                return destination;
            } catch (IOException | SQLException e) {
                throw new DatabaseOperationException("Failed to create SQLite backup in " + backupDir, e);
            }
        }
    }

    private void pruneOldBackups() throws IOException {
        try (Stream<Path> stream = Files.list(backupDir)) {
            List<Path> backups = stream
                    .filter(Files::isRegularFile)
                    .filter(p -> p.getFileName().toString().startsWith("ledgerlite-backup-")
                            && p.getFileName().toString().endsWith(".db"))
                    .sorted(Comparator.comparing((Path p) -> p.getFileName().toString()).reversed())
                    .toList();

            for (int i = MAX_ROLLING_BACKUPS; i < backups.size(); i++) {
                Files.deleteIfExists(backups.get(i));
            }
        }
    }
}
