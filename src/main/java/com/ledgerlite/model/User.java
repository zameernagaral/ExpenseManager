package com.ledgerlite.model;

import com.ledgerlite.enums.UserRole;

import java.time.Instant;
import java.util.Objects;

/**
 * Authenticated LedgerLite user (STUDENT or ADMIN).
 * Owned by Member 1 (Core OOP, Domain & Exceptions).
 */
public class User implements Identifiable<Long> {

    private Long id;
    private String username;
    private String fullName;
    private String passwordHash;
    private String passwordSalt;
    private final UserRole role;
    private long monthlyAllowancePaise;
    private boolean active;
    private Instant consentAcceptedAt;
    private Instant createdAt;
    private Instant deletedAt;

    public User(
            Long id,
            String username,
            String fullName,
            String passwordHash,
            String passwordSalt,
            UserRole role,
            long monthlyAllowancePaise,
            boolean active,
            Instant consentAcceptedAt,
            Instant createdAt,
            Instant deletedAt
    ) {
        this.id = id;
        this.username = username;
        this.fullName = fullName;
        this.passwordHash = passwordHash;
        this.passwordSalt = passwordSalt;
        this.role = role;
        this.monthlyAllowancePaise = monthlyAllowancePaise;
        this.active = active;
        this.consentAcceptedAt = consentAcceptedAt;
        this.createdAt = createdAt;
        this.deletedAt = deletedAt;
    }

    @Override
    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        if (this.id != null) throw new IllegalStateException("User ID is already assigned.");
        this.id = id;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    public String getPasswordSalt() {
        return passwordSalt;
    }

    public void setPasswordSalt(String passwordSalt) {
        this.passwordSalt = passwordSalt;
    }

    public UserRole getRole() {
        return role;
    }

    public long getMonthlyAllowancePaise() {
        return monthlyAllowancePaise;
    }

    public void setMonthlyAllowancePaise(long monthlyAllowancePaise) {
        this.monthlyAllowancePaise = monthlyAllowancePaise;
    }

    public double getMonthlyAllowanceRupees() {
        return monthlyAllowancePaise / 100.0;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public Instant getConsentAcceptedAt() {
        return consentAcceptedAt;
    }

    public void setConsentAcceptedAt(Instant consentAcceptedAt) {
        this.consentAcceptedAt = consentAcceptedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getDeletedAt() {
        return deletedAt;
    }

    public void setDeletedAt(Instant deletedAt) {
        this.deletedAt = deletedAt;
    }

    public boolean isDeleted() {
        return deletedAt != null;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof User user)) return false;
        return Objects.equals(id, user.id) && Objects.equals(username, user.username);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, username);
    }
}
