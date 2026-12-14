package com.ledgerlite.config;

import com.ledgerlite.concurrent.BackgroundTaskManager;
import com.ledgerlite.exception.DatabaseOperationException;
import com.ledgerlite.io.CsvStreamHandler;
import com.ledgerlite.repository.AppSettingsRepository;
import com.ledgerlite.repository.AuditLogRepository;
import com.ledgerlite.repository.BudgetRepository;
import com.ledgerlite.repository.DataDeletionRequestRepository;
import com.ledgerlite.repository.DatabaseConnectionManager;
import com.ledgerlite.repository.DatabaseInitializer;
import com.ledgerlite.repository.LegalDocumentRepository;
import com.ledgerlite.repository.SessionRepository;
import com.ledgerlite.repository.TransactionRepository;
import com.ledgerlite.repository.UserRepository;
import com.ledgerlite.service.AdminService;
import com.ledgerlite.service.AnalyticsService;
import com.ledgerlite.service.AuthService;
import com.ledgerlite.service.BudgetService;
import com.ledgerlite.service.LedgerService;
import com.ledgerlite.service.SessionManager;
import com.ledgerlite.service.SiteContentService;

/**
 * Dependency wiring container initializing the real SQLite database, repositories,
 * role-isolated services, and background worker threads.
 */
public final class ServiceRegistry {

    private final AppConfig config;
    private final DatabaseConnectionManager connectionManager;
    private final DatabaseInitializer databaseInitializer;
    private final SessionManager sessionManager;
    private final AuthService authService;
    private final BudgetService budgetService;
    private final LedgerService ledgerService;
    private final AnalyticsService analyticsService;
    private final AdminService adminService;
    private final SiteContentService siteContentService;
    private final CsvStreamHandler csvStreamHandler;
    private final BackgroundTaskManager backgroundTaskManager;

    private ServiceRegistry(AppConfig config) throws DatabaseOperationException {
        this.config = config;
        this.connectionManager = new DatabaseConnectionManager(config.getDbPath());
        this.databaseInitializer = new DatabaseInitializer(connectionManager, config.isProduction(), config.adminPassword());
        this.databaseInitializer.initializeAndSeed();

        UserRepository userRepo = new UserRepository(connectionManager);
        SessionRepository sessionRepo = new SessionRepository(connectionManager);
        TransactionRepository txRepo = new TransactionRepository(connectionManager);
        BudgetRepository budgetRepo = new BudgetRepository(connectionManager);
        AppSettingsRepository settingsRepo = new AppSettingsRepository(connectionManager);
        LegalDocumentRepository legalRepo = new LegalDocumentRepository(connectionManager);
        AuditLogRepository auditRepo = new AuditLogRepository(connectionManager);
        DataDeletionRequestRepository deletionRepo = new DataDeletionRequestRepository(connectionManager);

        this.sessionManager = new SessionManager(sessionRepo);
        this.authService = new AuthService(userRepo, sessionRepo, auditRepo, deletionRepo, sessionManager);
        this.budgetService = new BudgetService(budgetRepo, txRepo, settingsRepo, sessionManager);
        this.ledgerService = new LedgerService(txRepo, budgetService, sessionManager);
        this.analyticsService = new AnalyticsService(txRepo, budgetService, sessionManager);
        this.adminService = new AdminService(
                userRepo, sessionRepo, settingsRepo, legalRepo, auditRepo,
                deletionRepo, connectionManager, databaseInitializer, sessionManager
        );
        this.siteContentService = new SiteContentService(settingsRepo, legalRepo, connectionManager);
        this.csvStreamHandler = new CsvStreamHandler(txRepo, sessionManager);
        this.backgroundTaskManager = new BackgroundTaskManager(
                budgetService, csvStreamHandler, connectionManager, config.getBackupDir(), sessionManager
        );

        this.ledgerService.setOnLedgerMutated(
                pair -> backgroundTaskManager.getBudgetMonitorThread().requestEvaluation(pair.key(), pair.value())
        );
        this.backgroundTaskManager.start();
    }

    public static ServiceRegistry bootstrap(AppConfig config) throws DatabaseOperationException {
        return new ServiceRegistry(config);
    }

    public AppConfig getConfig() {
        return config;
    }

    public DatabaseConnectionManager getConnectionManager() {
        return connectionManager;
    }

    public DatabaseInitializer getDatabaseInitializer() {
        return databaseInitializer;
    }

    public SessionManager getSessionManager() {
        return sessionManager;
    }

    public AuthService getAuthService() {
        return authService;
    }

    public BudgetService getBudgetService() {
        return budgetService;
    }

    public LedgerService getLedgerService() {
        return ledgerService;
    }

    public AnalyticsService getAnalyticsService() {
        return analyticsService;
    }

    public AdminService getAdminService() {
        return adminService;
    }

    public SiteContentService getSiteContentService() {
        return siteContentService;
    }

    public CsvStreamHandler getCsvStreamHandler() {
        return csvStreamHandler;
    }

    public BackgroundTaskManager getBackgroundTaskManager() {
        return backgroundTaskManager;
    }

    public void shutdown() {
        backgroundTaskManager.shutdown();
    }
}
