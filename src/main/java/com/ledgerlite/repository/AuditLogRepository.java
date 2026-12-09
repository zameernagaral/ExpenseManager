package com.ledgerlite.repository;

import com.ledgerlite.exception.DatabaseOperationException;
import com.ledgerlite.model.AuditLog;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * SQLite JDBC repository for append-only audit_logs with joined actor username (zero N+1).
 * Owned by Member 2 (JDBC, Generics, Collections, I/O & Threads).
 */
public class AuditLogRepository {

    private final DatabaseConnectionManager connectionManager;

    public AuditLogRepository(DatabaseConnectionManager connectionManager) {
        this.connectionManager = connectionManager;
    }

    public AuditLog append(Long actorUserId, String action, String entityType, String entityId, String details)
            throws DatabaseOperationException {
        Instant now = Instant.now();
        String sql = """
                INSERT INTO audit_logs (actor_user_id, action, entity_type, entity_id, details, created_at)
                VALUES (?, ?, ?, ?, ?, ?)
                """;
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            if (actorUserId != null) {
                ps.setLong(1, actorUserId);
            } else {
                ps.setNull(1, Types.INTEGER);
            }
            ps.setString(2, action);
            ps.setString(3, entityType);
            ps.setString(4, entityId);
            ps.setString(5, details);
            ps.setString(6, now.toString());
            ps.executeUpdate();
            long id = 0L;
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    id = keys.getLong(1);
                }
            }
            return new AuditLog(id, actorUserId, null, action, entityType, entityId, details, now);
        } catch (SQLException e) {
            throw new DatabaseOperationException("Failed to write audit log entry.", e);
        }
    }

    public List<AuditLog> findRecent(int limit) throws DatabaseOperationException {
        String sql = """
                SELECT a.id, a.actor_user_id, COALESCE(u.username, 'system') AS actor_username,
                       a.action, a.entity_type, a.entity_id, a.details, a.created_at
                FROM audit_logs a
                LEFT JOIN users u ON u.id = a.actor_user_id
                ORDER BY a.created_at DESC, a.id DESC
                LIMIT ?
                """;
        List<AuditLog> list = new ArrayList<>();
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, Math.max(1, Math.min(limit, 500)));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    long rawActor = rs.getLong("actor_user_id");
                    Long actorId = rs.wasNull() ? null : rawActor;
                    list.add(new AuditLog(
                            rs.getLong("id"),
                            actorId,
                            rs.getString("actor_username"),
                            rs.getString("action"),
                            rs.getString("entity_type"),
                            rs.getString("entity_id"),
                            rs.getString("details"),
                            Instant.parse(rs.getString("created_at"))
                    ));
                }
            }
            return list;
        } catch (SQLException e) {
            throw new DatabaseOperationException("Failed to fetch recent audit logs.", e);
        }
    }
}
