package com.ledgerlite;

import com.ledgerlite.config.AppConfig;
import com.ledgerlite.config.ServiceRegistry;
import com.ledgerlite.exception.DatabaseOperationException;
import com.ledgerlite.ui.AppShell;
import com.ledgerlite.ui.DevKitView;
import com.ledgerlite.ui.FontRegistry;
import com.ledgerlite.ui.SceneRouter;
import com.ledgerlite.ui.components.SignatureButton;
import com.ledgerlite.ui.components.SignatureCard;
import javafx.application.Application;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

import java.net.URL;
import java.util.List;

/**
 * LedgerLite JavaFX 21 desktop entry point.
 * Validates AppConfig strictly at boot, loads bundled OFL fonts before first Scene,
 * and mounts the unified AppShell + role-isolated SceneRouter.
 */
public class MainApp extends Application {

    private static final double DEFAULT_WIDTH = 1280;
    private static final double DEFAULT_HEIGHT = 800;
    private static final double MIN_WIDTH = 960;
    private static final double MIN_HEIGHT = 640;

    private ServiceRegistry services;

    @Override
    public void start(Stage stage) {
        AppConfig config = AppConfig.loadAndValidate();
        config.configureLogging();
        try {
            this.services = ServiceRegistry.bootstrap(config);
            List<String> bootArgs = getParameters() != null ? getParameters().getRaw() : List.of();
            if (bootArgs.contains("--reset")) {
                services.getDatabaseInitializer().resetAndReseedDemo(null);
            } else if (bootArgs.contains("--seed")) {
                services.getDatabaseInitializer().seedIfEmpty();
            }
        } catch (DatabaseOperationException e) {
            throw new IllegalStateException("Failed to initialize SQLite database at " + config.getDbPath(), e);
        }
        FontRegistry.loadAll();

        AppShell shell = new AppShell();
        SceneRouter router = new SceneRouter(config, shell);

        // Register scaffold routes (real Login/Student/Admin views wired in Steps 5-6)
        router.registerView(SceneRouter.Route.DEV_KIT, () -> new DevKitView(config.isReduceMotion()));
        router.registerView(SceneRouter.Route.LOGIN, () -> buildScaffoldPlaceholder(
                "view-login",
                "LedgerLite",
                "Sign in to manage expenses and monthly budgets. Full LoginView will be wired in Step 5 (/build-ui).",
                config.isDevelopment() ? () -> router.navigate(SceneRouter.Route.DEV_KIT) : null,
                "Open UI Kit (/dev/kit)"
        ));

        List<String> rawArgs = getParameters() != null ? getParameters().getRaw() : List.of();
        if (rawArgs.contains("--dev-kit") && config.isDevelopment()) {
            router.navigate(SceneRouter.Route.DEV_KIT);
        } else {
            router.navigate(SceneRouter.Route.LOGIN);
        }

        Scene scene = new Scene(shell, DEFAULT_WIDTH, DEFAULT_HEIGHT);
        URL cssUrl = MainApp.class.getResource("/styles/monochrome-ledger.css");
        if (cssUrl == null) {
            throw new IllegalStateException("Missing required stylesheet: /styles/monochrome-ledger.css");
        }
        scene.getStylesheets().add(cssUrl.toExternalForm());

        stage.setTitle("LedgerLite — Personal Expense & Budget Manager");
        stage.setMinWidth(MIN_WIDTH);
        stage.setMinHeight(MIN_HEIGHT);
        stage.setScene(scene);
        stage.show();
    }

    private VBox buildScaffoldPlaceholder(
            String id,
            String heading,
            String subtitle,
            Runnable action,
            String actionLabel
    ) {
        VBox box = new VBox(16);
        box.setId(id);

        Label h1 = new Label(heading);
        h1.setId("page-h1");
        h1.getStyleClass().add("type-h1");

        Label lead = new Label(subtitle);
        lead.getStyleClass().add("type-lead");
        lead.setWrapText(true);

        SignatureCard card = new SignatureCard(h1, lead);
        if (action != null) {
            SignatureButton btn = SignatureButton.primary(actionLabel);
            btn.setOnAction(e -> action.run());
            card.getChildren().add(btn);
        }
        box.getChildren().add(card);
        return box;
    }

    @Override
    public void stop() {
        if (services != null) {
            services.shutdown();
        }
    }

    public static void main(String[] args) {
        launch(args);
    }
}
