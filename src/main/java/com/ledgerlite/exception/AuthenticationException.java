package com.ledgerlite.exception;

/**
 * Thrown on invalid credentials, inactive accounts, missing consent, or expired sessions.
 * Owned by Member 1 (Core OOP, Domain & Exceptions).
 */
public class AuthenticationException extends Exception {

    public AuthenticationException(String message) {
        super(message);
    }

    public AuthenticationException(String message, Throwable cause) {
        super(message, cause);
    }
}
