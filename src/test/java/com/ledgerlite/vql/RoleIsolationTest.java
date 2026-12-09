package com.ledgerlite.vql;

import com.ledgerlite.config.AppConfig;
import com.ledgerlite.enums.UserRole;
import com.ledgerlite.ui.AppShell;
import com.ledgerlite.ui.SceneRouter;
import javafx.scene.control.Label;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Verifies strict role-isolated routing with zero cross-role bleed between STUDENT and ADMIN,
 * plus 404 blocking of /dev/kit in production.
 */
class RoleIsolationTest {

    @Test
    void adminDispatchShowsOnlyAdminTabsAndBlocksStudentRoutes(@TempDir Path tempDir) throws Throwable {
        FxTestHarness.runOnFxThread(() -> {
            AppConfig config = AppConfig.loadAndValidate(
                    Map.of(),
                    Map.of("LEDGERLITE_ENV", "development", "LEDGERLITE_HOME", tempDir.toString()),
                    new Properties()
            );
            AppShell shell = new AppShell();
            SceneRouter router = createRouterWithStubs(config, shell);

            SceneRouter.Route landing = router.dispatchAfterLogin(UserRole.ADMIN, "admin");

            assertEquals(SceneRouter.Route.ADMIN_USERS, landing);
            assertEquals(UserRole.ADMIN, shell.getCurrentRole());
            assertEquals(List.of("Users", "App Settings", "Audit Logs", "Database"), shell.getVisibleTabLabels());
            assertFalse(shell.getVisibleTabLabels().contains("Overview"));
            assertFalse(shell.getVisibleTabLabels().contains("Transactions"));
            assertFalse(shell.getVisibleTabLabels().contains("Budgets"));
            assertFalse(shell.getVisibleTabLabels().contains("Analytics"));

            // Attempting to navigate to any student route must be blocked
            assertFalse(router.navigate(SceneRouter.Route.STUDENT_OVERVIEW));
            assertFalse(router.navigate(SceneRouter.Route.STUDENT_BUDGETS));
            assertEquals(SceneRouter.Route.ADMIN_USERS, router.getCurrentRoute());
        });
    }

    @Test
    void studentDispatchShowsOnlyStudentTabsAndBlocksAdminRoutes(@TempDir Path tempDir) throws Throwable {
        FxTestHarness.runOnFxThread(() -> {
            AppConfig config = AppConfig.loadAndValidate(
                    Map.of(),
                    Map.of("LEDGERLITE_ENV", "development", "LEDGERLITE_HOME", tempDir.toString()),
                    new Properties()
            );
            AppShell shell = new AppShell();
            SceneRouter router = createRouterWithStubs(config, shell);

            SceneRouter.Route landing = router.dispatchAfterLogin(UserRole.STUDENT, "aarav");

            assertEquals(SceneRouter.Route.STUDENT_OVERVIEW, landing);
            assertEquals(UserRole.STUDENT, shell.getCurrentRole());
            assertEquals(List.of("Overview", "Transactions", "Budgets", "Analytics"), shell.getVisibleTabLabels());
            assertFalse(shell.getVisibleTabLabels().contains("Users"));
            assertFalse(shell.getVisibleTabLabels().contains("App Settings"));
            assertFalse(shell.getVisibleTabLabels().contains("Audit Logs"));
            assertFalse(shell.getVisibleTabLabels().contains("Database"));

            // Attempting to navigate to any admin route must be blocked
            assertFalse(router.navigate(SceneRouter.Route.ADMIN_USERS));
            assertFalse(router.navigate(SceneRouter.Route.ADMIN_DATABASE));
            assertEquals(SceneRouter.Route.STUDENT_OVERVIEW, router.getCurrentRoute());

            // Sign out must clear tabs and return to LOGIN
            router.signOut();
            assertEquals(UserRole.VISITOR, shell.getCurrentRole());
            assertEquals(SceneRouter.Route.LOGIN, router.getCurrentRoute());
            assertTrue(shell.getVisibleTabLabels().isEmpty());
        });
    }

    @Test
    void devKitRouteIsBlockedInProduction(@TempDir Path tempDir) throws Throwable {
        FxTestHarness.runOnFxThread(() -> {
            AppConfig prodConfig = AppConfig.loadAndValidate(
                    Map.of(),
                    Map.of("LEDGERLITE_ENV", "production", "LEDGERLITE_HOME", tempDir.toString()),
                    new Properties()
            );
            AppShell shell = new AppShell();
            SceneRouter router = createRouterWithStubs(prodConfig, shell);

            boolean allowed = router.navigate(SceneRouter.Route.DEV_KIT);
            assertFalse(allowed, "/dev/kit must be blocked in production");
            assertEquals("view-not-found", shell.getPageContainer().getChildren().get(0).getId());
        });
    }

    private SceneRouter createRouterWithStubs(AppConfig config, AppShell shell) {
        SceneRouter router = new SceneRouter(config, shell);
        for (SceneRouter.Route route : SceneRouter.Route.values()) {
            router.registerView(route, () -> {
                Label lbl = new Label(route.name());
                lbl.setId("stub-" + route.name().toLowerCase());
                return lbl;
            });
        }
        return router;
    }
}
