package com.ledgerlite.ui;

import com.ledgerlite.enums.AlertLevel;
import com.ledgerlite.enums.ExpenseCategory;
import com.ledgerlite.model.Transaction;
import com.ledgerlite.service.AnalyticsService;
import com.ledgerlite.service.BudgetService;
import com.ledgerlite.service.LedgerService;
import com.ledgerlite.ui.components.SignatureButton;
import com.ledgerlite.ui.components.SignatureEmptyState;
import javafx.animation.ScaleTransition;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;

/** Overview: Monthly Runway Strip, ₹/day numeral, month totals, budget alerts, recent activity, account/privacy. */
public class OverviewView extends VBox {

    private final UiContext ctx;
    private final Label dailyNumeral = new Label("–");
    private String lastNumeral = "";
    private final java.util.List<Label> recentCategories = new java.util.ArrayList<>();
    private final VBox headerSlot = new VBox();
    private final VBox runwaySlot = new VBox();
    private Label headerTitle;
    private SignatureButton headerAddBtn;
    private VBox runwayLeft;
    private VBox runwayRight;
    private Boolean compactLayout = null;

    public OverviewView(UiContext ctx) {
        super(32);
        this.ctx = ctx;
        setId("view-overview");
        setPadding(new Insets(32, 0, 48, 0));

        YearMonth month = YearMonth.now();
        headerTitle = new Label(UiContext.monthLabel(month));
        headerTitle.setId("page-h1");
        headerTitle.getStyleClass().add("type-h1");
        headerTitle.setWrapText(true);

        headerAddBtn = SignatureButton.primary("Add transaction");
        headerAddBtn.setMinWidth(Region.USE_PREF_SIZE);
        headerAddBtn.setOnAction(e -> ctx.router().navigate(SceneRouter.Route.STUDENT_TRANSACTIONS));
        getChildren().add(headerSlot);

        try {
            AnalyticsService.MonthlySummary summary = ctx.services().getAnalyticsService().getMonthlySummary(month);
            getChildren().add(buildRunway(summary, month));
            getChildren().add(buildTotals(summary));
            getChildren().add(buildAlerts(summary));
            getChildren().add(buildRecent(month));
        } catch (Exception e) {
            getChildren().add(new SignatureEmptyState("Could not load this month", ctx.handleFailure(e), null, null));
        }
        getChildren().add(buildAccountSection());

        applyResponsive(ctx.shell().isNarrowMode());
        widthProperty().addListener((o, oldW, newW) -> {
            if (newW.doubleValue() > 0) {
                applyResponsive(newW.doubleValue() < 640);
            }
        });
    }

    private void applyResponsive(boolean compact) {
        if (compactLayout != null && compactLayout == compact) {
            return;
        }
        compactLayout = compact;

        if (compact) {
            VBox h = new VBox(12, headerTitle, headerAddBtn);
            h.setAlignment(Pos.CENTER_LEFT);
            headerSlot.getChildren().setAll(h);
        } else {
            Region sp = new Region();
            HBox.setHgrow(sp, Priority.ALWAYS);
            HBox h = new HBox(16, headerTitle, sp, headerAddBtn);
            h.setAlignment(Pos.CENTER_LEFT);
            headerSlot.getChildren().setAll(h);
        }

        if (runwayLeft != null && runwayRight != null) {
            if (compact) {
                runwayRight.setMinWidth(0);
                runwayRight.setPrefWidth(Region.USE_COMPUTED_SIZE);
                VBox stack = new VBox(16, runwayLeft, runwayRight);
                stack.setAlignment(Pos.TOP_LEFT);
                runwaySlot.getChildren().setAll(stack);
            } else {
                runwayRight.setMinWidth(280);
                runwayRight.setPrefWidth(280);
                HBox row = new HBox(32, runwayLeft, runwayRight);
                row.setAlignment(Pos.TOP_LEFT);
                runwaySlot.getChildren().setAll(row);
            }
        }

        for (Label cat : recentCategories) {
            cat.setVisible(!compact);
            cat.setManaged(!compact);
        }
    }

