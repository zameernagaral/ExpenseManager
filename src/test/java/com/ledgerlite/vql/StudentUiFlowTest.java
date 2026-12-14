package com.ledgerlite.vql;

import com.ledgerlite.config.AppConfig;
import com.ledgerlite.config.ServiceRegistry;
import com.ledgerlite.enums.ExpenseCategory;
import com.ledgerlite.enums.PaymentMode;
import com.ledgerlite.enums.UserRole;
import com.ledgerlite.model.Expense;
import com.ledgerlite.ui.AppShell;
import com.ledgerlite.ui.FontRegistry;
import com.ledgerlite.ui.SceneRouter;
import com.ledgerlite.ui.UiContext;
import com.ledgerlite.ui.ViewRegistry;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.image.WritableImage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.net.URL;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Gate 1 E2E proof against the REAL SQLite services: login -> role landing -> blocked cross-role
 * route -> session survives a view reload -> sign out. Also captures desktop/mobile screenshots.
 */
class StudentUiFlowTest {

    private record Harness(ServiceRegistry services, AppShell shell, SceneRouter router, UiContext ctx, Scene scene) {
    }

    private Harness boot(Path home, double width, double height) throws Exception {
        AppConfig config = AppConfig.loadAndValidate(
                Map.of(),
                Map.of("LEDGERLITE_ENV", "development", "LEDGERLITE_HOME", home.toString(),
                        "LEDGERLITE_REDUCE_MOTION", "true"),
                new Properties());
        ServiceRegistry services = ServiceRegistry.bootstrap(config);
        FontRegistry.loadAll();
        AppShell shell = new AppShell();
        SceneRouter router = new SceneRouter(config, shell);
        UiContext ctx = new UiContext(services, config, shell, router);
        ViewRegistry.install(ctx);
        Scene scene = new Scene(shell, width, height);
        URL css = getClass().getResource("/styles/monochrome-ledger.css");
        assertNotNull(css);
        scene.getStylesheets().add(css.toExternalForm());
        return new Harness(services, shell, router, ctx, scene);
    }

    private void login(Harness h, String user, String pass) {
        h.router().navigate(SceneRouter.Route.LOGIN);
        h.shell().applyCss();
        h.shell().layout();
        TextField u = (TextField) h.shell().lookup("#login-username");
        PasswordField p = (PasswordField) h.shell().lookup("#login-password");
        assertNotNull(u);
        assertNotNull(p);
        u.setText(user);
        p.setText(pass);
        ((Button) h.shell().lookup("#primary-button")).fire();
    }

    private void settle(Harness h) {
        h.shell().applyCss();
        h.shell().layout();
    }

    @Test
    void studentLoginLandsOnDashboardBlocksAdminAndSignsOut(@TempDir Path home) throws Throwable {
        FxTestHarness.runOnFxThread(() -> {
            Harness h = boot(home, 1440, 900);
            try {
                login(h, "aarav", "student123");
                settle(h);

                assertEquals(SceneRouter.Route.STUDENT_OVERVIEW, h.router().getCurrentRoute());
                assertEquals(UserRole.STUDENT, h.shell().getCurrentRole());
                assertEquals(List.of("Overview", "Transactions", "Budgets", "Analytics"), h.shell().getVisibleTabLabels());
                assertNotNull(h.shell().lookup("#view-overview"));
                assertNotNull(h.shell().lookup("#runway-strip"));

                // Reload: rebuilding the view keeps the session
                h.router().navigate(SceneRouter.Route.STUDENT_OVERVIEW);
                assertTrue(h.services().getSessionManager().isAuthenticated());
                assertNotNull(h.shell().lookup("#view-overview"));

                // /admin is blocked for students
                assertFalse(h.router().navigate(SceneRouter.Route.ADMIN_USERS));
                assertEquals(SceneRouter.Route.STUDENT_OVERVIEW, h.router().getCurrentRoute());
                assertNull(h.shell().lookup("#view-admin-users"));

                // Sign out returns to login and clears the session
                ((Button) h.shell().lookup("#sign-out-button")).fire();
                assertEquals(SceneRouter.Route.LOGIN, h.router().getCurrentRoute());
                assertFalse(h.services().getSessionManager().isAuthenticated());
                assertNotNull(h.shell().lookup("#view-login"));
            } finally {
                h.services().shutdown();
            }
        });
    }

    @Test
    void adminLoginRedirectsStraightToAdminWithNoStudentTabs(@TempDir Path home) throws Throwable {
        FxTestHarness.runOnFxThread(() -> {
            Harness h = boot(home, 1440, 900);
            try {
                login(h, "admin", "admin123");
                settle(h);
                assertEquals(SceneRouter.Route.ADMIN_USERS, h.router().getCurrentRoute());
                assertEquals(List.of("Users", "App Settings", "Audit Logs", "Database"), h.shell().getVisibleTabLabels());
                assertFalse(h.router().navigate(SceneRouter.Route.STUDENT_OVERVIEW));
                assertNull(h.shell().lookup("#view-overview"));
            } finally {
                h.services().shutdown();
            }
        });
    }

