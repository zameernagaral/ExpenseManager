package com.ledgerlite;

import com.ledgerlite.config.AppConfig;
import com.ledgerlite.config.ErrorMonitor;
import com.ledgerlite.config.ServiceRegistry;
import com.ledgerlite.exception.DatabaseOperationException;
import com.ledgerlite.ui.AppShell;
import com.ledgerlite.ui.UiContext;
import com.ledgerlite.ui.ViewRegistry;
import com.ledgerlite.ui.FontRegistry;
import com.ledgerlite.ui.SceneRouter;
import javafx.application.Application;
import javafx.scene.Scene;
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
        ErrorMonitor.configure(config.sentryDsn());
        if (ErrorMonitor.enabled()) {
            Thread fx = Thread.currentThread();
            var previous = fx.getUncaughtExceptionHandler();
            fx.setUncaughtExceptionHandler((thread, failure) -> {
                ErrorMonitor.capture(failure);
                previous.uncaughtException(thread, failure);
            });
        }
        try {
            this.services = ServiceRegistry.bootstrap(config);
            List<String> bootArgs = getParameters() != null ? getParameters().getRaw() : List.of();
            if (bootArgs.contains("--reset")) {
                services.getDatabaseInitializer().resetAndReseedDemo(null);
            } else if (bootArgs.contains("--seed")) {
                services.getDatabaseInitializer().seedIfEmpty();
            }
        } catch (DatabaseOperationException e) {
            ErrorMonitor.capture(e);
            throw new IllegalStateException("Failed to initialize SQLite database at " + config.getDbPath(), e);
        }
        FontRegistry.loadAll();

        AppShell shell = new AppShell();
        SceneRouter router = new SceneRouter(config, shell);

        UiContext ctx = new UiContext(services, config, shell, router);
        ViewRegistry.install(ctx);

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
