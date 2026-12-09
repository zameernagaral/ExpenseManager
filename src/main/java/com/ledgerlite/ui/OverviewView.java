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
import javafx.scene.layout.HBox;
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

    public OverviewView(UiContext ctx) {
        super(32);
        this.ctx = ctx;
        setId("view-overview");
        setPadding(new Insets(32, 0, 48, 0));

        YearMonth month = YearMonth.now();
        Label h1 = new Label(UiContext.monthLabel(month));
        h1.setId("page-h1");
        h1.getStyleClass().add("type-h1");

        SignatureButton addBtn = SignatureButton.primary("Add transaction");
        addBtn.setOnAction(e -> ctx.router().navigate(SceneRouter.Route.STUDENT_TRANSACTIONS));
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);
        HBox header = new HBox(16, h1, sp, addBtn);
        header.setAlignment(Pos.CENTER_LEFT);
        getChildren().add(header);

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
        caption.setMaxWidth(220);

        if (hasAllowance) {
            setNumeral(ctx.moneyWhole(s.dailyRunwayPaise()));
            caption.setText("per day left to spend · " + s.daysRemainingInMonth() + " days left · "
                    + ctx.money(Math.max(0, s.remainingAllowancePaise())) + " of "
                    + ctx.money(s.monthlyAllowancePaise()) + " remaining");
        } else {
            dailyNumeral.setText("–");
            caption.setText("Add an Income transaction to see what you can spend each day.");
        }
        VBox right = new VBox(4, dailyNumeral, caption);
        right.setAlignment(Pos.TOP_LEFT);
        right.setPrefWidth(280);
        right.setMinWidth(280);

        VBox left = new VBox(8, strip);
        HBox.setHgrow(left, Priority.ALWAYS);
        HBox row = new HBox(32, left, right);
        row.setAlignment(Pos.TOP_LEFT);
        return row;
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
        HBox row = new HBox(48,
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
        if (valueStyle != null) {
            v.getStyleClass().add(valueStyle);
        }
        return new VBox(4, l, v);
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
                date.setMinWidth(100);
                Label note = new Label(tx.getNote() == null || tx.getNote().isBlank()
                        ? tx.getCategory().getDisplayName() : tx.getNote());
                note.getStyleClass().add("type-body");
                Label cat = new Label(tx.getCategory().getDisplayName());
                cat.getStyleClass().add("type-small");
                cat.setMinWidth(160);
                Label amt = new Label(ctx.money(tx.signedAmountPaise()));
                amt.getStyleClass().add("type-mono");
                amt.setMinWidth(120);
                amt.setAlignment(Pos.CENTER_RIGHT);
                Region sp = new Region();
                HBox.setHgrow(sp, Priority.ALWAYS);
                HBox row = new HBox(16, date, note, sp, cat, amt);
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
