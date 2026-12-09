package com.ledgerlite.repository;

import com.ledgerlite.enums.ExpenseCategory;
import com.ledgerlite.exception.DatabaseOperationException;
import com.ledgerlite.model.Budget;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * SQLite JDBC repository for monthly category budgets with UNIQUE(user_id, category, month_year) upsert.
 * Owned by Member 2 (JDBC, Generics, Collections, I/O & Threads).
 */
public class BudgetRepository implements GenericRepository<Budget, Long> {

    private final DatabaseConnectionManager connectionManager;

    public BudgetRepository(DatabaseConnectionManager connectionManager) {
        this.connectionManager = connectionManager;
    }

    @Override
    public Budget save(Budget budget) throws DatabaseOperationException {
        return upsert(budget);
    }

    public Budget upsert(Budget budget) throws DatabaseOperationException {
        Instant now = Instant.now();
        String sql = """
                INSERT INTO budgets (user_id, category, month_year, limit_paise, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?)
                ON CONFLICT(user_id, category, month_year) DO UPDATE SET
                    limit_paise = excluded.limit_paise,
                    updated_at = excluded.updated_at
                """;
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, budget.getUserId());
            ps.setString(2, budget.getCategory().name());
            ps.setString(3, budget.getMonthYear());
            ps.setLong(4, budget.getLimitPaise());
            ps.setString(5, now.toString());
            ps.setString(6, now.toString());
            ps.executeUpdate();
            return findByUserCategoryMonth(budget.getUserId(), budget.getCategory(), YearMonth.parse(budget.getMonthYear()))
                    .orElse(budget);
        } catch (SQLException e) {
            throw new DatabaseOperationException("Failed to upsert budget for " + budget.getCategory(), e);
        }
    }

    @Override
    public Optional<Budget> findById(Long id) throws DatabaseOperationException {
        String sql = "SELECT * FROM budgets WHERE id = ?";
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapRow(rs)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new DatabaseOperationException("Failed to find budget " + id, e);
        }
    }

    public Optional<Budget> findByUserCategoryMonth(
            long userId,
            ExpenseCategory category,
            YearMonth month
    ) throws DatabaseOperationException {
        String sql = "SELECT * FROM budgets WHERE user_id = ? AND category = ? AND month_year = ?";
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, userId);
            ps.setString(2, category.name());
            ps.setString(3, month.toString());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapRow(rs)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new DatabaseOperationException("Failed to look up budget.", e);
        }
    }

    public List<Budget> findByUserAndMonth(long userId, YearMonth month) throws DatabaseOperationException {
        String sql = "SELECT * FROM budgets WHERE user_id = ? AND month_year = ? ORDER BY category ASC";
        List<Budget> list = new ArrayList<>();
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, userId);
            ps.setString(2, month.toString());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(mapRow(rs));
                }
            }
            return list;
        } catch (SQLException e) {
            throw new DatabaseOperationException("Failed to list budgets for month " + month, e);
        }
    }

    @Override
    public List<Budget> findAll() throws DatabaseOperationException {
        String sql = "SELECT * FROM budgets ORDER BY month_year DESC, category ASC";
        List<Budget> list = new ArrayList<>();
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                list.add(mapRow(rs));
            }
            return list;
        } catch (SQLException e) {
            throw new DatabaseOperationException("Failed to list all budgets.", e);
        }
    }

    @Override
    public boolean update(Budget budget) throws DatabaseOperationException {
        String sql = "UPDATE budgets SET limit_paise = ?, updated_at = ? WHERE id = ? AND user_id = ?";
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, budget.getLimitPaise());
            ps.setString(2, Instant.now().toString());
            ps.setLong(3, budget.getId());
            ps.setLong(4, budget.getUserId());
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            throw new DatabaseOperationException("Failed to update budget " + budget.getId(), e);
        }
    }

    @Override
    public boolean deleteById(Long id) throws DatabaseOperationException {
        String sql = "DELETE FROM budgets WHERE id = ?";
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, id);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            throw new DatabaseOperationException("Failed to delete budget " + id, e);
        }
    }

    private Budget mapRow(ResultSet rs) throws SQLException {
        return new Budget(
                rs.getLong("id"),
                rs.getLong("user_id"),
                ExpenseCategory.valueOf(rs.getString("category")),
                rs.getString("month_year"),
                rs.getLong("limit_paise"),
                Instant.parse(rs.getString("created_at")),
                Instant.parse(rs.getString("updated_at"))
        );
    }
}
