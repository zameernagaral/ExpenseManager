package com.ledgerlite.integration;

import com.ledgerlite.config.AppConfig;
import com.ledgerlite.config.ServiceRegistry;
import com.ledgerlite.repository.DatabaseConnectionManager;
import com.ledgerlite.repository.DatabaseInitializer;
import com.ledgerlite.repository.TransactionRepository;
import com.ledgerlite.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Map;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;

class DatabaseMigrationTest {

    @Test
    void healthCheckPingsLiveSqliteAndMigrationsAreReversible(@TempDir Path tempDir) throws Exception {
        AppConfig config = AppConfig.loadAndValidate(
                Map.of(),
                Map.of("LEDGERLITE_ENV", "development", "LEDGERLITE_HOME", tempDir.toString()),
                new Properties()
        );
        DatabaseConnectionManager cm = new DatabaseConnectionManager(config.getDbPath());
        DatabaseInitializer init = new DatabaseInitializer(cm);

        // Migrate up & seed
        init.initializeAndSeed();
        assertEquals(DatabaseInitializer.LATEST_SCHEMA_VERSION, init.getCurrentSchemaVersion());

        DatabaseConnectionManager.DatabaseHealth health = cm.ping();
        assertTrue(health.connected());
        assertEquals("SQLite", health.engine());
        assertNotNull(health.version());
        assertTrue(health.latencyMs() >= 0L);

        // Verify idempotent seed counts
        UserRepository userRepo = new UserRepository(cm);
        TransactionRepository txRepo = new TransactionRepository(cm);
        assertEquals(2, userRepo.findAll().size());
        assertEquals(18, txRepo.findAll().size());

        // Second seed call must remain idempotent
        init.seedIfEmpty();
        assertEquals(2, userRepo.findAll().size());
        assertEquals(18, txRepo.findAll().size());

        // Verify foreign key constraint enforcement (ON DELETE RESTRICT / invalid user_id)
        try (Connection conn = cm.getConnection(); Statement st = conn.createStatement()) {
            assertThrows(SQLException.class, () -> st.executeUpdate("""
                    INSERT INTO transactions (user_id, type, category, payment_mode, amount_paise, note, tx_date, recurrence_days, created_at, updated_at)
                    VALUES (99999, 'EXPENSE', 'FOOD', 'UPI', 1000, 'Orphan', '2026-12-01', 0, '2026-12-01T00:00:00Z', '2026-12-01T00:00:00Z')
                    """));
        }

        // Verify reversible migration rollback (down -> 0 -> up -> 1)
        init.migrateDown();
        assertEquals(0, init.getCurrentSchemaVersion());

        init.initializeAndSeed();
        assertEquals(1, init.getCurrentSchemaVersion());
        assertEquals(2, userRepo.findAll().size());
    }

    @Test
    void serviceRegistryBootstrapsPublicSettingsAndLegalDocs(@TempDir Path tempDir) throws Exception {
        AppConfig config = AppConfig.loadAndValidate(
                Map.of(),
                Map.of("LEDGERLITE_ENV", "development", "LEDGERLITE_HOME", tempDir.toString()),
                new Properties()
        );
        ServiceRegistry reg = ServiceRegistry.bootstrap(config);
        try {
            Map<String, String> settings = reg.getSiteContentService().getPublicSettings();
            assertEquals("LEDGERLITE", settings.get("app_title"));
            assertEquals("₹", settings.get("currency_symbol"));
            assertEquals("80", settings.get("warning_threshold_pct"));
            assertEquals(3, reg.getSiteContentService().getLegalDocuments().size());
            assertTrue(reg.getSiteContentService().healthCheck().connected());
        } finally {
            reg.shutdown();
        }
    }
}
