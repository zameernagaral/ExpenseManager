package com.ledgerlite.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.logging.FileHandler;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.logging.SimpleFormatter;

/**
 * Boot-time configuration loader and validator.
 * Fails loudly on dummy, missing, or unwritable storage paths instead of falling back to mocks.
 */
public final class AppConfig {

    private static final Logger LOGGER = Logger.getLogger(AppConfig.class.getName());
    private static final Set<String> FORBIDDEN_PLACEHOLDERS = Set.of(
            "changeme", "your-", "example", "dummy", "xxx"
    );

    private final String environment;
    private final Path homeDir;
    private final Path dbPath;
    private final Path backupDir;
    private final Path logDir;
    private final boolean reduceMotion;
    private final String adminPassword;
    private final String sentryDsn;

    String adminPassword() { return adminPassword; }
    public String sentryDsn() { return sentryDsn; }

    private AppConfig(
            String environment,
            Path homeDir,
            Path dbPath,
            Path backupDir,
            Path logDir,
            boolean reduceMotion, String adminPassword, String sentryDsn
    ) {
        this.environment = environment;
        this.homeDir = homeDir;
        this.dbPath = dbPath;
        this.backupDir = backupDir;
        this.logDir = logDir;
        this.reduceMotion = reduceMotion;
        this.adminPassword = adminPassword;
        this.sentryDsn = sentryDsn;
    }

    public static AppConfig loadAndValidate() {
        return loadAndValidate(loadDotEnvIfPresent(Paths.get(".env")), System.getenv(), System.getProperties());
    }

    public static AppConfig loadAndValidate(
            Map<String, String> dotEnv,
            Map<String, String> env,
            java.util.Properties sysProps
    ) {
        boolean installed = Boolean.parseBoolean(sysProps == null ? null : sysProps.getProperty("ledgerlite.installed"));
        String defaultEnvironment = installed ? "production" : "development";
        String environment = resolve("LEDGERLITE_ENV", "ledgerlite.env", defaultEnvironment, dotEnv, env, sysProps)
                .toLowerCase(Locale.ROOT);
        if (!environment.equals("development") && !environment.equals("production")) {
            throw new IllegalStateException(
                    "Invalid LEDGERLITE_ENV '" + environment + "'. Expected 'development' or 'production'."
            );
        }

        String defaultHome = Paths.get(System.getProperty("user.home"), installed ? ".ledgerlite-production" : ".ledgerlite").toString();
        String rawHome = resolve("LEDGERLITE_HOME", "ledgerlite.home", defaultHome, dotEnv, env, sysProps);
        Path homeDir = expandAndValidatePath("LEDGERLITE_HOME", rawHome);

        String rawDb = resolve("LEDGERLITE_DB_PATH", "ledgerlite.db.path",
                homeDir.resolve("ledgerlite.db").toString(), dotEnv, env, sysProps);
        Path dbPath = expandAndValidatePath("LEDGERLITE_DB_PATH", rawDb);

        String rawBackup = resolve("LEDGERLITE_BACKUP_DIR", "ledgerlite.backup.dir",
                homeDir.resolve("backups").toString(), dotEnv, env, sysProps);
        Path backupDir = expandAndValidatePath("LEDGERLITE_BACKUP_DIR", rawBackup);

        String rawLog = resolve("LEDGERLITE_LOG_DIR", "ledgerlite.log.dir",
                homeDir.resolve("logs").toString(), dotEnv, env, sysProps);
        Path logDir = expandAndValidatePath("LEDGERLITE_LOG_DIR", rawLog);

        boolean reduceMotion = Boolean.parseBoolean(
                resolve("LEDGERLITE_REDUCE_MOTION", "ledgerlite.reduce.motion", "false", dotEnv, env, sysProps)
        );

        ensureWritableDirectory("LEDGERLITE_HOME", homeDir);
        ensureWritableDirectory("LEDGERLITE_BACKUP_DIR", backupDir);
        ensureWritableDirectory("LEDGERLITE_LOG_DIR", logDir);
        Path dbParent = dbPath.getParent();
        if (dbParent == null) {
            throw new IllegalStateException("LEDGERLITE_DB_PATH must include a parent directory: " + dbPath);
        }
        ensureWritableDirectory("LEDGERLITE_DB_PATH parent", dbParent);

        return new AppConfig(environment, homeDir, dbPath, backupDir, logDir, reduceMotion,
                resolve("LEDGERLITE_ADMIN_PASSWORD", "ledgerlite.admin.password", "", dotEnv, env, sysProps),
                resolve("SENTRY_DSN", "sentry.dsn", "", dotEnv, env, sysProps));
    }

