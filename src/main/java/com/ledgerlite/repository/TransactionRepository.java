package com.ledgerlite.repository;

import com.ledgerlite.enums.ExpenseCategory;
import com.ledgerlite.enums.PaymentMode;
import com.ledgerlite.enums.TransactionType;
import com.ledgerlite.exception.DatabaseOperationException;
import com.ledgerlite.model.Expense;
import com.ledgerlite.model.Income;
import com.ledgerlite.model.RecurringExpense;
import com.ledgerlite.model.Transaction;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.TreeSet;

/**
 * SQLite JDBC repository for polymorphic Transaction entities (Expense, RecurringExpense, Income).
 * Supports soft deletes, restore (Undo), batch ACID import, and cursor-based pagination.
 * Owned by Member 2 (JDBC, Generics, Collections, I/O & Threads).
 */
public class TransactionRepository implements GenericRepository<Transaction, Long> {

    private final DatabaseConnectionManager connectionManager;

    public TransactionRepository(DatabaseConnectionManager connectionManager) {
        this.connectionManager = connectionManager;
    }

    @Override
    public Transaction save(Transaction tx) throws DatabaseOperationException {
        try (Connection conn = connectionManager.getConnection()) {
            return saveWithConnection(conn, tx);
        } catch (SQLException e) {
            throw new DatabaseOperationException("Failed to insert transaction.", e);
        }
    }