    private Node buildRunway(AnalyticsService.MonthlySummary s, YearMonth month) {
        RunwayStrip strip = new RunwayStrip();
        boolean hasAllowance = s.monthlyAllowancePaise() > 0;
        strip.update(month, LocalDate.now().getDayOfMonth(), hasAllowance,
                s.totalExpensePaise(), s.monthlyAllowancePaise());
        HBox.setHgrow(strip, Priority.ALWAYS);

        dailyNumeral.getStyleClass().add("type-runway");
        dailyNumeral.setId("runway-numeral");
        dailyNumeral.setMinWidth(Region.USE_PREF_SIZE);
        Label caption = new Label();
        caption.getStyleClass().add("type-small");
        caption.setWrapText(true);
        caption.setMaxWidth(260);

        if (hasAllowance) {
            setNumeral(ctx.moneyWhole(s.dailyRunwayPaise()));
            caption.setText("per day left to spend · " + s.daysRemainingInMonth() + " days left · "
                    + ctx.money(Math.max(0, s.remainingAllowancePaise())) + " of "
                    + ctx.money(s.monthlyAllowancePaise()) + " remaining");
        } else {
            dailyNumeral.setText("–");
            caption.setText("Add an Income transaction to see what you can spend each day.");
        }
        runwayRight = new VBox(4, dailyNumeral, caption);
        runwayRight.setAlignment(Pos.TOP_LEFT);

        runwayLeft = new VBox(8, strip);
        HBox.setHgrow(runwayLeft, Priority.ALWAYS);
        return runwaySlot;
    }

    /** Split-flap roll: the numeral flips on Y (180ms total) when the value changes. Snaps under reduce-motion. */
    private void setNumeral(String value) {
        if (value.equals(lastNumeral)) {
            return;
        }
        boolean animate = !ctx.config().isReduceMotion() && !lastNumeral.isEmpty();
        lastNumeral = value;
        if (!animate) {
            dailyNumeral.setText(value);
            return;
        }
        ScaleTransition down = new ScaleTransition(Duration.millis(90), dailyNumeral);
        down.setToY(0.0);
        down.setOnFinished(e -> {
            dailyNumeral.setText(value);
            ScaleTransition up = new ScaleTransition(Duration.millis(90), dailyNumeral);
            up.setToY(1.0);
            up.play();
        });
        down.play();
    }

    private Node buildTotals(AnalyticsService.MonthlySummary s) {
        FlowPane row = new FlowPane(48, 16,
                metric("Income", ctx.money(s.totalIncomePaise()), null),
                metric("Spent", ctx.money(s.totalExpensePaise()), null),
                metric("Net", ctx.money(s.netBalancePaise()), s.netBalancePaise() < 0 ? "status-over-text" : null),
                metric("Transactions", String.valueOf(s.transactionCount()), null));
        row.setId("month-totals");
        return row;
    }

    private VBox metric(String label, String value, String valueStyle) {
        Label l = new Label(label);
        l.getStyleClass().add("type-caption");
        Label v = new Label(value);
        v.getStyleClass().addAll("type-h2");
        v.setStyle("-fx-font-family: \"IBM Plex Mono\"; -fx-font-size: 20px;");
        v.setMinWidth(Region.USE_PREF_SIZE);
        if (valueStyle != null) {
            v.getStyleClass().add(valueStyle);
        }
        VBox box = new VBox(4, l, v);
        box.setMinWidth(130);
        return box;
    }

    private Node buildAlerts(AnalyticsService.MonthlySummary s) {
        VBox box = new VBox(8);
        Label title = new Label("Budget watch");
        title.getStyleClass().add("type-h3");
        box.getChildren().add(title);
        int shown = 0;
        for (Map.Entry<ExpenseCategory, BudgetService.BudgetStatus> entry : s.budgetStatuses().entrySet()) {
            BudgetService.BudgetStatus b = entry.getValue();
            if (!b.hasBudget() || b.alertLevel() == AlertLevel.SAFE) {
                continue;
            }
            Label line = new Label(String.format("%s: %s of %s used (%.0f%%) · %s",
                    entry.getKey().getDisplayName(), ctx.money(b.spentPaise()), ctx.money(b.limitPaise()),
                    b.utilizationPct(), b.alertLevel().getLabel()));
            line.getStyleClass().add(b.alertLevel() == AlertLevel.EXCEEDED ? "status-over-text" : "status-warn-text");
            line.setWrapText(true);
            line.setMaxWidth(Double.MAX_VALUE);
            box.getChildren().add(line);
            shown++;
        }
        if (shown == 0) {
            Label none = new Label("Every budget is on track this month.");
            none.getStyleClass().add("type-small");
            box.getChildren().add(none);
        }
        return box;
    }

