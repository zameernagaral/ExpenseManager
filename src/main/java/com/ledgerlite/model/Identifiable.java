package com.ledgerlite.model;

/**
 * Contract for persisted domain entities with a typed primary key.
 * Demonstrates generic interface with default and static methods.
 * Owned by Member 1 (Core OOP, Domain & Exceptions).
 */
public interface Identifiable<ID> {

    ID getId();

    default boolean isPersisted() {
        ID id = getId();
        return id != null && isValidKey(id);
    }

    static boolean isValidId(Long id) {
        return id != null && id > 0L;
    }

    private static boolean isValidKey(Object id) {
        if (id instanceof Number n) {
            return n.longValue() > 0L;
        }
        return !id.toString().isBlank();
    }
}
