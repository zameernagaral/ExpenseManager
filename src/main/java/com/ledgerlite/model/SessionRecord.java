package com.ledgerlite.model;

import java.time.Instant;

/**
 * Persisted authentication session row.
 * Owned by Member 1 (Core OOP, Domain & Exceptions).
 */
public record SessionRecord(
        Long id,
        long userId,
        String token,
        Instant createdAt,
        Instant expiresAt,
        Instant revokedAt
) implements Identifiable<Long> {

    @Override
    public Long getId() {
        return id;
    }

    public boolean isActiveAt(Instant now) {
        return revokedAt == null && expiresAt != null && expiresAt.isAfter(now);
    }
}