    private Node buildRecent(YearMonth month) {
        VBox box = new VBox(0);
        Label title = new Label("Recent activity");
        title.getStyleClass().add("type-h3");
        VBox.setMargin(title, new Insets(0, 0, 8, 0));
        box.getChildren().add(title);
        try {
            List<Transaction> recent = ctx.services().getLedgerService().filterTransactions(
                    new LedgerService.TransactionFilter(null, null, null, null, null, null, 5));
            if (recent.isEmpty()) {
                box.getChildren().add(new SignatureEmptyState("No transactions yet",
                        "Add your first expense or income to start the runway.", "Add transaction",
                        () -> ctx.router().navigate(SceneRouter.Route.STUDENT_TRANSACTIONS)));
            }
            for (Transaction tx : recent) {
                Label date = new Label(tx.getTxDate().toString());
                date.getStyleClass().add("type-mono");
                date.setMinWidth(Region.USE_PREF_SIZE);
                Label note = new Label(tx.getNote() == null || tx.getNote().isBlank()
                        ? tx.getCategory().getDisplayName() : tx.getNote());
                note.getStyleClass().add("type-body");
                note.setMinWidth(0);
                note.setMaxWidth(Double.MAX_VALUE);
                HBox.setHgrow(note, Priority.ALWAYS);
                Label cat = new Label(tx.getCategory().getDisplayName());
                cat.getStyleClass().add("type-small");
                cat.setMinWidth(150);
                recentCategories.add(cat);
                Label amt = new Label(ctx.money(tx.signedAmountPaise()));
                amt.getStyleClass().add("type-mono");
                amt.setMinWidth(Region.USE_PREF_SIZE);
                amt.setAlignment(Pos.CENTER_RIGHT);
                HBox row = new HBox(12, date, note, cat, amt);
                row.setAlignment(Pos.CENTER_LEFT);
                row.setMinHeight(40);
                row.setStyle("-fx-border-color: transparent transparent -ink-12 transparent; -fx-border-width: 0 0 1 0;");
                box.getChildren().add(row);
            }
        } catch (Exception e) {
            Label err = new Label(ctx.handleFailure(e));
            err.getStyleClass().add("sig-input-error");
            box.getChildren().add(err);
        }
        return box;
    }

    private Node buildAccountSection() {
        VBox box = new VBox(8);
        Label title = new Label("Account and privacy");
        title.getStyleClass().add("type-h3");
        Label copy = new Label("Your ledger lives only in a database on this computer. You can ask the administrator to erase it.");
        copy.getStyleClass().add("type-small");
        copy.setWrapText(true);
        copy.setMaxWidth(560);
        Label status = new Label();
        status.getStyleClass().add("type-small");
        status.setVisible(false);
        status.setManaged(false);
        status.setId("deletion-status");

        SignatureButton del = SignatureButton.danger("Request data deletion");
        del.setId("request-deletion");
        del.setOnAction(e -> {
            var reason = Dialogs.promptReason(ctx, "Request data deletion",
                    "The administrator will review your request and erase your account and transactions. "
                            + "You stay signed in until it is processed.", "Send request");
            if (reason.isEmpty()) {
                return;
            }
            del.setDisable(true);
            try {
                ctx.services().getAuthService().requestDataDeletion(reason.get());
                status.setText("Request sent. The administrator will process it.");
                status.setVisible(true);
                status.setManaged(true);
            } catch (Exception ex) {
                status.setText(ctx.handleFailure(ex));
                status.getStyleClass().add("sig-input-error");
                status.setVisible(true);
                status.setManaged(true);
                del.setDisable(false);
            }
        });
        box.getChildren().addAll(title, copy, del, status);
        return box;
    }
}
