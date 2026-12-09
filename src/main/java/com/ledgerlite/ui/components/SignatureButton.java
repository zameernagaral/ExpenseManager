package com.ledgerlite.ui.components;

import javafx.scene.control.Button;

/**
 * Layer 2 signature button adhering to Direction A (Departure Board).
 * Enforces >= 36px touch/click height (Fitts's Law) and tags PRIMARY buttons
 * with id="primary-button" and userData/property "vql=primary-button" for VQL verification.
 */
public class SignatureButton extends Button {

    public enum Variant {
        PRIMARY,
        OUTLINE,
        TEXT,
        DANGER
    }

    private final Variant variant;

    public SignatureButton(String text, Variant variant) {
        super(text);
        this.variant = variant;
        setMinHeight(36);
        setFocusTraversable(true);
        getStyleClass().add("sig-btn");

        switch (variant) {
            case PRIMARY -> {
                getStyleClass().add("sig-btn-primary");
                setId("primary-button");
                getProperties().put("vql", "primary-button");
            }
            case OUTLINE -> getStyleClass().add("sig-btn-outline");
            case TEXT -> getStyleClass().add("sig-btn-text");
            case DANGER -> getStyleClass().add("sig-btn-danger");
        }
    }

    public static SignatureButton primary(String text) {
        return new SignatureButton(text, Variant.PRIMARY);
    }

    public static SignatureButton outline(String text) {
        return new SignatureButton(text, Variant.OUTLINE);
    }

    public static SignatureButton text(String text) {
        return new SignatureButton(text, Variant.TEXT);
    }

    public static SignatureButton danger(String text) {
        return new SignatureButton(text, Variant.DANGER);
    }

    public Variant getVariant() {
        return variant;
    }
}
