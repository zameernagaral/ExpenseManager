package com.ledgerlite.repository;

import com.ledgerlite.enums.UserRole;
import com.ledgerlite.exception.DatabaseOperationException;
import com.ledgerlite.model.User;
import com.ledgerlite.service.PasswordHasher;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * SQLite JDBC repository for User entities.
 * Owned by Member 2 (JDBC, Generics, Collections, I/O & Threads).
 */
public class UserRepository implements GenericRepository<User, Long> {

    private final DatabaseConnectionManager connectionManager;

    public UserRepository(DatabaseConnectionManager connectionManager) {
        this.connectionManager = connectionManager;
    }

    @Override
    public User save(User user) throws DatabaseOperationException {
        Instant now = Instant.now();
        String sql = """
                INSERT INTO users (username, full_name, password_hash, password_salt, role,
                                   monthly_allowance, is_active, consent_accepted_at, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, PasswordHasher.normalizeUsername(user.getUsername()));
            ps.setString(2, user.getFullName().trim());
            ps.setString(3, user.getPasswordHash());
            ps.setString(4, user.getPasswordSalt());
            ps.setString(5, user.getRole().name());
            ps.setLong(6, user.getMonthlyAllowancePaise());
            ps.setInt(7, user.isActive() ? 1 : 0);
            Instant consent = user.getConsentAcceptedAt() != null ? user.getConsentAcceptedAt() : now;
            ps.setString(8, consent.toString());
            ps.setString(9, now.toString());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    user.setId(keys.getLong(1));
                }
            }
            user.setConsentAcceptedAt(consent);
            user.setCreatedAt(now);
            return user;
        } catch (SQLException e) {
            throw new DatabaseOperationException("Failed to save user '" + user.getUsername() + "'.", e);
        }
    }

    @Override
    public Optional<User> findById(Long id) throws DatabaseOperationException {
        String sql = "SELECT * FROM users WHERE id = ? AND deleted_at IS NULL";
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapRow(rs)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new DatabaseOperationException("Failed to find user by id " + id, e);
        }
    }

    public Optional<User> findByUsername(String username) throws DatabaseOperationException {
        String normalized = PasswordHasher.normalizeUsername(username);
        String sql = "SELECT * FROM users WHERE username = ? AND deleted_at IS NULL";
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, normalized);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapRow(rs)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new DatabaseOperationException("Failed to find user by username '" + normalized + "'.", e);
        }
    }

    @Override
    public List<User> findAll() throws DatabaseOperationException {
        String sql = "SELECT * FROM users WHERE deleted_at IS NULL ORDER BY role ASC, username ASC";
        List<User> list = new ArrayList<>();
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                list.add(mapRow(rs));
            }
            return list;
        } catch (SQLException e) {
            throw new DatabaseOperationException("Failed to list users.", e);
        }
    }

    @Override
    public boolean update(User user) throws DatabaseOperationException {
        String sql = """
                UPDATE users
                SET full_name = ?, monthly_allowance = ?, is_active = ?
                WHERE id = ? AND deleted_at IS NULL
                """;
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, user.getFullName().trim());
            ps.setLong(2, user.getMonthlyAllowancePaise());
            ps.setInt(3, user.isActive() ? 1 : 0);
            ps.setLong(4, user.getId());
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            throw new DatabaseOperationException("Failed to update user id " + user.getId(), e);
        }
    }

    public boolean setActive(long userId, boolean active) throws DatabaseOperationException {
        String sql = "UPDATE users SET is_active = ? WHERE id = ? AND deleted_at IS NULL";
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, active ? 1 : 0);
            ps.setLong(2, userId);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            throw new DatabaseOperationException("Failed to update active status for user " + userId, e);
        }
    }

    @Override
    public boolean deleteById(Long id) throws DatabaseOperationException {
        // Soft delete preserving audit trail and FK integrity
        String sql = "UPDATE users SET is_active = 0, deleted_at = ? WHERE id = ? AND deleted_at IS NULL";
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, Instant.now().toString());
            ps.setLong(2, id);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            throw new DatabaseOperationException("Failed to soft-delete user " + id, e);
        }
    }

    private User mapRow(ResultSet rs) throws SQLException {
        String deletedStr = rs.getString("deleted_at");
        return new User(
                rs.getLong("id"),
                rs.getString("username"),
                rs.getString("full_name"),
                rs.getString("password_hash"),
                rs.getString("password_salt"),
                UserRole.valueOf(rs.getString("role")),
                rs.getLong("monthly_allowance"),
                rs.getInt("is_active") == 1,
                Instant.parse(rs.getString("consent_accepted_at")),
                Instant.parse(rs.getString("created_at")),
                deletedStr != null ? Instant.parse(deletedStr) : null
        );
    }
}
