package com.ledgerlite.integration;

import com.ledgerlite.config.AppConfig;
import com.ledgerlite.config.ServiceRegistry;
import com.ledgerlite.enums.ExpenseCategory;
import com.ledgerlite.enums.PaymentMode;
import com.ledgerlite.enums.UserRole;
import com.ledgerlite.exception.AuthenticationException;
import com.ledgerlite.exception.UnauthorizedRoleException;
import com.ledgerlite.model.Expense;
import com.ledgerlite.model.Transaction;
import com.ledgerlite.model.User;
import com.ledgerlite.service.AuthService;
import com.ledgerlite.ui.SceneRouter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Map;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;

class AuthAndRoleSecurityTest {

    private ServiceRegistry bootstrapTemp(Path tempDir) throws Exception {
        AppConfig config = AppConfig.loadAndValidate(
                Map.of(),
                Map.of("LEDGERLITE_ENV", "development", "LEDGERLITE_HOME", tempDir.toString()),
                new Properties()
        );
        return ServiceRegistry.bootstrap(config);
    }

    @Test
    void enforcesRoleIsolatedRoutingAndDenyByDefaultRbac(@TempDir Path tempDir) throws Exception {
        ServiceRegistry reg = bootstrapTemp(tempDir);
        try {
            // Unauthenticated caller denied everywhere
            assertThrows(UnauthorizedRoleException.class, () -> reg.getAdminService().listUsers());
            assertThrows(UnauthorizedRoleException.class, () -> reg.getLedgerService().filterTransactions(null));

            // Admin login routes strictly to ADMIN_USERS and is blocked from student services
            AuthService.AuthResult adminAuth = reg.getAuthService().login("admin", "admin123");
            assertEquals(UserRole.ADMIN, adminAuth.user().getRole());
            assertEquals(SceneRouter.Route.ADMIN_USERS, adminAuth.targetRoute());
            assertFalse(reg.getAdminService().listUsers().isEmpty());
            assertThrows(UnauthorizedRoleException.class, () -> reg.getLedgerService().filterTransactions(null));
            assertThrows(UnauthorizedRoleException.class, () -> reg.getBudgetService().evaluateMonthlyBudgets(YearMonth.now()));
            assertThrows(UnauthorizedRoleException.class, () -> reg.getAnalyticsService().getMonthlySummary(YearMonth.now()));

            reg.getAuthService().logout();
            assertEquals(UserRole.VISITOR, reg.getSessionManager().getCurrentRole());

            // Student login routes strictly to STUDENT_OVERVIEW and is blocked from admin services
            AuthService.AuthResult studentAuth = reg.getAuthService().login("AARAV", "student123"); // NFKC/case-insensitive
            assertEquals(UserRole.STUDENT, studentAuth.user().getRole());
            assertEquals(SceneRouter.Route.STUDENT_OVERVIEW, studentAuth.targetRoute());
            assertThrows(UnauthorizedRoleException.class, () -> reg.getAdminService().listUsers());
            assertThrows(UnauthorizedRoleException.class, () -> reg.getAdminService().updateSetting("app_title", "HACKED"));
            assertThrows(UnauthorizedRoleException.class, () -> reg.getAdminService().resetAndReseedDemo());
        } finally {
            reg.shutdown();
        }
    }

    @Test
    void blocksIdorCrossStudentModificationAndRequiresRegistrationConsent(@TempDir Path tempDir) throws Exception {
        ServiceRegistry reg = bootstrapTemp(tempDir);
        try {
            // Consent checkbox is mandatory
            assertThrows(AuthenticationException.class, () ->
                    reg.getAuthService().registerStudent("meera", "Meera Nair", "pass1234", 1_000_000L, false));

            User meera = reg.getAuthService().registerStudent("meera", "Meera Nair", "pass1234", 1_000_000L, true);
            assertEquals(UserRole.STUDENT, meera.getRole());

            // Aarav logs in and creates a transaction
            reg.getAuthService().login("aarav", "student123");
            Transaction aaravTx = reg.getLedgerService().addTransaction(
                    new Expense(0L, ExpenseCategory.PERSONAL, PaymentMode.UPI, 15_000L, "Private notebook", LocalDate.now()),
                    true
            );
            reg.getAuthService().logout();

            // Meera logs in and attempts IDOR delete & update on Aarav's transaction
            reg.getAuthService().login("meera", "pass1234");
            assertThrows(UnauthorizedRoleException.class, () -> reg.getLedgerService().softDelete(aaravTx.getId()));
            aaravTx.setNote("Tampered by Meera");
            assertThrows(UnauthorizedRoleException.class, () -> reg.getLedgerService().updateTransaction(aaravTx, true));
        } finally {
            reg.shutdown();
        }
    }

