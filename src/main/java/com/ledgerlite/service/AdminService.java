package com.ledgerlite.service;

import com.ledgerlite.enums.UserRole;
import com.ledgerlite.exception.AuthenticationException;
import com.ledgerlite.exception.DatabaseOperationException;
import com.ledgerlite.model.AuditLog;
import com.ledgerlite.model.DataDeletionRequest;
import com.ledgerlite.model.LegalDocument;
import com.ledgerlite.model.User;
import com.ledgerlite.repository.AppSettingsRepository;
import com.ledgerlite.repository.AuditLogRepository;
import com.ledgerlite.repository.DataDeletionRequestRepository;
import com.ledgerlite.repository.DatabaseConnectionManager;
import com.ledgerlite.repository.DatabaseInitializer;
import com.ledgerlite.repository.LegalDocumentRepository;
import com.ledgerlite.repository.SessionRepository;
import com.ledgerlite.repository.UserRepository;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Strictly role-isolated Admin Control Plane service.
 * Every public method enforces UserRole.ADMIN via SessionManager.requireRole(ADMIN)
 * and records an immutable audit_logs entry on every mutation.
 * Owned by Member 2 (JDBC, Generics, Collections, I/O & Threads).
 */
public class AdminService {

    private final UserRepository userRepository;
    private final SessionRepository sessionRepository;
    private final AppSettingsRepository settingsRepository;
    private final LegalDocumentRepository legalDocumentRepository;
    private final AuditLogRepository auditLogRepository;
    private final DataDeletionRequestRepository deletionRequestRepository;
    private final DatabaseConnectionManager connectionManager;
    private final DatabaseInitializer databaseInitializer;
    private final SessionManager sessionManager;

    public AdminService(
            UserRepository userRepository,
            SessionRepository sessionRepository,
            AppSettingsRepository settingsRepository,
            LegalDocumentRepository legalDocumentRepository,
            AuditLogRepository auditLogRepository,
            DataDeletionRequestRepository deletionRequestRepository,
            DatabaseConnectionManager connectionManager,
            DatabaseInitializer databaseInitializer,
            SessionManager sessionManager
    ) {
        this.userRepository = userRepository;
        this.sessionRepository = sessionRepository;
        this.settingsRepository = settingsRepository;
        this.legalDocumentRepository = legalDocumentRepository;
        this.auditLogRepository = auditLogRepository;
        this.deletionRequestRepository = deletionRequestRepository;
        this.connectionManager = connectionManager;
        this.databaseInitializer = databaseInitializer;
        this.sessionManager = sessionManager;
    }

    public List<User> listUsers() throws DatabaseOperationException {
        sessionManager.requireRole(UserRole.ADMIN);
        return userRepository.findAll();
    }

    public User createStudentAccount(
            String rawUsername,
            String fullName,
            String rawPassword,
            long monthlyAllowancePaise
    ) throws AuthenticationException, DatabaseOperationException {
        User admin = sessionManager.requireRole(UserRole.ADMIN);
        String normalized = PasswordHasher.normalizeUsername(rawUsername);
        if (!AuthService.VALID_USERNAME.matcher(normalized).matches()) {
            throw new AuthenticationException("Username must be 3–32 characters.");
        }
        if (fullName == null || fullName.trim().length() < 2 || fullName.trim().length() > 80) {
            throw new AuthenticationException("Full name must be between 2 and 80 characters.");
        }
        if (rawPassword == null || rawPassword.length() < 6 || rawPassword.length() > 128) {
            throw new AuthenticationException("Password must be between 6 and 128 characters.");
        }
        if (userRepository.findByUsername(normalized).isPresent()) {
            throw new AuthenticationException("Username '" + normalized + "' already exists.");
        }

        PasswordHasher.SaltedHash salted = PasswordHasher.hashPassword(rawPassword);
        User student = new User(
                null, normalized, fullName.trim(), salted.hashBase64(), salted.saltBase64(),
                UserRole.STUDENT, Math.max(0L, monthlyAllowancePaise), true,
                Instant.now(), null, null
        );
        User saved = userRepository.save(student);
        auditLogRepository.append(admin.getId(), "ADMIN_CREATE_USER", "USER",
                String.valueOf(saved.getId()), "Created student account '" + saved.getUsername() + "'");
        return saved;
    }

