package com.ledgerlite.vql;

import com.ledgerlite.config.AppConfig;
import com.ledgerlite.enums.UserRole;
import com.ledgerlite.ui.AppShell;
import com.ledgerlite.ui.DevKitView;
import com.ledgerlite.ui.FontRegistry;
import com.ledgerlite.ui.SceneRouter;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Labeled;
import javafx.scene.image.WritableImage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Automated JavaFX Visual Quality & Layout (VQL) verification robot for /dev/kit.
 * Checks fonts, 56px TopBar geometry, H1, zero lorem ipsum, Von Restorff primary button,
 * keyboard focusability, responsive narrow breakpoint, zero overflow, and snapshot rendering.
 */
class UiSmokeTest {

    @Test
    void devKitPassesVqlChecksAtDesktopAndNarrowViewports(@TempDir Path tempDir) throws Throwable {
        FxTestHarness.runOnFxThread(() -> {
            FontRegistry.loadAll();
            assertTrue(FontRegistry.isLoaded(), "Bundled OFL fonts must load cleanly");
            assertNotNull(FontRegistry.getDisplayFamily());
            assertNotNull(FontRegistry.getBodyFamily());
            assertNotNull(FontRegistry.getMonoFamily());

            AppConfig config = AppConfig.loadAndValidate(
                    Map.of(),
                    Map.of("LEDGERLITE_ENV", "development", "LEDGERLITE_HOME", tempDir.toString()),
                    new Properties()
            );

            AppShell shell = new AppShell();
            SceneRouter router = new SceneRouter(config, shell);
            router.registerView(SceneRouter.Route.DEV_KIT, () -> new DevKitView(true));
            assertTrue(router.navigate(SceneRouter.Route.DEV_KIT));

            // Desktop viewport (1440x900)
            Scene desktopScene = new Scene(shell, 1440, 900);
            URL cssUrl = getClass().getResource("/styles/monochrome-ledger.css");
            assertNotNull(cssUrl, "monochrome-ledger.css must exist on classpath");
            desktopScene.getStylesheets().add(cssUrl.toExternalForm());

            shell.applyCss();
            shell.layout();

            // 1. Unified Shell geometry
            assertEquals(56.0, shell.getTopBarPrefHeight(), 0.5, "TopBar must be 56px tall");
            assertEquals(1120.0, shell.getPageContainer().getMaxWidth(), 0.5, "Container maxWidth must be 1120px");
            assertFalse(shell.isNarrowMode(), "1440px viewport must not be in narrow mode");

            // 2. H1 present and visible
            Node h1 = shell.lookup("#page-h1");
            assertNotNull(h1, "View must render an H1 heading (#page-h1)");
            assertTrue(h1.isVisible());

            // 3. Zero 'lorem ipsum' anywhere in scene graph
            List<Node> allNodes = collectNodes(shell);
            for (Node n : allNodes) {
                if (n instanceof Labeled labeled && labeled.getText() != null) {
                    assertFalse(
                            labeled.getText().toLowerCase(Locale.ROOT).contains("lorem ipsum"),
                            "Found forbidden placeholder copy: " + labeled.getText()
                    );
                }
            }

            // 4. Von Restorff + Fitts: exactly one primary-button with vql property & >= 36px height
            List<Button> primaryButtons = allNodes.stream()
                    .filter(n -> n instanceof Button b && "primary-button".equals(b.getProperties().get("vql")))
                    .map(n -> (Button) n)
                    .toList();
            assertEquals(1, primaryButtons.size(), "Each view must have exactly one primary-button CTA");
            Button primary = primaryButtons.get(0);
            assertEquals("primary-button", primary.getId());
            assertTrue(primary.getMinHeight() >= 36.0, "Primary CTA must be >= 36px tall (Fitts's Law)");
            assertTrue(primary.isFocusTraversable(), "Primary CTA must be keyboard focusable");

            // 5. Horizontal overflow check (page container must not exceed viewport width)
            assertTrue(
                    shell.getPageContainer().getBoundsInParent().getWidth() <= 1440.0,
                    "Content must not horizontally overflow 1440px desktop viewport"
            );

            // 6. Snapshot capture to shots/dev-kit-desktop.png
            WritableImage snapshot = shell.snapshot(null, null);
            assertTrue(snapshot.getWidth() >= 1400, "Snapshot width must match desktop viewport");
            assertTrue(snapshot.getHeight() >= 850, "Snapshot height must match desktop viewport");
            Path shotPath = Paths.get("shots", "dev-kit-desktop.png");
            FxTestHarness.writePng(snapshot, shotPath);
            assertTrue(Files.exists(shotPath) && Files.size(shotPath) > 0, "Snapshot PNG must be written");

            for (int width : new int[]{360, 390, 768, 1024, 1440}) {
                AppShell probe = new AppShell();
                probe.setContent(new DevKitView(true));
                Scene scene = new Scene(probe, width, 844);
                scene.getStylesheets().add(cssUrl.toExternalForm());
                probe.applyCss();
                probe.layout();
                assertTrue(probe.getPageContainer().getWidth() <= width, "Container exceeds " + width);
            }

            // 7. Narrow viewport check (390x844) with authenticated tabs
            AppShell narrowShell = new AppShell();
            narrowShell.configureForRole(UserRole.STUDENT, "aarav", SceneRouter.STUDENT_TABS, SceneRouter.Route.STUDENT_OVERVIEW.name());
            Scene narrowScene = new Scene(narrowShell, 390, 844);
            narrowScene.getStylesheets().add(cssUrl.toExternalForm());
            narrowShell.applyCss();
            narrowShell.layout();

            assertTrue(narrowShell.isNarrowMode(), "390px viewport must activate narrow push-down tab mode");
            Node menuToggle = narrowShell.lookup("#narrow-menu-toggle");
            assertNotNull(menuToggle);
            assertTrue(menuToggle.isVisible(), "Narrow menu toggle must be visible below 768px");
        });
    }

    private List<Node> collectNodes(Node root) {
        List<Node> result = new ArrayList<>();
        result.add(root);
        if (root instanceof Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) {
                result.addAll(collectNodes(child));
            }
        }
        return result;
    }
}
