package com.ledgerlite.exception;

/**
 * Thrown by deny-by-default RBAC and IDOR ownership guards when a caller lacks permission.
 * Owned by Member 1 (Core OOP, Domain & Exceptions).
 */
public class UnauthorizedRoleException extends SecurityException {

    public UnauthorizedRoleException(String message) {
        super(message);
    }
}
