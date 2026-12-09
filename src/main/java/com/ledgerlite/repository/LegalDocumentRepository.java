package com.ledgerlite.repository;

import com.ledgerlite.exception.DatabaseOperationException;
import com.ledgerlite.model.LegalDocument;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * SQLite JDBC repository for DB-editable legal documents (privacy, terms, about).
 * Owned by Member 2 (JDBC, Generics, Collections, I/O & Threads).
 */
public class LegalDocumentRepository {

    private final DatabaseConnectionManager connectionManager;

    public LegalDocumentRepository(DatabaseConnectionManager connectionManager) {
        this.connectionManager = connectionManager;
    }

    public List<LegalDocument> findAll() throws DatabaseOperationException {
        String sql = "SELECT * FROM legal_documents ORDER BY slug ASC";
        List<LegalDocument> list = new ArrayList<>();
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                list.add(mapRow(rs));
            }
            return list;
        } catch (SQLException e) {
            throw new DatabaseOperationException("Failed to list legal documents.", e);
        }
    }

    public Optional<LegalDocument> findBySlug(String slug) throws DatabaseOperationException {
        String sql = "SELECT * FROM legal_documents WHERE slug = ?";
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, slug);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapRow(rs)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new DatabaseOperationException("Failed to fetch legal document '" + slug + "'.", e);
        }
    }

    public LegalDocument upsert(String slug, String title, String bodyMarkdown, Long updatedBy)
            throws DatabaseOperationException {
        Instant now = Instant.now();
        String sql = """
                INSERT INTO legal_documents (slug, title, body_markdown, updated_by, updated_at)
                VALUES (?, ?, ?, ?, ?)
                ON CONFLICT(slug) DO UPDATE SET
                    title = excluded.title,
                    body_markdown = excluded.body_markdown,
                    updated_by = excluded.updated_by,
                    updated_at = excluded.updated_at
                """;
        try (Connection conn = connectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, slug.trim().toLowerCase());
            ps.setString(2, title.trim());
            ps.setString(3, bodyMarkdown.trim());
            if (updatedBy != null) {
                ps.setLong(4, updatedBy);
            } else {
                ps.setNull(4, Types.INTEGER);
            }
            ps.setString(5, now.toString());
            ps.executeUpdate();
            return new LegalDocument(slug.trim().toLowerCase(), title.trim(), bodyMarkdown.trim(), updatedBy, now);
        } catch (SQLException e) {
            throw new DatabaseOperationException("Failed to upsert legal document '" + slug + "'.", e);
        }
    }

    private LegalDocument mapRow(ResultSet rs) throws SQLException {
        long rawUpdatedBy = rs.getLong("updated_by");
        Long updatedBy = rs.wasNull() ? null : rawUpdatedBy;
        return new LegalDocument(
                rs.getString("slug"),
                rs.getString("title"),
                rs.getString("body_markdown"),
                updatedBy,
                Instant.parse(rs.getString("updated_at"))
        );
    }
}
