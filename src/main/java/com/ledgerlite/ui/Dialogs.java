package com.ledgerlite.ui;

import com.ledgerlite.model.LegalDocument;
import com.ledgerlite.ui.components.SignatureButton;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.stage.Window;

import java.util.Optional;

/** Modal dialogs styled with the same single stylesheet (floating-surface is the only shadowed layer). */
public final class Dialogs {

    private Dialogs() {
    }

    private static Stage newStage(UiContext ctx, String title, VBox body) {
        Stage stage = new Stage(StageStyle.TRANSPARENT);
        Window owner = ctx.shell().getScene() != null ? ctx.shell().getScene().getWindow() : null;
        if (owner != null) {
            stage.initOwner(owner);
        }
        stage.initModality(Modality.APPLICATION_MODAL);
        stage.setTitle(title);

        body.getStyleClass().add("floating-surface");
        body.setPadding(new Insets(24));
        VBox wrap = new VBox(body);
        wrap.setPadding(new Insets(24));
        wrap.setStyle("-fx-background-color: transparent;");
        Scene scene = new Scene(wrap);
        scene.setFill(javafx.scene.paint.Color.TRANSPARENT);
        if (ctx.shell().getScene() != null) {
            scene.getStylesheets().addAll(ctx.shell().getScene().getStylesheets());
        }
        scene.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ESCAPE) {
                stage.close();
            }
        });
        stage.setScene(scene);
        return stage;
    }

    public static boolean confirm(UiContext ctx, String title, String message, String confirmLabel, boolean destructive) {
        boolean[] result = {false};
        Label h = new Label(title);
        h.getStyleClass().add("type-h3");
        Label msg = new Label(message);
        msg.getStyleClass().add("type-body");
        msg.setWrapText(true);
        msg.setMaxWidth(380);

        VBox body = new VBox(12);
        body.setPrefWidth(420);
        Stage stage = newStage(ctx, title, body);

        SignatureButton cancel = SignatureButton.outline("Cancel");
        cancel.setOnAction(e -> stage.close());
        SignatureButton ok = destructive ? SignatureButton.danger(confirmLabel) : SignatureButton.outline(confirmLabel);
        ok.setOnAction(e -> {
            result[0] = true;
            stage.close();
        });
        HBox actions = new HBox(8, spacer(), cancel, ok);
        actions.setAlignment(Pos.CENTER_RIGHT);
        body.getChildren().addAll(h, msg, actions);
        stage.showAndWait();
        return result[0];
    }

    /** Asks for an optional free-text reason. Returns empty when cancelled. */
    public static Optional<String> promptReason(UiContext ctx, String title, String message, String confirmLabel) {
        String[] result = {null};
        Label h = new Label(title);
        h.getStyleClass().add("type-h3");
        Label msg = new Label(message);
        msg.getStyleClass().add("type-body");
        msg.setWrapText(true);
        msg.setMaxWidth(420);
        TextArea reason = new TextArea();
        reason.setPromptText("Reason (optional)");
        reason.setPrefRowCount(3);
        reason.setWrapText(true);
        reason.getStyleClass().add("sig-input-field");
        reason.setAccessibleText("Reason for deletion request");

        VBox body = new VBox(12);
        body.setPrefWidth(460);
        Stage stage = newStage(ctx, title, body);
        SignatureButton cancel = SignatureButton.outline("Cancel");
        cancel.setOnAction(e -> stage.close());
        SignatureButton ok = SignatureButton.danger(confirmLabel);
        ok.setOnAction(e -> {
            result[0] = reason.getText() == null ? "" : reason.getText().trim();
            stage.close();
        });
        HBox actions = new HBox(8, spacer(), cancel, ok);
        actions.setAlignment(Pos.CENTER_RIGHT);
        body.getChildren().addAll(h, msg, reason, actions);
        stage.showAndWait();
        return Optional.ofNullable(result[0]);
    }

    public static void info(UiContext ctx, String title, String message) {
        Label h = new Label(title);
        h.getStyleClass().add("type-h3");
        Label msg = new Label(message);
        msg.getStyleClass().add("type-body");
        msg.setWrapText(true);
        msg.setMaxWidth(420);
        VBox body = new VBox(12);
        body.setPrefWidth(460);
        Stage stage = newStage(ctx, title, body);
        SignatureButton close = SignatureButton.outline("Close");
        close.setOnAction(e -> stage.close());
        HBox actions = new HBox(8, spacer(), close);
        body.getChildren().addAll(h, msg, actions);
        stage.showAndWait();
    }

    /** Shows a DB-backed legal/about document (privacy, terms, about). */
    public static void showLegal(UiContext ctx, String slug) {
        String title;
        String text;
        try {
            Optional<LegalDocument> doc = ctx.services().getSiteContentService().getLegalDocument(slug);
            if (doc.isPresent()) {
                title = doc.get().title();
                text = stripMarkdown(doc.get().bodyMarkdown());
                if ("privacy".equals(slug)) {
                    text = text.replace("No data is sent to any external server, analytics service, or third party. ", "")
                            + "\n\nApproval disables the account. Records, backups and exported files remain on disk."
                            + (com.ledgerlite.config.ErrorMonitor.enabled()
                            ? "\nError reporting is enabled. Sentry receives the exception class and connection metadata, including IP address."
                            : "\nRemote error reporting is off.");
                }
            } else {
                title = "Not found";
                text = "This page does not exist.";
            }
        } catch (Exception e) {
            title = "Unavailable";
            text = "This page could not be loaded: " + e.getMessage();
        }
        Label h = new Label(title);
        h.getStyleClass().add("type-h2");
        Label bodyText = new Label(text);
        bodyText.getStyleClass().add("type-body");
        bodyText.setWrapText(true);
        bodyText.setMaxWidth(560);
        ScrollPane sp = new ScrollPane(bodyText);
        sp.setFitToWidth(true);
        sp.setPrefViewportHeight(320);
        sp.getStyleClass().add("app-scroll");

        VBox body = new VBox(16);
        body.setPrefWidth(620);
        Stage stage = newStage(ctx, title, body);
        SignatureButton close = SignatureButton.outline("Close");
        close.setOnAction(e -> stage.close());
        HBox actions = new HBox(8, spacer(), close);
        body.getChildren().addAll(h, sp, actions);
        stage.showAndWait();
    }

    private static String stripMarkdown(String md) {
        if (md == null) {
            return "";
        }
        return md.replaceAll("(?m)^#{1,6}\\s*", "").replace("**", "").replace("`", "");
    }

    private static Node spacer() {
        Region r = new Region();
        HBox.setHgrow(r, javafx.scene.layout.Priority.ALWAYS);
        return r;
    }
}
