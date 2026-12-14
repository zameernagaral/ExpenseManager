package com.ledgerlite.ui;

import com.ledgerlite.enums.UserRole;
import com.ledgerlite.model.DataDeletionRequest;
import com.ledgerlite.model.User;
import com.ledgerlite.ui.components.SignatureButton;
import com.ledgerlite.ui.components.SignatureCard;
import com.ledgerlite.ui.components.SignatureInput;
import javafx.geometry.Pos;
import javafx.geometry.VPos;
import javafx.scene.control.Label;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.util.List;

/** Admin: student accounts (create, activate/deactivate) and the data-deletion request queue. */
public class AdminUsersView extends VBox {

    private final UiContext ctx;
    private final VBox usersBox = new VBox(0);
    private final VBox requestsBox = new VBox(0);
    private final Label status = AdminUi.status("admin-users-status");

    public AdminUsersView(UiContext ctx) {
        super(0);
        this.ctx = ctx;
        VBox page = AdminUi.page("view-admin-users", "Student accounts",
                "Create student accounts, toggle access, and resolve deletion requests.");
        usersBox.setId("admin-user-rows");
        requestsBox.setId("admin-deletion-rows");

        SignatureInput username = SignatureInput.text("Username", "e.g. priya");
        SignatureInput fullName = SignatureInput.text("Full name", "e.g. Priya Nair");
        SignatureInput password = SignatureInput.password("Temporary password", "6 characters or more");
        SignatureInput allowance = SignatureInput.text("Monthly allowance", "e.g. 12000");
        username.setPrefWidth(160);
        fullName.setPrefWidth(210);
        password.setPrefWidth(190);
        allowance.setPrefWidth(150);
        username.getControl().setId("new-user-username");
        fullName.getControl().setId("new-user-fullname");
        password.getControl().setId("new-user-password");
        allowance.getControl().setId("new-user-allowance");
        SignatureButton create = SignatureButton.primary("Create student");
        create.setId("create-student-button");
        create.setMinWidth(Region.USE_PREF_SIZE);
        create.setOnAction(e -> {
            allowance.clearError();
            long paise = UiContext.parseRupeesToPaise(allowance.getValue());
            if (paise < 0) {
                allowance.setError("Enter the allowance in rupees, e.g. 12000.");
                return;
            }
            if (fullName.getValue().isBlank()) {
                fullName.setError("Enter the student's name.");
                return;
            }
            try {
                ctx.services().getAdminService().createStudentAccount(
                        username.getValue(), fullName.getValue(), password.getValue(), paise);
                AdminUi.say(status, "Created account '" + username.getValue().trim().toLowerCase() + "'.", false);
                username.setValue("");
                fullName.setValue("");
                password.setValue("");
                allowance.setValue("");
                fullName.clearError();
                reload();
            } catch (Exception ex) {
                AdminUi.say(status, ctx.handleFailure(ex), true);
            }
        });
        FlowPane form = new FlowPane(16, 12, username, fullName, password, allowance, create);
        form.setRowValignment(VPos.BOTTOM);
        form.setPrefWrapLength(960);

        page.getChildren().addAll(
                new SignatureCard(16, AdminUi.heading("New student"), form, status),
                AdminUi.heading("Accounts"), usersBox,
                AdminUi.heading("Data deletion requests"), requestsBox);
        getChildren().add(page);
        reload();
    }

    private void reload() {
        usersBox.getChildren().clear();
        requestsBox.getChildren().clear();
        try {
            List<User> users = ctx.services().getAdminService().listUsers();
            long me = ctx.services().getSessionManager().getCurrentUser().map(User::getId).orElse(-1L);
            for (User u : users) {
                usersBox.getChildren().add(userRow(u, me));
            }
            List<DataDeletionRequest> reqs = ctx.services().getAdminService().listDataDeletionRequests();
            boolean any = false;
            for (DataDeletionRequest r : reqs) {
                if ("PENDING".equals(r.status())) {
                    any = true;
                    requestsBox.getChildren().add(requestRow(r));
                }
            }
            if (!any) {
                Label none = new Label("No pending deletion requests.");
                none.getStyleClass().add("type-caption");
                requestsBox.getChildren().add(none);
            }
        } catch (Exception e) {
            AdminUi.say(status, ctx.handleFailure(e), true);
        }
    }

    private HBox userRow(User u, long myId) {
        SignatureButton toggle = SignatureButton.text(u.isActive() ? "Deactivate" : "Activate");
        toggle.setId("toggle-user-" + u.getUsername());
        toggle.setMinWidth(Region.USE_PREF_SIZE);
        boolean self = u.getId() != null && u.getId() == myId;
        toggle.setDisable(self || u.getRole() == UserRole.ADMIN);
        toggle.setOnAction(e -> {
            try {
                ctx.services().getAdminService().toggleUserActive(u.getId(), !u.isActive());
                reload();
            } catch (Exception ex) {
                AdminUi.say(status, ctx.handleFailure(ex), true);
            }
        });
        Label uname = AdminUi.cell(u.getUsername(), 110, "type-mono");
        Label fname = new Label(u.getFullName() == null ? "" : u.getFullName());
        fname.getStyleClass().add("type-body");
        fname.setMinWidth(0);
        fname.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(fname, Priority.ALWAYS);
        if (ctx.shell().isNarrowMode()) {
            return AdminUi.row(uname, fname, toggle);
        }
        return AdminUi.row(
                uname,
                fname,
                AdminUi.cell(u.getRole().name().toLowerCase(), 80, "type-caption"),
                AdminUi.cell(u.getRole() == UserRole.STUDENT ? ctx.money(u.getMonthlyAllowancePaise()) + " / month" : "", 160, "type-mono"),
                AdminUi.cell(u.isActive() ? "Active" : "Inactive", 80, "type-caption"),
                toggle);
    }

    private HBox requestRow(DataDeletionRequest r) {
        SignatureButton complete = SignatureButton.danger("Delete account");
        complete.setId("fulfil-request-" + r.id());
        complete.setOnAction(e -> {
            if (!Dialogs.confirm(ctx, "Delete " + r.username() + "?",
                    "This disables sign-in and revokes sessions. Ledger records and backups remain on disk.", "Delete", true)) {
                return;
            }
            resolve(r, "COMPLETED");
        });
        SignatureButton dismiss = SignatureButton.text("Dismiss");
        dismiss.setOnAction(e -> resolve(r, "DISMISSED"));
        return AdminUi.row(
                AdminUi.cell(r.username(), 140, "type-mono"),
                AdminUi.cell(r.reason() == null || r.reason().isBlank() ? "No reason given" : r.reason(), 340, "type-body"),
                AdminUi.cell(AdminUi.stamp(r.requestedAt()), 160, "type-caption"),
                AdminUi.grow(), dismiss, complete);
    }

    private void resolve(DataDeletionRequest r, String outcome) {
        try {
            if (!ctx.services().getAdminService().resolveDataDeletionRequest(r.id(), r.userId(), outcome)) {
                AdminUi.say(status, "This request is no longer available.", true);
                reload();
                return;
            }
            AdminUi.say(status, "Request for " + r.username() + " marked " + outcome.toLowerCase() + ".", false);
            reload();
        } catch (Exception ex) {
            AdminUi.say(status, ctx.handleFailure(ex), true);
        }
    }
}
