package com.ledgerlite.model;

import java.time.Instant;

/**
 * Immutable audit log record for auth and admin/security mutations.
 * Owned by Member 1 (Core OOP, Domain & Exceptions).
 */
public record AuditLog(
        Long id,
        Long actorUserId,
        String actorUsername,
        String action,
        String entityType,
        String entityId,
        String details,
        Instant createdAt
) implements Identifiable<Long> {

    @Override
    public Long getId() {
        return id;
    }
}
