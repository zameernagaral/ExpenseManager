package com.ledgerlite.ui;

import com.ledgerlite.enums.AlertLevel;
import com.ledgerlite.enums.ExpenseCategory;
import com.ledgerlite.model.Transaction;
import com.ledgerlite.service.AnalyticsService;
import com.ledgerlite.service.BudgetService;
import com.ledgerlite.service.LedgerService;
import com.ledgerlite.ui.components.SignatureButton;
import com.ledgerlite.ui.components.SignatureInput;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;
import javafx.util.Duration;

import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

/**
 * Budgets as collapsed 56px rows. Hover or keyboard focus expands a row to 140px with the last
 * three transactions and an inline limit editor. Only one row is open at a time.
 */
public class BudgetsView extends VBox {

    private static final double ROW_COLLAPSED = 56;
    private static final double ROW_EXPANDED = 140;

    private final UiContext ctx;
    private final YearMonth month = YearMonth.now();
    private final VBox rowsBox = new VBox(0);
    private final List<BudgetRow> rows = new ArrayList<>();
    private final Label pageStatus = new Label();

    public BudgetsView(UiContext ctx) {
        super(24);
        this.ctx = ctx;
        setId("view-budgets");
        setPadding(new Insets(32, 0, 48, 0));

        Label h1 = new Label(UiContext.monthLabel(month) + " budgets");
        h1.setId("page-h1");
        h1.getStyleClass().add("type-h1");

        int daysLeft = month.lengthOfMonth() - java.time.LocalDate.now().getDayOfMonth() + 1;
        Label sub = new Label(daysLeft + " of " + month.lengthOfMonth() + " days left. Hover or tab to a category to edit its limit.");
        sub.getStyleClass().add("type-lead");

        pageStatus.getStyleClass().add("type-small");
        pageStatus.setVisible(false);
        pageStatus.setManaged(false);

        getChildren().addAll(h1, sub, rowsBox, pageStatus);
        rowsBox.setId("budget-rows");
        load();
    }

    private void load() {
        rowsBox.getChildren().clear();
        rows.clear();
        try {
            HashMap<ExpenseCategory, BudgetService.BudgetStatus> statuses =
                    ctx.services().getBudgetService().evaluateMonthlyBudgets(month);
            for (ExpenseCategory cat : ExpenseCategory.budgetableCategories()) {
                BudgetService.BudgetStatus st = statuses.get(cat);
                BudgetRow row = new BudgetRow(cat, st);
                rows.add(row);
                rowsBox.getChildren().add(row);
            }
        } catch (Exception e) {
            Label err = new Label(ctx.handleFailure(e));
            err.getStyleClass().add("sig-input-error");
            rowsBox.getChildren().add(err);
        }
    }

    private void openOnly(BudgetRow target) {
        for (BudgetRow r : rows) {
            if (r != target) {
                r.collapse();
            }
        }
        target.expand();
    }

    private final class BudgetRow extends VBox {
        private final ExpenseCategory category;
        private final BudgetService.BudgetStatus status;
        private final VBox detail = new VBox(8);
        private boolean detailLoaded = false;
        private boolean open = false;
        private Timeline timeline;

        BudgetRow(ExpenseCategory category, BudgetService.BudgetStatus status) {
            this.category = category;
            this.status = status;
            setId("budget-row-" + category.name());
            setMinHeight(ROW_COLLAPSED);
            setPrefHeight(ROW_COLLAPSED);
            setMaxHeight(ROW_COLLAPSED);
            setStyle("-fx-border-color: transparent transparent -ink-12 transparent; -fx-border-width: 0 0 1 0;");
            setFocusTraversable(true);
            setAccessibleText(category.getDisplayName() + " budget row");

            Label name = new Label(category.getDisplayName());
            name.getStyleClass().add("type-body");
            name.setMinWidth(200);

            boolean has = status != null && status.hasBudget();
            Label amounts = new Label(has
                    ? ctx.money(status.spentPaise()) + " / " + ctx.money(status.limitPaise())
                    : (status == null || status.spentPaise() == 0 ? "No limit set" : ctx.money(status.spentPaise()) + " · no limit"));
            amounts.getStyleClass().add("type-mono");
            amounts.setMinWidth(230);

            Region gauge = gauge(has ? status : null);
            HBox.setHgrow(gauge, Priority.ALWAYS);
            Label pct = new Label(has ? String.format("%.0f%%", status.utilizationPct()) : "");
            pct.getStyleClass().add("type-mono");
            pct.setMinWidth(48);
            pct.setAlignment(Pos.CENTER_RIGHT);
            if (has && status.alertLevel() == AlertLevel.EXCEEDED) {
                pct.getStyleClass().add("status-over-text");
            } else if (has && status.alertLevel() == AlertLevel.WARNING_80) {
                pct.getStyleClass().add("status-warn-text");
            }

            HBox header = new HBox(16, name, amounts, gauge, pct);
            header.setAlignment(Pos.CENTER_LEFT);
            header.setMinHeight(ROW_COLLAPSED - 1);
            header.setPrefHeight(ROW_COLLAPSED - 1);

            detail.setPadding(new Insets(0, 0, 8, 0));
            detail.setVisible(false);

            getChildren().addAll(header, detail);
            Rectangle clip = new Rectangle();
            clip.widthProperty().bind(widthProperty());
            clip.heightProperty().bind(heightProperty());
            setClip(clip);

            hoverProperty().addListener((o, was, now) -> {
                if (now) {
                    openOnly(this);
                } else if (!isFocusWithin()) {
                    collapse();
                }
            });
            focusWithinProperty().addListener((o, was, now) -> {
                if (now) {
                    openOnly(this);
                } else if (!isHover()) {
                    collapse();
                }
            });
        }

