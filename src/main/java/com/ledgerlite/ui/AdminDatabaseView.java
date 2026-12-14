package com.ledgerlite.ui;

import com.ledgerlite.repository.DatabaseConnectionManager;
import com.ledgerlite.ui.components.SignatureButton;
import com.ledgerlite.ui.components.SignatureCard;
import javafx.application.Platform;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

/** Admin: live database health, SQLite backup, and reset-and-reseed of the demo data. */
public class AdminDatabaseView extends VBox {

    private final UiContext ctx;
    private final Label health = new Label();
    private final Label status = AdminUi.status("admin-database-status");

    public AdminDatabaseView(UiContext ctx) {
        super(0);
        this.ctx = ctx;
        VBox page = AdminUi.page("view-admin-database", "SQLite storage",
                "Check the local SQLite file, take a backup, or restore the demo data.");
        health.setId("db-health");
        health.getStyleClass().add("type-mono");
        health.setWrapText(true);
        refreshHealth();

        SignatureButton backup = SignatureButton.primary("Back up now");
        backup.setId("backup-button");
        backup.setOnAction(e -> {
            ctx.shell().setBusy(true);
            backup.setDisable(true);
            backup.setText("Backing up…");
            AdminUi.say(status, "Backing up…", false);
            ctx.services().getBackgroundTaskManager().backupDatabaseAsync(
                    path -> Platform.runLater(() -> {
                        ctx.shell().setBusy(false);
                        backup.setDisable(false);
                        backup.setText("Back up now");
                        AdminUi.say(status, "Backup saved to " + path, false);
                    }),
                    err -> Platform.runLater(() -> {
                        ctx.shell().setBusy(false);
                        backup.setDisable(false);
                        backup.setText("Back up now");
                        AdminUi.say(status, "Backup failed: " + err.getMessage(), true);
                    }));
        });

        SignatureButton reseed = SignatureButton.danger("Reset and reseed demo data");
        reseed.setVisible(ctx.config().isDevelopment());
        reseed.setManaged(reseed.isVisible());
        reseed.setId("reseed-button");
        reseed.setOnAction(e -> {
            if (!Dialogs.confirm(ctx, "Reset all data?",
                    "This erases every student, transaction and budget, then loads the demo data again. "
                            + "You stay signed in as admin.", "Reset", true)) {
                return;
            }
            try {
                ctx.services().getAdminService().resetAndReseedDemo();
                AdminUi.say(status, "Demo data restored.", false);
                refreshHealth();
            } catch (Exception ex) {
                AdminUi.say(status, ctx.handleFailure(ex), true);
            }
        });

        page.getChildren().addAll(
                new SignatureCard(12, AdminUi.heading("Health"), health),
                new SignatureCard(16, AdminUi.heading("Maintenance"), new HBox(12, backup, reseed), status));
        getChildren().add(page);
    }

    private void refreshHealth() {
        try {
            DatabaseConnectionManager.DatabaseHealth h = ctx.services().getAdminService().getDatabaseHealth();
            health.setText((h.connected() ? "Connected" : "Not connected") + " · " + h.engine() + " " + h.version()
                    + " · " + h.latencyMs() + " ms\n" + h.dbPath());
        } catch (Exception e) {
            health.setText(ctx.handleFailure(e));
            health.getStyleClass().add("sig-input-error");
        }
    }
}
