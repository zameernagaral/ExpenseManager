package com.ledgerlite.ui;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/** Small layout helpers shared by the four admin screens (keeps each view short). */
final class AdminUi {

    private static final DateTimeFormatter STAMP =
            DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm").withZone(ZoneId.systemDefault());

    private AdminUi() {
    }

    static VBox page(String viewId, String heading, String lead) {
        Label h1 = new Label(heading);
        h1.setId("page-h1");
        h1.getStyleClass().add("type-h1");
        Label sub = new Label(lead);
        sub.getStyleClass().add("type-lead");
        sub.setWrapText(true);
        VBox box = new VBox(24, h1, sub);
        box.setId(viewId);
        box.setPadding(new Insets(32, 0, 48, 0));
        return box;
    }

    static Label heading(String text) {
        Label l = new Label(text);
        l.getStyleClass().add("type-h3");
        return l;
    }

    static Label cell(String text, double width, String styleClass) {
        Label l = new Label(text == null ? "" : text);
        l.getStyleClass().add(styleClass);
        l.setMinWidth(width);
        l.setPrefWidth(width);
        l.setMaxWidth(width);
        return l;
    }

    static Label status(String id) {
        Label l = new Label();
        l.setId(id);
        l.getStyleClass().add("type-small");
        l.setWrapText(true);
        return l;
    }

    static void say(Label status, String message, boolean error) {
        status.setText(message);
        status.getStyleClass().remove("sig-input-error");
        if (error) {
            status.getStyleClass().add("sig-input-error");
        }
    }

    static HBox row(Node... cells) {
        HBox r = new HBox(16, cells);
        r.setAlignment(Pos.CENTER_LEFT);
        r.setMinHeight(48);
        r.setStyle("-fx-border-color: transparent transparent -ink-12 transparent; -fx-border-width: 0 0 1 0;");
        return r;
    }

    static Region grow() {
        Region r = new Region();
        HBox.setHgrow(r, Priority.ALWAYS);
        return r;
    }

    static String stamp(Instant when) {
        return when == null ? "—" : STAMP.format(when);
    }
}
