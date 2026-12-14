package com.ledgerlite.service;

import com.ledgerlite.enums.UserRole;
import com.ledgerlite.exception.UnauthorizedRoleException;
import com.ledgerlite.exception.DatabaseOperationException;
import com.ledgerlite.model.User;
import com.ledgerlite.repository.SessionRepository;

import java.util.Optional;

/**
 * Thread-safe in-memory session holder with deny-by-default RBAC and IDOR ownership guards.
 * Owned by Member 2 (JDBC, Generics, Collections, I/O & Threads).
 */
public final class SessionManager {

    private volatile User currentUser;
    private volatile String currentToken;

    private final SessionRepository sessions;

    public SessionManager(SessionRepository sessions) {
        this.sessions = sessions;
    }

    synchronized void establish(User user, String token) {
        this.currentUser = user;
        this.currentToken = token;
    }

    public synchronized void clear() {
        this.currentUser = null;
        this.currentToken = null;
    }

    public Optional<User> getCurrentUser() {
        return Optional.ofNullable(currentUser);
    }

    public Optional<String> getCurrentToken() {
        return Optional.ofNullable(currentToken);
    }

    public UserRole getCurrentRole() {
        User u = currentUser;
        return u != null ? u.getRole() : UserRole.VISITOR;
    }

    public boolean isAuthenticated() {
        return currentUser != null && getCurrentRole().isAuthenticated();
    }

    /**
     * Deny-by-default RBAC check: throws UnauthorizedRoleException unless authenticated with exact role.
     */
    public User requireRole(UserRole requiredRole) {
        User u = requireAuthenticated();
        if (u.getRole() != requiredRole) {
            throw new UnauthorizedRoleException(
                    "Access denied: role " + u.getRole() + " cannot perform " + requiredRole + " action."
            );
        }
        return u;
    }

    /**
     * Requires any authenticated user (STUDENT or ADMIN).
     */
    public synchronized User requireAuthenticated() {
        User u = currentUser;
        if (u == null || !u.getRole().isAuthenticated()) {
            throw new UnauthorizedRoleException("Authentication required.");
        }
        try {
            if (sessions.findActiveByToken(currentToken).filter(s -> s.userId() == u.getId()).isPresent()) {
                return u;
            }
        } catch (DatabaseOperationException e) {
            throw new UnauthorizedRoleException("Unable to verify session.");
        }
        clear();
        throw new UnauthorizedRoleException("Session expired or revoked.");
    }

    /**
     * IDOR guard: verifies the authenticated student owns the target entity.
     */
    public void requireOwnership(long ownerUserId) {
        User u = requireRole(UserRole.STUDENT);
        if (u.getId() == null || u.getId() != ownerUserId) {
            throw new UnauthorizedRoleException("Access denied: resource belongs to another user.");
        }
    }
}
