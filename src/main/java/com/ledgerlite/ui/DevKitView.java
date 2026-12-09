package com.ledgerlite.ui;

import com.ledgerlite.ui.components.LoadingSkeleton;
import com.ledgerlite.ui.components.SignatureButton;
import com.ledgerlite.ui.components.SignatureCard;
import com.ledgerlite.ui.components.SignatureEmptyState;
import com.ledgerlite.ui.components.SignatureInput;
import com.ledgerlite.ui.components.SignatureTabs;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

import java.util.List;

/**
 * Development-only component showcase (/dev/kit).
 * Blocked in production by SceneRouter. Verifies Direction A typography,
 * Two-Layer UI Kit components, inline validation, keyboard tabs, and empty/skeleton states.
 */
public class DevKitView extends VBox {

    public DevKitView(boolean reduceMotion) {
        super(24);
        setId("view-dev-kit");

        // Header
        Label h1 = new Label("Departure Board UI Kit");
        h1.setId("page-h1");
        h1.getStyleClass().add("type-h1");

        Label lead = new Label("Swiss monochrome tokens, 56px unified shell, and accessible primitives for LedgerLite.");
        lead.getStyleClass().add("type-lead");
        lead.setWrapText(true);

        VBox header = new VBox(8, h1, lead);

        // Sub-nav tabs (keyboard navigable)
        Label tabStatus = new Label("Active section: Controls");
        tabStatus.getStyleClass().add("type-small");

        SignatureTabs tabs = new SignatureTabs(
                List.of(
                        new SignatureTabs.TabItem("controls", "Controls"),
                        new SignatureTabs.TabItem("inputs", "Inputs"),
                        new SignatureTabs.TabItem("states", "States")
                ),
                "controls",
                key -> tabStatus.setText("Active section: " + key.substring(0, 1).toUpperCase() + key.substring(1))
        );

        // Card 1: Buttons & Typography (strictly ONE primary button per view)
        Label btnHeading = new Label("Buttons & Hierarchy");
        btnHeading.getStyleClass().add("type-h3");

        SignatureButton primaryBtn = SignatureButton.primary("Add Expense");
        SignatureButton outlineBtn = SignatureButton.outline("Export CSV");
        SignatureButton textBtn = SignatureButton.text("Undo Delete");
        SignatureButton dangerBtn = SignatureButton.danger("Reset Demo Data");

        HBox buttonRow = new HBox(12, primaryBtn, outlineBtn, textBtn, dangerBtn);
        buttonRow.setAlignment(Pos.CENTER_LEFT);

        Label monoSample = new Label("₹ 1,450.00  ·  2026-12-09  ·  FOOD");
        monoSample.getStyleClass().add("type-mono");

        SignatureCard controlsCard = new SignatureCard(btnHeading, buttonRow, monoSample);

        // Card 2: Accessible Inputs with inline validation
        Label inputHeading = new Label("Form Inputs & Inline Validation");
        inputHeading.getStyleClass().add("type-h3");

        SignatureInput amountInput = SignatureInput.text("Amount (INR)", "e.g. 250.00");
        SignatureInput noteInput = SignatureInput.text("Note", "Lunch at campus mess");
        noteInput.setError("Enter a short description before saving.");

        SignatureCard inputsCard = new SignatureCard(inputHeading, amountInput, noteInput);

        // Card 3: Empty State & Loading Skeleton
        SignatureEmptyState emptyState = new SignatureEmptyState(
                "No transactions logged yet",
                "Add your first expense or set a monthly allowance in Budgets to start tracking your daily runway.",
                "Set Allowance",
                () -> tabStatus.setText("Action triggered: Set Allowance")
        );

        LoadingSkeleton skeleton = new LoadingSkeleton(320, 40, reduceMotion);

        getChildren().addAll(header, tabs, tabStatus, controlsCard, inputsCard, emptyState, skeleton);
    }
}
