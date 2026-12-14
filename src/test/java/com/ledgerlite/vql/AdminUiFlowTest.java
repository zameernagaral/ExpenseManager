package com.ledgerlite.vql;

import com.ledgerlite.config.AppConfig;
import com.ledgerlite.config.ServiceRegistry;
import com.ledgerlite.ui.AppShell;
import com.ledgerlite.ui.FontRegistry;
import com.ledgerlite.ui.SceneRouter;
import com.ledgerlite.ui.UiContext;
import com.ledgerlite.ui.ViewRegistry;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Map;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;

/** Gate 1 E2E for the admin console against the REAL SQLite services. */
class AdminUiFlowTest {

    private record Harness(ServiceRegistry services, AppShell shell, SceneRouter router) {
    }

    private Harness boot(Path home) throws Exception {
        return boot(home, 1440, 900);
    }

    private Harness boot(Path home, double width, double height) throws Exception {
        AppConfig config = AppConfig.loadAndValidate(Map.of(),
                Map.of("LEDGERLITE_ENV", "development", "LEDGERLITE_HOME", home.toString(),
                        "LEDGERLITE_REDUCE_MOTION", "true"), new Properties());
        ServiceRegistry services = ServiceRegistry.bootstrap(config);
        FontRegistry.loadAll();
        AppShell shell = new AppShell();
        SceneRouter router = new SceneRouter(config, shell);
        ViewRegistry.install(new UiContext(services, config, shell, router));
        Scene scene = new Scene(shell, width, height);
        scene.getStylesheets().add(getClass().getResource("/styles/monochrome-ledger.css").toExternalForm());
        return new Harness(services, shell, router);
    }

    private void login(Harness h, String user, String pass) {
        h.router().navigate(SceneRouter.Route.LOGIN);
        settle(h);
        ((TextField) h.shell().lookup("#login-username")).setText(user);
        ((PasswordField) h.shell().lookup("#login-password")).setText(pass);
        ((Button) h.shell().lookup("#primary-button")).fire();
        settle(h);
    }

    private void settle(Harness h) {
        h.shell().applyCss();
        h.shell().layout();
    }

    private void go(Harness h, SceneRouter.Route r) {
        assertTrue(h.router().navigate(r));
        settle(h);
    }

    @Test
    void adminCreatesStudentEditsSettingsLegalAndAuditTrailRecordsIt(@TempDir Path home) throws Throwable {
        FxTestHarness.runOnFxThread(() -> {
            Harness h = boot(home);
            try {
                login(h, "admin", "admin123");
                assertEquals(SceneRouter.Route.ADMIN_USERS, h.router().getCurrentRoute());
                assertNotNull(h.shell().lookup("#view-admin-users"));

                // create a student through the real form
                ((TextField) h.shell().lookup("#new-user-username")).setText("priya");
                ((TextField) h.shell().lookup("#new-user-fullname")).setText("Priya Nair");
                ((TextField) h.shell().lookup("#new-user-password")).setText("secret12");
                ((TextField) h.shell().lookup("#new-user-allowance")).setText("12000");
                ((Button) h.shell().lookup("#create-student-button")).fire();
                settle(h);
                assertNotNull(h.shell().lookup("#toggle-user-priya"));
                FxTestHarness.writePng(h.shell().snapshot(null, null), Paths.get("shots", "desktop-admin-users.png"));
                assertTrue(h.services().getAdminService().listUsers().stream()
                        .anyMatch(u -> u.getUsername().equals("priya") && u.isActive()));

                // deactivate
                ((Button) h.shell().lookup("#toggle-user-priya")).fire();
                assertFalse(h.services().getAdminService().listUsers().stream()
                        .filter(u -> u.getUsername().equals("priya")).findFirst().orElseThrow().isActive());

                // settings: title change is saved and applied to the shell
                go(h, SceneRouter.Route.ADMIN_SETTINGS);
                FxTestHarness.writePng(h.shell().snapshot(null, null), Paths.get("shots", "desktop-admin-settings.png"));
                ((TextField) h.shell().lookup("#setting-app_title")).setText("PAISA LEDGER");
                ((Button) h.shell().lookup("#save-settings-button")).fire();
                assertEquals("PAISA LEDGER", h.services().getSiteContentService().getSetting("app_title", ""));

                // invalid accent is rejected, nothing saved
                ((TextField) h.shell().lookup("#setting-accent_color")).setText("red");
                ((Button) h.shell().lookup("#save-settings-button")).fire();
                assertEquals("", h.services().getSiteContentService().getSetting("accent_color", ""));

                // legal doc edit
                TextArea body = (TextArea) h.shell().lookup("#legal-body");
                body.setText("Updated by admin test.");
                ((Button) h.shell().lookup("#save-legal-button")).fire();
                assertTrue(h.services().getAdminService().listLegalDocuments().stream()
                        .anyMatch(d -> d.bodyMarkdown().equals("Updated by admin test.")));

                // audit trail shows the actions
                go(h, SceneRouter.Route.ADMIN_AUDIT);
                assertTrue(h.services().getAdminService().listAuditLogs(100).stream()
                        .anyMatch(l -> "ADMIN_CREATE_USER".equals(l.action())));
                assertNotNull(h.shell().lookup("#audit-rows"));
                FxTestHarness.writePng(h.shell().snapshot(null, null), Paths.get("shots", "desktop-admin-audit.png"));

                // database health
                go(h, SceneRouter.Route.ADMIN_DATABASE);
                assertTrue(((javafx.scene.control.Label) h.shell().lookup("#db-health")).getText().startsWith("Connected"));
                assertNotNull(h.shell().lookup("#reseed-button"));
                FxTestHarness.writePng(h.shell().snapshot(null, null), Paths.get("shots", "desktop-admin-database.png"));
            } finally {
                h.services().shutdown();
            }
        });
    }

    @Test
    void adminNarrowViewportCollapsesAndCapturesMobileShot(@TempDir Path home) throws Throwable {
        FxTestHarness.runOnFxThread(() -> {
            Harness h = boot(home, 390, 844);
            try {
                login(h, "admin", "admin123");
                assertTrue(h.shell().isNarrowMode());
                assertNotNull(h.shell().lookup("#narrow-menu-toggle"));
                FxTestHarness.writePng(h.shell().snapshot(null, null), Paths.get("shots", "mobile-admin-users.png"));
            } finally {
                h.services().shutdown();
            }
        });
    }

    @Test
    void studentCannotReachAdminRoutesOrServices(@TempDir Path home) throws Throwable {
        FxTestHarness.runOnFxThread(() -> {
            Harness h = boot(home);
            try {
                login(h, "aarav", "student123");
                for (SceneRouter.Route r : new SceneRouter.Route[]{SceneRouter.Route.ADMIN_USERS,
                        SceneRouter.Route.ADMIN_SETTINGS, SceneRouter.Route.ADMIN_AUDIT, SceneRouter.Route.ADMIN_DATABASE}) {
                    assertFalse(h.router().navigate(r));
                }
                assertNull(h.shell().lookup("#view-admin-users"));
                assertThrows(Exception.class, () -> h.services().getAdminService().listUsers());
            } finally {
                h.services().shutdown();
            }
        });
    }
}
