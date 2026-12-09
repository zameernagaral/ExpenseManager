package com.ledgerlite.model;

import java.time.Instant;

/**
 * Self-serve local account/data deletion request submitted by a student.
 * Owned by Member 1 (Core OOP, Domain & Exceptions).
 */
public record DataDeletionRequest(
        Long id,
        long userId,
        String username,
        String reason,
        String status,
        Instant requestedAt,
        Instant resolvedAt
) implements Identifiable<Long> {

    @Override
    public Long getId() {
        return id;
    }
}