    @Test
    void productionDoesNotInheritDemoAccess(@TempDir Path dir) throws Exception {
        var config = AppConfig.loadAndValidate(Map.of(), Map.of("LEDGERLITE_ENV", "production",
                "LEDGERLITE_HOME", dir.toString(), "LEDGERLITE_ADMIN_PASSWORD", "first-launch-test-only"), new Properties());
        var reg = ServiceRegistry.bootstrap(config);
        try {
            assertThrows(AuthenticationException.class, () -> reg.getAuthService().login("admin", "admin123"));
            assertThrows(AuthenticationException.class, () -> reg.getAuthService().login("aarav", "student123"));
            reg.getAuthService().login("admin", "first-launch-test-only");
            assertEquals(1, reg.getAdminService().listUsers().size());
            assertThrows(IllegalStateException.class, () -> reg.getAdminService().resetAndReseedDemo());
        } finally {
            reg.shutdown();
        }
    }

    @Test
    void restrictsBackgroundWorkToOwner(@TempDir Path dir) throws Exception {
        var reg = bootstrapTemp(dir);
        try {
            var auth = reg.getAuthService();
            var tasks = reg.getBackgroundTaskManager();
            assertThrows(AuthenticationException.class, () -> auth.login("admin' OR '1'='1", "admin123"));
            var login = auth.login("aarav", "student123");
            long other = login.user().getId() + 1;
            assertAll(
                () -> assertThrows(UnauthorizedRoleException.class, () -> tasks.backupDatabaseAsync(null, null)),
                () -> assertThrows(UnauthorizedRoleException.class,
                        () -> reg.getBudgetService().evaluateMonthlyBudgetsForUser(other, YearMonth.now())),
                () -> assertThrows(UnauthorizedRoleException.class,
                        () -> reg.getCsvStreamHandler().importTransactions(dir.resolve("missing.csv"), other))
            );
            new com.ledgerlite.repository.SessionRepository(reg.getConnectionManager()).revokeToken(login.token());
            assertThrows(UnauthorizedRoleException.class, () -> reg.getLedgerService().filterTransactions(null));
            assertFalse(reg.getSessionManager().isAuthenticated());
        } finally {
            reg.shutdown();
        }
    }

    @Test
    void productionUpgradesLegacyDemoOnce(@TempDir Path dir) throws Exception {
        bootstrapTemp(dir).shutdown();
        var env = Map.of("LEDGERLITE_ENV", "production", "LEDGERLITE_HOME", dir.toString());
        var prod = AppConfig.loadAndValidate(Map.of(), env, new Properties());
        assertThrows(IllegalStateException.class, () -> ServiceRegistry.bootstrap(prod));
        ServiceRegistry.bootstrap(AppConfig.loadAndValidate(
                Map.of("LEDGERLITE_ADMIN_PASSWORD", "migration-test-only"), env, new Properties())).shutdown();
        var reg = ServiceRegistry.bootstrap(prod);
        try {
            var auth = reg.getAuthService();
            assertThrows(AuthenticationException.class, () -> auth.login("admin", "admin123"));
            assertThrows(AuthenticationException.class, () -> auth.login("aarav", "student123"));
            auth.login("admin", "migration-test-only");
            auth.logout();
            for (int i = 0; i < 8; i++) {
                assertThrows(AuthenticationException.class, () -> auth.login("unknown", "bad"));
            }
            assertTrue(assertThrows(AuthenticationException.class,
                    () -> auth.login("unknown", "bad")).getMessage().contains("Too many"));
        } finally {
            reg.shutdown();
        }
    }
}
