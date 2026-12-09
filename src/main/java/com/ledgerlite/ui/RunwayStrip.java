package com.ledgerlite.ui;

import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;

import java.time.YearMonth;

/**
 * Signature craft: a ruler with one tick per day of the month (taller every 7th),
 * a 2px accent marker on today, and a spent-vs-allowance bar underneath that turns amber
 * at 80% and red past 100%. Drawn on a Canvas, not a chart. With no allowance it draws the
 * ruler only, never invented numbers.
 */
public class RunwayStrip extends Pane {

    private static final Color INK = Color.web("#111111");
    private static final Color INK_12 = Color.web("#E5E5E5");
    private static final Color ACCENT = Color.web("#1D4ED8");
    private static final Color WARN = Color.web("#D97706");
    private static final Color OVER = Color.web("#DC2626");

    private final Canvas canvas = new Canvas();
    private YearMonth month = YearMonth.now();
    private int todayDay = java.time.LocalDate.now().getDayOfMonth();
    private boolean showMarker = true;
    private long spentPaise;
    private long allowancePaise;

    public RunwayStrip() {
        setId("runway-strip");
        setMinHeight(72);
        setPrefHeight(72);
        setMaxHeight(72);
        getChildren().add(canvas);
        setFocusTraversable(false);
        widthProperty().addListener((o, a, b) -> redraw());
    }

    public void update(YearMonth month, int todayDay, boolean showMarker, long spentPaise, long allowancePaise) {
        this.month = month;
        this.todayDay = todayDay;
        this.showMarker = showMarker;
        this.spentPaise = spentPaise;
        this.allowancePaise = allowancePaise;
        redraw();
    }

    @Override
    protected void layoutChildren() {
        canvas.setWidth(getWidth());
        canvas.setHeight(getHeight());
        redraw();
    }

    private void redraw() {
        double w = canvas.getWidth();
        double h = canvas.getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }
        GraphicsContext g = canvas.getGraphicsContext2D();
        g.clearRect(0, 0, w, h);

        int days = month.lengthOfMonth();
        double step = w / days;
        double rulerBase = 40;

        for (int d = 1; d <= days; d++) {
            double x = Math.round((d - 1) * step) + 0.5;
            boolean weekTick = (d - 1) % 7 == 0;
            double tickH = weekTick ? 22 : 12;
            g.setStroke(d <= todayDay && showMarker ? INK : INK_12);
            g.setLineWidth(1);
            g.strokeLine(x, rulerBase, x, rulerBase - tickH);
        }
        g.setStroke(INK_12);
        g.strokeLine(0, rulerBase + 0.5, w, rulerBase + 0.5);

        if (showMarker) {
            double mx = Math.round((todayDay - 1) * step);
            g.setFill(ACCENT);
            g.fillRect(mx, 8, 2, rulerBase - 8 + 2);
        }

        // Spent vs allowance bar
        double barY = rulerBase + 14;
        double barH = 6;
        g.setFill(INK_12);
        g.fillRoundRect(0, barY, w, barH, 3, 3);
        if (allowancePaise > 0 && spentPaise > 0) {
            double ratio = (double) spentPaise / allowancePaise;
            double fillW = Math.min(1.0, ratio) * w;
            g.setFill(INK);
            g.fillRoundRect(0, barY, Math.min(fillW, 0.8 * w), barH, 3, 3);
            if (ratio > 0.8) {
                g.setFill(WARN);
                g.fillRect(0.8 * w, barY, Math.min(fillW, w) - 0.8 * w, barH);
            }
            if (ratio > 1.0) {
                g.setFill(OVER);
                g.fillRect(w - Math.max(6, w * 0.02), barY, Math.max(6, w * 0.02), barH);
            }
            // Pace line: where spending would sit if spread evenly to today
            double paceX = Math.round(((double) todayDay / days) * w);
            g.setStroke(INK);
            g.setLineWidth(1);
            g.strokeLine(paceX + 0.5, barY - 3, paceX + 0.5, barY + barH + 3);
        }
    }
}
