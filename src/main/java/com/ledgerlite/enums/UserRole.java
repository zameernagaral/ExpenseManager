package com.ledgerlite.enums;

/**
 * Strict role enum governing access control and navigation isolation.
 * Owned by Member 1 (Core OOP, Domain & Exceptions).
 */
public enum UserRole {
    VISITOR("Visitor"),
    STUDENT("Student"),
    ADMIN("Admin");

    private final String displayLabel;

    UserRole(String displayLabel) {
        this.displayLabel = displayLabel;
    }

    public String getDisplayLabel() {
        return displayLabel;
    }

    public boolean isAuthenticated() {
        return this == STUDENT || this == ADMIN;
    }
}