    public boolean toggleUserActive(long targetUserId, boolean active) throws DatabaseOperationException {
        User admin = sessionManager.requireRole(UserRole.ADMIN);
        if (admin.getId() != null && admin.getId() == targetUserId && !active) {
            throw new IllegalArgumentException("Admin cannot deactivate their own active account.");
        }
        boolean changed = userRepository.setActive(targetUserId, active);
        if (changed) {
            if (!active) {
                sessionRepository.revokeAllForUser(targetUserId);
            }
            auditLogRepository.append(admin.getId(),
                    active ? "ADMIN_ACTIVATE_USER" : "ADMIN_DEACTIVATE_USER",
                    "USER", String.valueOf(targetUserId),
                    "Set user active=" + active);
        }
        return changed;
    }

    public Map<String, String> getSettings() throws DatabaseOperationException {
        sessionManager.requireRole(UserRole.ADMIN);
        return settingsRepository.getAll();
    }

    public void updateSetting(String key, String value) throws DatabaseOperationException {
        User admin = sessionManager.requireRole(UserRole.ADMIN);
        if (key == null || key.isBlank()) {
            throw new IllegalArgumentException("Setting key cannot be blank.");
        }
        if ("warning_threshold_pct".equals(key.trim())) {
            int pct = Integer.parseInt(value.trim());
            if (pct < 10 || pct > 99) {
                throw new IllegalArgumentException("Warning threshold must be between 10 and 99%.");
            }
        }
        settingsRepository.upsert(key, value, admin.getId());
        auditLogRepository.append(admin.getId(), "ADMIN_UPDATE_SETTING", "APP_SETTING",
                key.trim(), "Updated setting '" + key.trim() + "'");
    }

    public List<LegalDocument> listLegalDocuments() throws DatabaseOperationException {
        sessionManager.requireRole(UserRole.ADMIN);
        return legalDocumentRepository.findAll();
    }

    public LegalDocument updateLegalDocument(String slug, String title, String bodyMarkdown)
            throws DatabaseOperationException {
        User admin = sessionManager.requireRole(UserRole.ADMIN);
        LegalDocument updated = legalDocumentRepository.upsert(slug, title, bodyMarkdown, admin.getId());
        auditLogRepository.append(admin.getId(), "ADMIN_UPDATE_LEGAL_DOC", "LEGAL_DOCUMENT",
                updated.slug(), "Updated legal document '" + updated.slug() + "'");
        return updated;
    }

    public List<AuditLog> listAuditLogs(int limit) throws DatabaseOperationException {
        sessionManager.requireRole(UserRole.ADMIN);
        return auditLogRepository.findRecent(limit);
    }

    public List<DataDeletionRequest> listDataDeletionRequests() throws DatabaseOperationException {
        sessionManager.requireRole(UserRole.ADMIN);
        return deletionRequestRepository.findAll();
    }

    public boolean resolveDataDeletionRequest(long requestId, long targetUserId, String status)
            throws DatabaseOperationException {
        User admin = sessionManager.requireRole(UserRole.ADMIN);
        if (!"COMPLETED".equals(status) && !"DISMISSED".equals(status)) {
            throw new IllegalArgumentException("Resolution status must be COMPLETED or DISMISSED.");
        }
        boolean resolved = deletionRequestRepository.resolve(requestId, targetUserId, status);
        if (resolved) {
            auditLogRepository.append(admin.getId(), "ADMIN_RESOLVE_DELETION", "DATA_DELETION_REQUEST",
                    String.valueOf(requestId), "Marked request " + status + " for user " + targetUserId);
        }
        return resolved;
    }

    public void resetAndReseedDemo() throws DatabaseOperationException {
        User admin = sessionManager.requireRole(UserRole.ADMIN);
        databaseInitializer.resetAndReseedDemo(admin.getId());
        // Re-bind current admin session to the newly reseeded admin record so admin stays logged in cleanly
        User reseededAdmin = userRepository.findByUsername("admin")
                .orElseThrow(() -> new DatabaseOperationException("Reseeded admin account not found."));
        String freshToken = PasswordHasher.generateOpaqueToken();
        sessionRepository.create(reseededAdmin.getId(), freshToken, Instant.now().plusSeconds(43_200));
        sessionManager.establish(reseededAdmin, freshToken);
    }

    public DatabaseConnectionManager.DatabaseHealth getDatabaseHealth() throws DatabaseOperationException {
        sessionManager.requireRole(UserRole.ADMIN);
        return connectionManager.ping();
    }
}
