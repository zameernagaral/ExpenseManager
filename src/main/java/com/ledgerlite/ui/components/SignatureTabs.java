package com.ledgerlite.ui.components;

import javafx.scene.control.Button;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Layer 2 keyboard-accessible sub-navigation tab strip (40px height, 2px -accent underline).
 * Supports ArrowLeft / ArrowRight keyboard navigation and visible focus rings.
 */
public class SignatureTabs extends HBox {

    private final List<Button> tabButtons = new ArrayList<>();
    private final Consumer<String> onSelect;
    private String activeKey;

    public SignatureTabs(List<TabItem> items, String initialKey, Consumer<String> onSelect) {
        super(20);
        this.onSelect = onSelect;
        getStyleClass().add("sig-subtabs");

        for (int i = 0; i < items.size(); i++) {
            TabItem item = items.get(i);
            final int index = i;
            Button btn = new Button(item.label());
            btn.getStyleClass().add("sig-subtab");
            btn.setFocusTraversable(true);
            btn.setUserData(item.key());
            btn.setOnAction(e -> select(item.key()));
            btn.setOnKeyPressed(e -> {
                if (e.getCode() == KeyCode.RIGHT) {
                    int next = (index + 1) % tabButtons.size();
                    tabButtons.get(next).requestFocus();
                    e.consume();
                } else if (e.getCode() == KeyCode.LEFT) {
                    int prev = (index - 1 + tabButtons.size()) % tabButtons.size();
                    tabButtons.get(prev).requestFocus();
                    e.consume();
                }
            });
            tabButtons.add(btn);
            getChildren().add(btn);
        }

        if (initialKey != null) {
            select(initialKey, false);
        } else if (!items.isEmpty()) {
            select(items.get(0).key(), false);
        }
    }

    public void select(String key) {
        select(key, true);
    }

    private void select(String key, boolean notify) {
        this.activeKey = key;
        for (Button btn : tabButtons) {
            btn.getStyleClass().remove("sig-subtab-active");
            if (key.equals(btn.getUserData())) {
                btn.getStyleClass().add("sig-subtab-active");
            }
        }
        if (notify && onSelect != null) {
            onSelect.accept(key);
        }
    }

    public String getActiveKey() {
        return activeKey;
    }

    public record TabItem(String key, String label) {
    }
}
