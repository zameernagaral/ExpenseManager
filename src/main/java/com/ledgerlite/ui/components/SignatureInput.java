package com.ledgerlite.ui.components;

import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputControl;
import javafx.scene.layout.VBox;

/**
 * Layer 2 accessible form input with explicit label and inline validation message underneath.
 * Errors render inline under the field rather than in blocking dialogs.
 */
public class SignatureInput extends VBox {

    private final Label label;
    private final TextInputControl input;
    private final Label errorLabel;

    public SignatureInput(String labelText, String promptText, boolean masked) {
        super(6);
        this.label = new Label(labelText);
        this.label.getStyleClass().add("sig-input-label");

        this.input = masked ? new PasswordField() : new TextField();
        this.input.setPromptText(promptText);
        this.input.getStyleClass().add("sig-input-field");
        this.input.setAccessibleText(labelText);
        this.input.setFocusTraversable(true);

        this.errorLabel = new Label();
        this.errorLabel.getStyleClass().add("sig-input-error");
        this.errorLabel.setWrapText(true);
        this.errorLabel.setVisible(false);
        this.errorLabel.setManaged(false);

        this.label.setLabelFor(this.input);
        getChildren().addAll(this.label, this.input, this.errorLabel);
    }

    public static SignatureInput text(String labelText, String promptText) {
        return new SignatureInput(labelText, promptText, false);
    }

    public static SignatureInput password(String labelText, String promptText) {
        return new SignatureInput(labelText, promptText, true);
    }

    public String getValue() {
        return input.getText() == null ? "" : input.getText();
    }

    public void setValue(String value) {
        input.setText(value);
    }

    public TextInputControl getControl() {
        return input;
    }

    public void setError(String message) {
        if (message == null || message.isBlank()) {
            clearError();
            return;
        }
        errorLabel.setText(message);
        errorLabel.setVisible(true);
        errorLabel.setManaged(true);
        if (!input.getStyleClass().contains("sig-input-field-error")) {
            input.getStyleClass().add("sig-input-field-error");
        }
    }

    public void clearError() {
        errorLabel.setText("");
        errorLabel.setVisible(false);
        errorLabel.setManaged(false);
        input.getStyleClass().remove("sig-input-field-error");
    }

    public String getError() {
        return errorLabel.getText();
    }
}
