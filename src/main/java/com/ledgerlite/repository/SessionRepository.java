package com.ledgerlite.repository;

import com.ledgerlite.exception.DatabaseOperationException;
import com.ledgerlite.model.SessionRecord;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.Optional;

/**
 * SQLite JDBC repository for persisted authentication sessions.
 * Owned by Member 2 (JDBC, Generics, Collections, I/O & Threads).
 */
public class SessionRepository {

    private final DatabaseConnectionManager connectionManager;

    public SessionRepository(DatabaseConnectionManager connectionManager) {
        this.connectionManager = connectionManager;
    }

    public SessionRecord create(long userId, String token, Instant expiresAt) throws DatabaseOperationException {
        Instant now = Instant.now();
        String sql = """
                INSERT INTO sessions (user_id, token, created_at, expires_at)
                VALUES (?, ?, ?, ?)
                """;
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, userId);
            ps.setString(2, token);
            ps.setString(3, now.toString());
            ps.setString(4, expiresAt.toString());
            ps.executeUpdate();
            long id = 0L;
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    id = keys.getLong(1);
                }
            }
            return new SessionRecord(id, userId, token, now, expiresAt, null);
        } catch (SQLException e) {
            throw new DatabaseOperationException("Failed to create session record.", e);
        }
    }

    public Optional<SessionRecord> findActiveByToken(String token) throws DatabaseOperationException {
        String sql = "SELECT s.* FROM sessions s JOIN users u ON s.user_id = u.id WHERE s.token = ? AND s.revoked_at IS NULL AND u.is_active = 1 AND u.deleted_at IS NULL";
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, token);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return Optional.empty();
                }
                SessionRecord record = mapRow(rs);
                return record.isActiveAt(Instant.now()) ? Optional.of(record) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new DatabaseOperationException("Failed to look up session token.", e);
        }
    }

    public void revokeToken(String token) throws DatabaseOperationException {
        String sql = "UPDATE sessions SET revoked_at = ? WHERE token = ? AND revoked_at IS NULL";
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, Instant.now().toString());
            ps.setString(2, token);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new DatabaseOperationException("Failed to revoke session token.", e);
        }
    }

    public void revokeAllForUser(long userId) throws DatabaseOperationException {
        String sql = "UPDATE sessions SET revoked_at = ? WHERE user_id = ? AND revoked_at IS NULL";
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, Instant.now().toString());
            ps.setLong(2, userId);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new DatabaseOperationException("Failed to revoke sessions for user " + userId, e);
        }
    }

    private SessionRecord mapRow(ResultSet rs) throws SQLException {
        String revokedStr = rs.getString("revoked_at");
        return new SessionRecord(
                rs.getLong("id"),
                rs.getLong("user_id"),
                rs.getString("token"),
                Instant.parse(rs.getString("created_at")),
                Instant.parse(rs.getString("expires_at")),
                revokedStr != null ? Instant.parse(revokedStr) : null
        );
    }
}
