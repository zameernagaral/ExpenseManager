package com.ledgerlite.ui;

import com.ledgerlite.model.AuditLog;
import com.ledgerlite.ui.components.SignatureButton;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;

import java.util.List;

/** Admin: read-only list of the 100 most recent audit entries. */
public class AdminAuditView extends VBox {

    private final UiContext ctx;
    private final VBox rows = new VBox(0);

    public AdminAuditView(UiContext ctx) {
        super(0);
        this.ctx = ctx;
        VBox page = AdminUi.page("view-admin-audit", "Audit logs",
                "Every sign-in and admin change, newest first. Entries can't be edited.");
        rows.setId("audit-rows");
        SignatureButton refresh = SignatureButton.outline("Refresh");
        refresh.setOnAction(e -> load());
        page.getChildren().addAll(refresh, rows);
        getChildren().add(page);
        load();
    }

    private void load() {
        rows.getChildren().clear();
        try {
            List<AuditLog> logs = ctx.services().getAdminService().listAuditLogs(100);
            if (logs.isEmpty()) {
                Label none = new Label("No audit entries yet.");
                none.getStyleClass().add("type-caption");
                rows.getChildren().add(none);
            }
            for (AuditLog l : logs) {
                rows.getChildren().add(AdminUi.row(
                        AdminUi.cell(AdminUi.stamp(l.createdAt()), 170, "type-caption"),
                        AdminUi.cell(l.actorUsername() == null ? "system" : l.actorUsername(), 110, "type-mono"),
                        AdminUi.cell(l.action(), 220, "type-mono"),
                        AdminUi.cell(l.details(), 420, "type-body")));
            }
        } catch (Exception e) {
            Label err = new Label(ctx.handleFailure(e));
            err.getStyleClass().add("sig-input-error");
            rows.getChildren().add(err);
        }
    }
}
