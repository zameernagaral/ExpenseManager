package com.ledgerlite.unit;

import com.ledgerlite.config.AppConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;

class AppConfigTest {

    @Test
    void installedAppDefaultsToProduction(@TempDir Path tempDir) {
        Properties properties = new Properties();
        properties.setProperty("ledgerlite.installed", "true");
        properties.setProperty("ledgerlite.home", tempDir.toString());

        AppConfig config = AppConfig.loadAndValidate(Map.of(), Map.of(), properties);

        assertTrue(config.isProduction());
        assertEquals(tempDir.resolve("ledgerlite.db").toAbsolutePath().normalize(), config.getDbPath());
    }

    @Test
    void loadsValidConfigAndCreatesWritableDirectories(@TempDir Path tempDir) {
        Map<String, String> env = Map.of(
                "LEDGERLITE_ENV", "development",
                "LEDGERLITE_HOME", tempDir.toString()
        );

        AppConfig config = AppConfig.loadAndValidate(Map.of(), env, new Properties());

        assertTrue(config.isDevelopment());
        assertFalse(config.isProduction());
        assertEquals(tempDir.toAbsolutePath().normalize(), config.getHomeDir());
        assertTrue(Files.isDirectory(config.getBackupDir()));
        assertTrue(Files.isDirectory(config.getLogDir()));
        assertEquals(tempDir.resolve("ledgerlite.db").toAbsolutePath().normalize(), config.getDbPath());
    }

    @Test
    void rejectsDummyPlaceholderValues(@TempDir Path tempDir) {
        Map<String, String> env = Map.of(
                "LEDGERLITE_ENV", "development",
                "LEDGERLITE_HOME", tempDir.resolve("your-home-dir").toString()
        );

        IllegalStateException ex = assertThrows(
                IllegalStateException.class,
                () -> AppConfig.loadAndValidate(Map.of(), env, new Properties())
        );
        assertTrue(ex.getMessage().contains("placeholder"));
    }

    @Test
    void rejectsInvalidEnvironmentName(@TempDir Path tempDir) {
        Map<String, String> env = Map.of(
                "LEDGERLITE_ENV", "staging",
                "LEDGERLITE_HOME", tempDir.toString()
        );

        IllegalStateException ex = assertThrows(
                IllegalStateException.class,
                () -> AppConfig.loadAndValidate(Map.of(), env, new Properties())
        );
        assertTrue(ex.getMessage().contains("Invalid LEDGERLITE_ENV"));
    }
}
