package com.ledgerlite.service;

import com.ledgerlite.enums.UserRole;
import com.ledgerlite.exception.AuthenticationException;
import com.ledgerlite.exception.DatabaseOperationException;
import com.ledgerlite.model.DataDeletionRequest;
import com.ledgerlite.model.User;
import com.ledgerlite.repository.AuditLogRepository;
import com.ledgerlite.repository.DataDeletionRequestRepository;
import com.ledgerlite.repository.SessionRepository;
import com.ledgerlite.repository.UserRepository;
import com.ledgerlite.ui.SceneRouter;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Role-isolated authentication service using salted PBKDF2WithHmacSHA256,
 * persisted opaque sessions, NFKC username normalization, and audit logging.
 * Owned by Member 2 (JDBC, Generics, Collections, I/O & Threads).
 */
public class AuthService {

    private static final Duration SESSION_TTL = Duration.ofHours(12);
    // Safe non-backtracking regex (no ReDoS): 3–32 ASCII alphanumeric/underscore/dot
    static final Pattern VALID_USERNAME = Pattern.compile("^[a-z0-9][a-z0-9._-]{2,31}$");

    private final java.util.Deque<Long> failedLogins = new java.util.ArrayDeque<>();
    private final UserRepository userRepository;
    private final SessionRepository sessionRepository;
    private final AuditLogRepository auditLogRepository;
    private final DataDeletionRequestRepository deletionRequestRepository;
    private final SessionManager sessionManager;

    public AuthService(
            UserRepository userRepository,
            SessionRepository sessionRepository,
            AuditLogRepository auditLogRepository,
            DataDeletionRequestRepository deletionRequestRepository,
            SessionManager sessionManager
    ) {
        this.userRepository = userRepository;
        this.sessionRepository = sessionRepository;
        this.auditLogRepository = auditLogRepository;
        this.deletionRequestRepository = deletionRequestRepository;
        this.sessionManager = sessionManager;
    }

    public record AuthResult(User user, String token, SceneRouter.Route targetRoute) {
    }

    public synchronized AuthResult login(String rawUsername, String rawPassword)
            throws AuthenticationException, DatabaseOperationException {
        String normalized = PasswordHasher.normalizeUsername(rawUsername);
        if (normalized.isEmpty() || rawPassword == null || rawPassword.isEmpty()) {
            throw new AuthenticationException("Username and password are required.");
        }

        long now = System.nanoTime();
        while (!failedLogins.isEmpty() && now - failedLogins.peekFirst() >= Duration.ofMinutes(1).toNanos()) {
            failedLogins.removeFirst();
        }
        if (failedLogins.size() >= 10) {
            throw new AuthenticationException("Too many sign-in attempts. Try again in a minute.");
        }
        failedLogins.addLast(now);
        Optional<User> maybeUser = userRepository.findByUsername(normalized);
        if (maybeUser.isEmpty()) {
            auditLogRepository.append(null, "LOGIN_FAILED", "USER", normalized, "Unknown username");
            throw new AuthenticationException("Invalid username or password.");
        }

        User user = maybeUser.get();
        if (!user.isActive() || user.isDeleted()) {
            auditLogRepository.append(user.getId(), "LOGIN_BLOCKED", "USER",
                    String.valueOf(user.getId()), "Account is deactivated");
            throw new AuthenticationException("This account is deactivated. Contact the administrator.");
        }

        boolean verified = PasswordHasher.verifyPassword(rawPassword, user.getPasswordHash(), user.getPasswordSalt());
        if (!verified) {
            auditLogRepository.append(user.getId(), "LOGIN_FAILED", "USER",
                    String.valueOf(user.getId()), "Invalid password");
            throw new AuthenticationException("Invalid username or password.");
        }

        failedLogins.removeLast();
        String token = PasswordHasher.generateOpaqueToken();
        sessionRepository.create(user.getId(), token, Instant.now().plus(SESSION_TTL));
        auditLogRepository.append(user.getId(), "LOGIN_SUCCESS", "SESSION",
                String.valueOf(user.getId()), "Authenticated as " + user.getRole());

        sessionManager.establish(user, token);
        SceneRouter.Route target = resolveLandingRoute(user.getRole());
        return new AuthResult(user, token, target);
    }

    /**
     * Strict role-isolated post-login route dispatch:
     * ADMIN -> ADMIN_USERS, STUDENT -> STUDENT_OVERVIEW.
     */
    public static SceneRouter.Route resolveLandingRoute(UserRole role) {
        if (role == UserRole.ADMIN) {
            return SceneRouter.Route.ADMIN_USERS;
        }
        if (role == UserRole.STUDENT) {
            return SceneRouter.Route.STUDENT_OVERVIEW;
        }
        return SceneRouter.Route.LOGIN;
    }

    public User registerStudent(
            String rawUsername,
            String fullName,
            String rawPassword,
            long monthlyAllowancePaise,
            boolean consentAccepted
    ) throws AuthenticationException, DatabaseOperationException {
        if (!consentAccepted) {
            throw new AuthenticationException("You must accept the local-storage privacy notice to register.");
        }
        String normalized = PasswordHasher.normalizeUsername(rawUsername);
        if (!VALID_USERNAME.matcher(normalized).matches()) {
            throw new AuthenticationException(
                    "Username must be 3–32 characters using letters, numbers, dots, underscores, or hyphens."
            );
        }
        if (fullName == null || fullName.trim().length() < 2 || fullName.trim().length() > 80) {
            throw new AuthenticationException("Full name must be between 2 and 80 characters.");
        }
        if (rawPassword == null || rawPassword.length() < 6 || rawPassword.length() > 128) {
            throw new AuthenticationException("Password must be between 6 and 128 characters.");
        }
        if (monthlyAllowancePaise < 0L) {
            throw new AuthenticationException("Monthly allowance cannot be negative.");
        }
        if (userRepository.findByUsername(normalized).isPresent()) {
            throw new AuthenticationException("Username '" + normalized + "' is already taken.");
        }

        PasswordHasher.SaltedHash salted = PasswordHasher.hashPassword(rawPassword);
        User newUser = new User(
                null,
                normalized,
                fullName.trim(),
                salted.hashBase64(),
                salted.saltBase64(),
                UserRole.STUDENT,
                monthlyAllowancePaise,
                true,
                Instant.now(),
                null,
                null
        );
        User saved = userRepository.save(newUser);
        auditLogRepository.append(saved.getId(), "STUDENT_REGISTERED", "USER",
                String.valueOf(saved.getId()), "Self-registered student account");
        return saved;
    }

    public void logout() throws DatabaseOperationException {
        Optional<User> current = sessionManager.getCurrentUser();
        Optional<String> token = sessionManager.getCurrentToken();
        sessionManager.clear();
        if (token.isPresent()) {
            sessionRepository.revokeToken(token.get());
        }
        if (current.isPresent()) {
            auditLogRepository.append(current.get().getId(), "LOGOUT", "SESSION",
                    String.valueOf(current.get().getId()), "User signed out");
        }
    }

    public DataDeletionRequest requestDataDeletion(String reason) throws DatabaseOperationException {
        User student = sessionManager.requireRole(UserRole.STUDENT);
        DataDeletionRequest req = deletionRequestRepository.create(student.getId(), reason);
        auditLogRepository.append(student.getId(), "DATA_DELETION_REQUESTED", "USER",
                String.valueOf(student.getId()), "Student submitted local data deletion request");
        return req;
    }
}
