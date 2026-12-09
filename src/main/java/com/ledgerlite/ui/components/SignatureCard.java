package com.ledgerlite.ui.components;

import javafx.scene.Node;
import javafx.scene.layout.VBox;

/**
 * Layer 2 flat hairline card (1px -ink-12 border, 8px radius, zero shadow).
 */
public class SignatureCard extends VBox {

    public SignatureCard(Node... children) {
        super(12, children);
        getStyleClass().add("sig-card");
    }

    public SignatureCard(double spacing, Node... children) {
        super(spacing, children);
        getStyleClass().add("sig-card");
    }
}