    @Test
    void wrongPasswordShowsInlineErrorAndStaysOnLogin(@TempDir Path home) throws Throwable {
        FxTestHarness.runOnFxThread(() -> {
            Harness h = boot(home, 1440, 900);
            try {
                login(h, "aarav", "not-the-password");
                settle(h);
                assertEquals(SceneRouter.Route.LOGIN, h.router().getCurrentRoute());
                Label err = (Label) h.shell().lookup("#login-form-error");
                assertNotNull(err);
                assertTrue(err.isVisible());
                assertTrue(err.getText().toLowerCase().contains("invalid"));
                assertFalse(h.services().getSessionManager().isAuthenticated());
            } finally {
                h.services().shutdown();
            }
        });
    }

    @Test
    void studentViewsRenderLiveDataWithOnePrimaryActionAndCaptureShots(@TempDir Path home) throws Throwable {
        FxTestHarness.runOnFxThread(() -> {
            Harness h = boot(home, 1440, 900);
            try {
                h.router().navigate(SceneRouter.Route.LOGIN);
                settle(h);
                FxTestHarness.writePng(h.shell().snapshot(null, null), Paths.get("shots", "desktop-login.png"));

                login(h, "aarav", "student123");
                // add a real expense through the service so the views have current-month data
                h.services().getLedgerService().addTransaction(
                        new Expense(h.services().getSessionManager().getCurrentUser().orElseThrow().getId(),
                                ExpenseCategory.FOOD, PaymentMode.UPI, 45000L, "Mess top-up", LocalDate.now()), true);

                record Shot(SceneRouter.Route route, String id, String file, int primaryButtons) {
                }
                List<Shot> shots = List.of(
                        new Shot(SceneRouter.Route.STUDENT_OVERVIEW, "#view-overview", "desktop-overview.png", 1),
                        new Shot(SceneRouter.Route.STUDENT_TRANSACTIONS, "#view-transactions", "desktop-transactions.png", 1),
                        new Shot(SceneRouter.Route.STUDENT_BUDGETS, "#view-budgets", "desktop-budgets.png", 0),
                        new Shot(SceneRouter.Route.STUDENT_ANALYTICS, "#view-analytics", "desktop-analytics.png", 0));
                for (Shot s : shots) {
                    assertTrue(h.router().navigate(s.route()));
                    settle(h);
                    assertNotNull(h.shell().lookup(s.id()), s.id());
                    assertNotNull(h.shell().lookup("#page-h1"));
                    List<Node> nodes = collect(h.shell());
                    long primaries = nodes.stream()
                            .filter(n -> n instanceof Button b && "primary-button".equals(b.getProperties().get("vql")))
                            .count();
                    assertEquals(s.primaryButtons(), primaries, s.id() + " primary buttons");
                    for (Node n : nodes) {
                        if (n instanceof Labeled l && l.getText() != null) {
                            String t = l.getText().toLowerCase();
                            assertFalse(t.contains("lorem ipsum"));
                        }
                    }
                    assertTrue(h.shell().getPageContainer().getBoundsInParent().getWidth() <= 1440.0);
                    WritableImage img = h.shell().snapshot(null, null);
                    FxTestHarness.writePng(img, Paths.get("shots", s.file()));
                }
            } finally {
                h.services().shutdown();
            }
        });
    }

    @Test
    void loginAtNarrowWidthCollapsesAndCapturesMobileShot(@TempDir Path home) throws Throwable {
        FxTestHarness.runOnFxThread(() -> {
            Harness h = boot(home, 390, 844);
            try {
                h.router().navigate(SceneRouter.Route.LOGIN);
                settle(h);
                assertNotNull(h.shell().lookup("#view-login"));
                FxTestHarness.writePng(h.shell().snapshot(null, null), Paths.get("shots", "mobile-login.png"));

                login(h, "aarav", "student123");
                settle(h);
                assertTrue(h.shell().isNarrowMode());
                assertNotNull(h.shell().lookup("#narrow-menu-toggle"));
                FxTestHarness.writePng(h.shell().snapshot(null, null), Paths.get("shots", "mobile-overview.png"));
            } finally {
                h.services().shutdown();
            }
        });
    }

    private List<Node> collect(Node root) {
        List<Node> out = new ArrayList<>();
        out.add(root);
        if (root instanceof Parent p) {
            for (Node c : p.getChildrenUnmodifiable()) {
                out.addAll(collect(c));
            }
        }
        return out;
    }
}
