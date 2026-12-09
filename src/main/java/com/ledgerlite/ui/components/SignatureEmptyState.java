package com.ledgerlite.ui.components;

import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;

/**
 * Layer 2 typographic empty state (no stock art, no emoji, never fake numbers).
 */
public class SignatureEmptyState extends VBox {

    public SignatureEmptyState(String title, String message, String actionLabel, Runnable onAction) {
        super(10);
        getStyleClass().add("sig-empty-state");
        setAlignment(Pos.CENTER);

        Label titleLbl = new Label(title);
        titleLbl.getStyleClass().add("type-h3");

        Label msgLbl = new Label(message);
        msgLbl.getStyleClass().add("type-small");
        msgLbl.setWrapText(true);
        msgLbl.setMaxWidth(420);

        getChildren().addAll(titleLbl, msgLbl);

        if (actionLabel != null && !actionLabel.isBlank() && onAction != null) {
            SignatureButton actionBtn = SignatureButton.outline(actionLabel);
            actionBtn.setOnAction(e -> onAction.run());
            getChildren().add(actionBtn);
        }
    }
}