    public AppConfig withAdminPassword(String password) {
        return new AppConfig(environment, homeDir, dbPath, backupDir, logDir, reduceMotion, password, sentryDsn);
    }

    public void configureLogging() {
        try {
            Path logFile = logDir.resolve("app.log");
            FileHandler handler = new FileHandler(logFile.toString(), 1_048_576, 3, true);
            handler.setFormatter(new SimpleFormatter());
            Logger root = Logger.getLogger("com.ledgerlite");
            root.setLevel(Level.INFO);
            if (root.getHandlers().length == 0) {
                root.addHandler(handler);
            }
        } catch (IOException e) {
            LOGGER.log(Level.WARNING, "Could not attach file logger in " + logDir, e);
        }
    }

    public String getEnvironment() {
        return environment;
    }

    public boolean isProduction() {
        return "production".equals(environment);
    }

    public boolean isDevelopment() {
        return "development".equals(environment);
    }

    public Path getHomeDir() {
        return homeDir;
    }

    public Path getDbPath() {
        return dbPath;
    }

    public Path getBackupDir() {
        return backupDir;
    }

    public Path getLogDir() {
        return logDir;
    }

    public boolean isReduceMotion() {
        return reduceMotion;
    }

    private static String resolve(
            String envKey,
            String propKey,
            String defaultValue,
            Map<String, String> dotEnv,
            Map<String, String> env,
            java.util.Properties sysProps
    ) {
        String val = sysProps != null ? sysProps.getProperty(propKey) : null;
        if (val == null || val.isBlank()) {
            val = env != null ? env.get(envKey) : null;
        }
        if (val == null || val.isBlank()) {
            val = dotEnv != null ? dotEnv.get(envKey) : null;
        }
        if (val == null || val.isBlank()) {
            val = defaultValue;
        }
        String trimmed = val.trim();
        rejectDummyValue(envKey, trimmed);
        return trimmed;
    }

    private static void rejectDummyValue(String key, String value) {
        String lower = value.toLowerCase(Locale.ROOT);
        for (String forbidden : FORBIDDEN_PLACEHOLDERS) {
            if (lower.contains(forbidden)) {
                throw new IllegalStateException(
                        "Configuration key " + key + " contains a placeholder value."
                );
            }
        }
    }

    private static Path expandAndValidatePath(String key, String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalStateException("Configuration key " + key + " cannot be blank.");
        }
        String expanded = raw.startsWith("~")
                ? System.getProperty("user.home") + raw.substring(1)
                : raw;
        return Paths.get(expanded).toAbsolutePath().normalize();
    }

    private static void ensureWritableDirectory(String key, Path dir) {
        try {
            Files.createDirectories(dir);
            if (!Files.isDirectory(dir) || !Files.isWritable(dir)) {
                throw new IllegalStateException(key + " is not a writable directory: " + dir);
            }
        } catch (IOException e) {
            throw new IllegalStateException("Failed to initialize writable directory for " + key + ": " + dir, e);
        }
    }

    private static Map<String, String> loadDotEnvIfPresent(Path path) {
        Map<String, String> map = new HashMap<>();
        if (!Files.isRegularFile(path)) {
            return map;
        }
        try {
            List<String> lines = Files.readAllLines(path, StandardCharsets.UTF_8);
            for (String line : lines) {
                String trimmed = line.trim();
                if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                    continue;
                }
                int idx = trimmed.indexOf('=');
                if (idx > 0) {
                    String k = trimmed.substring(0, idx).trim();
                    String v = trimmed.substring(idx + 1).trim();
                    map.put(k, v);
                }
            }
        } catch (IOException e) {
            throw new IllegalStateException("Unable to read .env file: " + path, e);
        }
        return map;
    }
}
