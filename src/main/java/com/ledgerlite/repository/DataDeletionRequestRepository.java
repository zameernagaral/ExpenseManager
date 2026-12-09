package com.ledgerlite.repository;

import com.ledgerlite.exception.DatabaseOperationException;
import com.ledgerlite.model.DataDeletionRequest;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * SQLite JDBC repository for student self-serve local data deletion requests (joined username, zero N+1).
 * Owned by Member 2 (JDBC, Generics, Collections, I/O & Threads).
 */
public class DataDeletionRequestRepository {

    private final DatabaseConnectionManager connectionManager;

    public DataDeletionRequestRepository(DatabaseConnectionManager connectionManager) {
        this.connectionManager = connectionManager;
    }

    public DataDeletionRequest create(long userId, String reason) throws DatabaseOperationException {
        Instant now = Instant.now();
        String sql = """
                INSERT INTO data_deletion_requests (user_id, reason, status, requested_at)
                VALUES (?, ?, 'PENDING', ?)
                """;
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, userId);
            ps.setString(2, reason != null && !reason.isBlank() ? reason.trim() : "User requested local account deletion.");
            ps.setString(3, now.toString());
            ps.executeUpdate();
            long id = 0L;
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    id = keys.getLong(1);
                }
            }
            return new DataDeletionRequest(id, userId, null, reason, "PENDING", now, null);
        } catch (SQLException e) {
            throw new DatabaseOperationException("Failed to create data deletion request.", e);
        }
    }

    public List<DataDeletionRequest> findAll() throws DatabaseOperationException {
        String sql = """
                SELECT r.id, r.user_id, u.username, r.reason, r.status, r.requested_at, r.resolved_at
                FROM data_deletion_requests r
                INNER JOIN users u ON u.id = r.user_id
                ORDER BY r.requested_at DESC, r.id DESC
                """;
        List<DataDeletionRequest> list = new ArrayList<>();
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                list.add(mapRow(rs));
            }
            return list;
        } catch (SQLException e) {
            throw new DatabaseOperationException("Failed to list data deletion requests.", e);
        }
    }

    public boolean resolve(long requestId, String status) throws DatabaseOperationException {
        String sql = """
                UPDATE data_deletion_requests
                SET status = ?, resolved_at = ?
                WHERE id = ?
                """;
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, status);
            ps.setString(2, Instant.now().toString());
            ps.setLong(3, requestId);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            throw new DatabaseOperationException("Failed to resolve data deletion request " + requestId, e);
        }
    }

    private DataDeletionRequest mapRow(ResultSet rs) throws SQLException {
        String resolvedStr = rs.getString("resolved_at");
        return new DataDeletionRequest(
                rs.getLong("id"),
                rs.getLong("user_id"),
                rs.getString("username"),
                rs.getString("reason"),
                rs.getString("status"),
                Instant.parse(rs.getString("requested_at")),
                resolvedStr != null ? Instant.parse(resolvedStr) : null
        );
    }
}