    /**
     * Inserts a batch of transactions atomically inside one ACID transaction.
     * Any failure rolls back the entire batch.
     */
    public List<Transaction> saveAllAtomic(List<Transaction> transactions) throws DatabaseOperationException {
        List<Transaction> saved = new ArrayList<>(transactions.size());
        try (Connection conn = connectionManager.getConnection()) {
            conn.setAutoCommit(false);
            try {
                for (Transaction tx : transactions) {
                    saved.add(saveWithConnection(conn, tx));
                }
                conn.commit();
                return saved;
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new DatabaseOperationException("Atomic transaction batch failed and was rolled back.", e);
        }
    }

    private Transaction saveWithConnection(Connection conn, Transaction tx) throws SQLException {
        Instant now = Instant.now();
        String sql = """
                INSERT INTO transactions (user_id, type, category, payment_mode, amount_paise,
                                          note, tx_date, recurrence_days, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;
        try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, tx.getUserId());
            ps.setString(2, tx.getType().name());
            ps.setString(3, tx.getCategory().name());
            ps.setString(4, tx.getPaymentMode().name());
            ps.setLong(5, tx.getAmountPaise());
            ps.setString(6, tx.getNote());
            ps.setString(7, tx.getTxDate().toString());
            ps.setInt(8, tx.getRecurrenceDays());
            ps.setString(9, now.toString());
            ps.setString(10, now.toString());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    tx.setId(keys.getLong(1));
                }
            }
            tx.setCreatedAt(now);
            tx.setUpdatedAt(now);
            return tx;
        }
    }

    @Override
    public Optional<Transaction> findById(Long id) throws DatabaseOperationException {
        String sql = "SELECT * FROM transactions WHERE id = ? AND deleted_at IS NULL";
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapRow(rs)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new DatabaseOperationException("Failed to fetch transaction " + id, e);
        }
    }

    @Override
    public List<Transaction> findAll() throws DatabaseOperationException {
        String sql = "SELECT * FROM transactions WHERE deleted_at IS NULL ORDER BY tx_date DESC, id DESC";
        return queryList(sql, ps -> {});
    }

    public List<Transaction> findByUserAndMonth(long userId, YearMonth month) throws DatabaseOperationException {
        String start = month.atDay(1).toString();
        String end = month.atEndOfMonth().toString();
        String sql = """
                SELECT * FROM transactions
                WHERE user_id = ? AND deleted_at IS NULL AND tx_date >= ? AND tx_date <= ?
                ORDER BY tx_date DESC, id DESC
                """;
        return queryList(sql, ps -> {
            ps.setLong(1, userId);
            ps.setString(2, start);
            ps.setString(3, end);
        });
    }

    /**
     * Filtered query with optional cursor pagination (cursorId = last seen transaction ID).
     */
    public List<Transaction> findFiltered(
            long userId,
            ExpenseCategory category,
            PaymentMode paymentMode,
            LocalDate fromDate,
            LocalDate toDate,
            String keyword,
            Long cursorId,
            int limit
    ) throws DatabaseOperationException {
        StringBuilder sql = new StringBuilder(
                "SELECT * FROM transactions WHERE user_id = ? AND deleted_at IS NULL"
        );
        List<Object> params = new ArrayList<>();
        params.add(userId);

        if (category != null) {
            sql.append(" AND category = ?");
            params.add(category.name());
        }
        if (paymentMode != null) {
            sql.append(" AND payment_mode = ?");
            params.add(paymentMode.name());
        }
        if (fromDate != null) {
            sql.append(" AND tx_date >= ?");
            params.add(fromDate.toString());
        }
        if (toDate != null) {
            sql.append(" AND tx_date <= ?");
            params.add(toDate.toString());
        }
        if (keyword != null && !keyword.isBlank()) {
            sql.append(" AND LOWER(note) LIKE ?");
            params.add("%" + keyword.trim().toLowerCase() + "%");
        }
        if (cursorId != null && cursorId > 0L) {
            sql.append(" AND (tx_date, id) < (SELECT tx_date, id FROM transactions WHERE user_id = ? AND id = ?)");
            params.add(userId);
            params.add(cursorId);
        }
        sql.append(" ORDER BY tx_date DESC, id DESC");
        if (limit > 0) {
            sql.append(" LIMIT ?");
            params.add(limit);
        }

        return queryList(sql.toString(), ps -> {
            for (int i = 0; i < params.size(); i++) {
                Object p = params.get(i);
                if (p instanceof Long l) {
                    ps.setLong(i + 1, l);
                } else if (p instanceof Integer in) {
                    ps.setInt(i + 1, in);
                } else {
                    ps.setString(i + 1, p.toString());
                }
            }
        });
    }

    /**
     * Returns sorted distinct YYYY-MM months with active transactions for a user using TreeSet.
     */
    public TreeSet<String> findActiveMonths(long userId) throws DatabaseOperationException {
        String sql = """
                SELECT DISTINCT substr(tx_date, 1, 7) AS ym
                FROM transactions
                WHERE user_id = ? AND deleted_at IS NULL
                """;
        TreeSet<String> months = new TreeSet<>();
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String ym = rs.getString("ym");
                    if (ym != null && !ym.isBlank()) {
                        months.add(ym);
                    }
                }
            }
            return months;
        } catch (SQLException e) {
            throw new DatabaseOperationException("Failed to fetch active months for user " + userId, e);
        }
    }

    public long sumCategoryExpenseForMonth(
            long userId,
            ExpenseCategory category,
            YearMonth month,
            Long excludeTxId
    ) throws DatabaseOperationException {
        String start = month.atDay(1).toString();
        String end = month.atEndOfMonth().toString();
        String sql = excludeTxId == null
                ? """
                  SELECT COALESCE(SUM(amount_paise), 0)
                  FROM transactions
                  WHERE user_id = ? AND deleted_at IS NULL
                    AND type IN ('EXPENSE', 'RECURRING')
                    AND category = ? AND tx_date >= ? AND tx_date <= ?
                  """
                : """
                  SELECT COALESCE(SUM(amount_paise), 0)
                  FROM transactions
                  WHERE user_id = ? AND deleted_at IS NULL
                    AND type IN ('EXPENSE', 'RECURRING')
                    AND category = ? AND tx_date >= ? AND tx_date <= ?
                    AND id <> ?
                  """;
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, userId);
            ps.setString(2, category.name());
            ps.setString(3, start);
            ps.setString(4, end);
            if (excludeTxId != null) {
                ps.setLong(5, excludeTxId);
            }
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getLong(1) : 0L;
            }
        } catch (SQLException e) {
            throw new DatabaseOperationException("Failed to sum monthly category expenses.", e);
        }
    }

    @Override
    public boolean update(Transaction tx) throws DatabaseOperationException {
        Instant now = Instant.now();
        String sql = """
                UPDATE transactions
                SET type = ?, category = ?, payment_mode = ?, amount_paise = ?,
                    note = ?, tx_date = ?, recurrence_days = ?, updated_at = ?
                WHERE id = ? AND user_id = ? AND deleted_at IS NULL AND updated_at = ?
                """;
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, tx.getType().name());
            ps.setString(2, tx.getCategory().name());
            ps.setString(3, tx.getPaymentMode().name());
            ps.setLong(4, tx.getAmountPaise());
            ps.setString(5, tx.getNote());
            ps.setString(6, tx.getTxDate().toString());
            ps.setInt(7, tx.getRecurrenceDays());
            ps.setString(8, now.toString());
            ps.setLong(9, tx.getId());
            ps.setLong(10, tx.getUserId());
            ps.setString(11, tx.getUpdatedAt().toString());
            boolean updated = ps.executeUpdate() > 0;
            if (updated) {
                tx.setUpdatedAt(now);
            }
            return updated;
        } catch (SQLException e) {
            throw new DatabaseOperationException("Failed to update transaction " + tx.getId(), e);
        }
    }

    @Override
    public boolean deleteById(Long id) throws DatabaseOperationException {
        Instant now = Instant.now();
        String sql = "UPDATE transactions SET deleted_at = ?, updated_at = ? WHERE id = ? AND deleted_at IS NULL";
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, now.toString());
            ps.setString(2, now.toString());
            ps.setLong(3, id);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            throw new DatabaseOperationException("Failed to soft-delete transaction " + id, e);
        }
    }

    public boolean restoreById(long id, long userId) throws DatabaseOperationException {
        Instant now = Instant.now();
        String sql = """
                UPDATE transactions
                SET deleted_at = NULL, updated_at = ?
                WHERE id = ? AND user_id = ? AND deleted_at IS NOT NULL
                """;
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, now.toString());
            ps.setLong(2, id);
            ps.setLong(3, userId);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            throw new DatabaseOperationException("Failed to restore soft-deleted transaction " + id, e);
        }
    }

    @FunctionalInterface
    private interface StatementBinder {
        void bind(PreparedStatement ps) throws SQLException;
    }

    private List<Transaction> queryList(String sql, StatementBinder binder) throws DatabaseOperationException {
        List<Transaction> results = new ArrayList<>();
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            binder.bind(ps);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    results.add(mapRow(rs));
                }
            }
            return results;
        } catch (SQLException e) {
            throw new DatabaseOperationException("Failed to query transactions.", e);
        }
    }

    private Transaction mapRow(ResultSet rs) throws SQLException {
        Long id = rs.getLong("id");
        long userId = rs.getLong("user_id");
        TransactionType type = TransactionType.valueOf(rs.getString("type"));
        ExpenseCategory category = ExpenseCategory.valueOf(rs.getString("category"));
        PaymentMode mode = PaymentMode.valueOf(rs.getString("payment_mode"));
        long amountPaise = rs.getLong("amount_paise");
        String note = rs.getString("note");
        LocalDate txDate = LocalDate.parse(rs.getString("tx_date"));
        int recurrenceDays = rs.getInt("recurrence_days");
        Instant createdAt = Instant.parse(rs.getString("created_at"));
        Instant updatedAt = Instant.parse(rs.getString("updated_at"));
        String deletedStr = rs.getString("deleted_at");
        Instant deletedAt = deletedStr != null ? Instant.parse(deletedStr) : null;

        return switch (type) {
            case EXPENSE -> new Expense(id, userId, category, mode, amountPaise, note, txDate,
                    createdAt, updatedAt, deletedAt);
            case RECURRING -> new RecurringExpense(id, userId, category, mode, amountPaise, note, txDate,
                    recurrenceDays, createdAt, updatedAt, deletedAt);
            case INCOME -> new Income(id, userId, category, mode, amountPaise, note, txDate,
                    createdAt, updatedAt, deletedAt);
        };
    }
}