        private Region gauge(BudgetService.BudgetStatus st) {
            StackPane track = new StackPane();
            track.setMinHeight(6);
            track.setPrefHeight(6);
            track.setMaxHeight(6);
            track.setStyle("-fx-background-color: -ink-12; -fx-background-radius: 3;");
            Region fill = new Region();
            fill.setMinHeight(6);
            fill.setMaxHeight(6);
            String color = "-ink";
            if (st != null && st.alertLevel() == AlertLevel.WARNING_80) {
                color = "-status-warn-fill";
            } else if (st != null && st.alertLevel() == AlertLevel.EXCEEDED) {
                color = "-status-over";
            }
            fill.setStyle("-fx-background-color: " + color + "; -fx-background-radius: 3;");
            StackPane.setAlignment(fill, Pos.CENTER_LEFT);
            double ratio = st == null ? 0 : Math.min(1.0, st.utilizationPct() / 100.0);
            fill.maxWidthProperty().bind(track.widthProperty().multiply(ratio));
            fill.prefWidthProperty().bind(track.widthProperty().multiply(ratio));
            track.getChildren().add(fill);
            track.setAlignment(Pos.CENTER_LEFT);
            return track;
        }

        void expand() {
            if (open) {
                return;
            }
            open = true;
            if (!detailLoaded) {
                buildDetail();
                detailLoaded = true;
            }
            detail.setVisible(true);
            animateHeight(ROW_EXPANDED);
        }

        void collapse() {
            if (!open) {
                return;
            }
            open = false;
            animateHeight(ROW_COLLAPSED);
            detail.setVisible(false);
        }

        private void animateHeight(double target) {
            if (timeline != null) {
                timeline.stop();
            }
            if (ctx.config().isReduceMotion()) {
                setMinHeight(target);
                setPrefHeight(target);
                setMaxHeight(target);
                return;
            }
            setMinHeight(Region.USE_PREF_SIZE);
            setMaxHeight(Region.USE_PREF_SIZE);
            timeline = new Timeline(new KeyFrame(Duration.millis(160),
                    new KeyValue(prefHeightProperty(), target)));
            timeline.setOnFinished(e -> {
                setMinHeight(target);
                setMaxHeight(target);
            });
            timeline.play();
        }

        private void buildDetail() {
            VBox recent = new VBox(2);
            try {
                List<Transaction> last = ctx.services().getLedgerService().filterTransactions(
                        new LedgerService.TransactionFilter(category, null, month.atDay(1), month.atEndOfMonth(),
                                null, null, 3));
                if (last.isEmpty()) {
                    Label none = new Label("No spending in this category yet.");
                    none.getStyleClass().add("type-caption");
                    recent.getChildren().add(none);
                }
                for (Transaction tx : last) {
                    Label l = new Label(tx.getTxDate() + "  " + (tx.getNote() == null ? "" : tx.getNote())
                            + "  " + ctx.money(tx.getAmountPaise()));
                    l.getStyleClass().add("type-caption");
                    recent.getChildren().add(l);
                }
            } catch (Exception e) {
                Label err = new Label(ctx.handleFailure(e));
                err.getStyleClass().add("type-caption");
                recent.getChildren().add(err);
            }

            SignatureInput limit = SignatureInput.text("Monthly limit", "e.g. 4000");
            limit.setPrefWidth(180);
            if (status != null && status.hasBudget()) {
                limit.setValue(String.valueOf(status.limitPaise() / 100));
            }
            SignatureButton save = SignatureButton.outline("Save limit");
            save.setMinHeight(36);
            save.setOnAction(e -> {
                limit.clearError();
                long paise = UiContext.parseRupeesToPaise(limit.getValue());
                if (paise <= 0) {
                    limit.setError("Enter an amount above zero.");
                    return;
                }
                try {
                    ctx.services().getBudgetService().upsertBudget(category, month, paise);
                    load();
                } catch (Exception ex) {
                    limit.setError(ctx.handleFailure(ex));
                }
            });
            HBox editor = new HBox(12, limit, save);
            editor.setAlignment(Pos.BOTTOM_LEFT);

            Label cap = new Label("Last three in " + category.getDisplayName());
            cap.getStyleClass().add("type-caption");
            VBox left = new VBox(4, cap, recent);
            HBox.setHgrow(left, Priority.ALWAYS);
            HBox body = new HBox(32, left, editor);
            body.setAlignment(Pos.TOP_LEFT);
            detail.getChildren().setAll(body);
        }
    }
}
