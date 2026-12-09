package com.ledgerlite.repository;

import com.ledgerlite.exception.DatabaseOperationException;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * SQLite JDBC repository for dynamic DB-backed app_settings.
 * Owned by Member 2 (JDBC, Generics, Collections, I/O & Threads).
 */
public class AppSettingsRepository {

    private final DatabaseConnectionManager connectionManager;

    public AppSettingsRepository(DatabaseConnectionManager connectionManager) {
        this.connectionManager = connectionManager;
    }

    public Map<String, String> getAll() throws DatabaseOperationException {
        String sql = "SELECT setting_key, setting_value FROM app_settings ORDER BY setting_key ASC";
        Map<String, String> map = new LinkedHashMap<>();
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                map.put(rs.getString("setting_key"), rs.getString("setting_value"));
            }
            return map;
        } catch (SQLException e) {
            throw new DatabaseOperationException("Failed to load app_settings.", e);
        }
    }

    public Optional<String> get(String key) throws DatabaseOperationException {
        String sql = "SELECT setting_value FROM app_settings WHERE setting_key = ?";
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, key);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(rs.getString("setting_value")) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new DatabaseOperationException("Failed to read setting '" + key + "'.", e);
        }
    }

    public int getIntOrDefault(String key, int defaultValue) {
        try {
            return get(key).map(Integer::parseInt).orElse(defaultValue);
        } catch (DatabaseOperationException | NumberFormatException e) {
            return defaultValue;
        }
    }

    public void upsert(String key, String value, Long updatedByUserId) throws DatabaseOperationException {
        String sql = """
                INSERT INTO app_settings (setting_key, setting_value, updated_by, updated_at)
                VALUES (?, ?, ?, ?)
                ON CONFLICT(setting_key) DO UPDATE SET
                    setting_value = excluded.setting_value,
                    updated_by = excluded.updated_by,
                    updated_at = excluded.updated_at
                """;
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, key.trim());
            ps.setString(2, value != null ? value.trim() : "");
            if (updatedByUserId != null) {
                ps.setLong(3, updatedByUserId);
            } else {
                ps.setNull(3, Types.INTEGER);
            }
            ps.setString(4, Instant.now().toString());
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new DatabaseOperationException("Failed to upsert setting '" + key + "'.", e);
        }
    }
}
