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
}
