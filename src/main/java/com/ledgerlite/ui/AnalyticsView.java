package com.ledgerlite.ui;

import com.ledgerlite.enums.ExpenseCategory;
import com.ledgerlite.service.AnalyticsService;
import com.ledgerlite.service.BudgetService;
import com.ledgerlite.ui.components.SignatureEmptyState;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.CategoryAxis;
import javafx.scene.chart.LineChart;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.XYChart;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

/** Analytics: spend by category, cumulative spend through the month, and budget vs actual. */
public class AnalyticsView extends VBox {

    private final UiContext ctx;
    private final VBox chartsBox = new VBox(32);
    private final ComboBox<String> monthBox = new ComboBox<>();

    public AnalyticsView(UiContext ctx) {
        super(24);
        this.ctx = ctx;
        setId("view-analytics");
        setPadding(new Insets(32, 0, 48, 0));

        Label h1 = new Label("Where the money went");
        h1.setId("page-h1");
        h1.getStyleClass().add("type-h1");

        monthBox.setMinHeight(36);
        monthBox.setAccessibleText("Select month");
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);
        HBox header = new HBox(16, h1, sp, monthBox);
        header.setAlignment(Pos.CENTER_LEFT);

        getChildren().addAll(header, chartsBox);
        chartsBox.setId("analytics-charts");

        try {
            TreeSet<String> months = ctx.services().getAnalyticsService().getActiveMonths();
            List<String> desc = new ArrayList<>(months.descendingSet());
            monthBox.setItems(FXCollections.observableArrayList(desc));
            monthBox.setValue(YearMonth.now().toString());
            monthBox.valueProperty().addListener((o, a, b) -> render(YearMonth.parse(b)));
            render(YearMonth.now());
        } catch (Exception e) {
            chartsBox.getChildren().setAll(new SignatureEmptyState("Could not load analytics", ctx.handleFailure(e), null, null));
        }
    }

    private void render(YearMonth month) {
        chartsBox.getChildren().clear();
        try {
            AnalyticsService analytics = ctx.services().getAnalyticsService();
            AnalyticsService.MonthlySummary summary = analytics.getMonthlySummary(month);
            if (summary.totalExpensePaise() == 0) {
                chartsBox.getChildren().add(new SignatureEmptyState("No spending in " + UiContext.monthLabel(month),
                        "Charts appear once this month has at least one expense.", null, null));
                return;
            }
            chartsBox.getChildren().add(section("Spend by category", categoryChart(summary)));
            chartsBox.getChildren().add(section("Cumulative spend, " + UiContext.monthLabel(month),
                    cumulativeChart(analytics.getDailyCumulative(month), month)));
            chartsBox.getChildren().add(section("Budget vs actual", budgetChart(summary)));
        } catch (Exception e) {
            chartsBox.getChildren().add(new SignatureEmptyState("Could not load analytics", ctx.handleFailure(e), null, null));
        }
    }

    private VBox section(String title, Node chart) {
        Label t = new Label(title);
        t.getStyleClass().add("type-h3");
        return new VBox(12, t, chart);
    }

    private Node categoryChart(AnalyticsService.MonthlySummary s) {
        CategoryAxis x = new CategoryAxis();
        NumberAxis y = new NumberAxis();
        y.setLabel("Rupees");
        BarChart<String, Number> chart = new BarChart<>(x, y);
        styleChart(chart, 300);
        chart.setLegendVisible(false);
        XYChart.Series<String, Number> series = new XYChart.Series<>();
        List<Map.Entry<ExpenseCategory, Long>> entries = new ArrayList<>(s.categorySpendPaise().entrySet());
        entries.sort((a, b) -> Long.compare(b.getValue(), a.getValue()));
        for (var en : entries) {
            XYChart.Data<String, Number> d = new XYChart.Data<>(en.getKey().getDisplayName(), en.getValue() / 100.0);
            attachValueLabel(d, ctx.moneyWhole(en.getValue()));
            series.getData().add(d);
        }
        chart.getData().add(series);
        return chart;
    }

    private Node cumulativeChart(TreeMap<LocalDate, Long> cumulative, YearMonth month) {
        NumberAxis x = new NumberAxis(1, month.lengthOfMonth(), 5);
        x.setLabel("Day of month");
        NumberAxis y = new NumberAxis();
        y.setLabel("Rupees spent");
        LineChart<Number, Number> chart = new LineChart<>(x, y);
        styleChart(chart, 280);
        chart.setLegendVisible(false);
        chart.setCreateSymbols(false);
        XYChart.Series<Number, Number> series = new XYChart.Series<>();
        int lastDay = month.equals(YearMonth.now()) ? LocalDate.now().getDayOfMonth() : month.lengthOfMonth();
        long running = 0;
        for (int d = 1; d <= lastDay; d++) {
            Map.Entry<LocalDate, Long> floor = cumulative.floorEntry(month.atDay(d));
            running = floor == null ? 0 : floor.getValue();
            series.getData().add(new XYChart.Data<>(d, running / 100.0));
        }
        chart.getData().add(series);
        return chart;
    }

    private Node budgetChart(AnalyticsService.MonthlySummary s) {
        CategoryAxis x = new CategoryAxis();
        NumberAxis y = new NumberAxis();
        y.setLabel("Rupees");
        BarChart<String, Number> chart = new BarChart<>(x, y);
        styleChart(chart, 300);
        XYChart.Series<String, Number> spent = new XYChart.Series<>();
        spent.setName("Spent");
        XYChart.Series<String, Number> limit = new XYChart.Series<>();
        limit.setName("Limit");
        boolean any = false;
        for (ExpenseCategory cat : ExpenseCategory.budgetableCategories()) {
            BudgetService.BudgetStatus b = s.budgetStatuses().get(cat);
            if (b == null || !b.hasBudget()) {
                continue;
            }
            any = true;
            XYChart.Data<String, Number> sd = new XYChart.Data<>(cat.getDisplayName(), b.spentRupees());
            attachValueLabel(sd, ctx.moneyWhole(b.spentPaise()));
            spent.getData().add(sd);
            limit.getData().add(new XYChart.Data<>(cat.getDisplayName(), b.limitRupees()));
        }
        if (!any) {
            return new SignatureEmptyState("No budgets set", "Set a limit in Budgets to compare it with spending.", null, null);
        }
        chart.getData().addAll(spent, limit);
        return chart;
    }

    private void styleChart(XYChart<?, ?> chart, double height) {
        chart.setAnimated(false);
        chart.setMinHeight(height);
        chart.setPrefHeight(height);
        chart.setHorizontalGridLinesVisible(true);
        chart.setVerticalGridLinesVisible(false);
        chart.setAlternativeRowFillVisible(false);
        chart.setAlternativeColumnFillVisible(false);
        chart.setMaxWidth(Double.MAX_VALUE);
    }

    /** Direct label on top of each bar so the chart needs no separate legend lookup. */
    private void attachValueLabel(XYChart.Data<String, Number> data, String text) {
        data.nodeProperty().addListener((o, old, node) -> {
            if (node instanceof StackPane pane) {
                Label l = new Label(text);
                l.getStyleClass().add("type-caption");
                l.setMouseTransparent(true);
                pane.getChildren().add(l);
                StackPane.setAlignment(l, Pos.TOP_CENTER);
                l.setTranslateY(-16);
            }
        });
    }
}
