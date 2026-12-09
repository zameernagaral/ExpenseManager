package com.ledgerlite.model;

import java.time.Instant;

/**
 * DB-editable legal or informational document (privacy, terms, about).
 * Owned by Member 1 (Core OOP, Domain & Exceptions).
 */
public record LegalDocument(
        String slug,
        String title,
        String bodyMarkdown,
        Long updatedBy,
        Instant updatedAt
) implements Identifiable<String> {

    @Override
    public String getId() {
        return slug;
    }
}
