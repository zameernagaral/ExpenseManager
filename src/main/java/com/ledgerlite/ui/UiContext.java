package com.ledgerlite.ui;

import com.ledgerlite.config.AppConfig;
import com.ledgerlite.config.ServiceRegistry;
import com.ledgerlite.exception.UnauthorizedRoleException;
import javafx.application.Platform;

import java.text.NumberFormat;
import java.time.format.TextStyle;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Shared handles every view needs: live services, router, shell, config, and small
 * formatting helpers. Views never touch the database directly; they call services only.
 */
public final class UiContext {

    private static final Locale INDIA = Locale.of("en", "IN");

    private final ServiceRegistry services;
    private final AppConfig config;
    private final AppShell shell;
    private final SceneRouter router;
    private final Map<String, String> drafts = new HashMap<>();

    public UiContext(ServiceRegistry services, AppConfig config, AppShell shell, SceneRouter router) {
        this.services = services;
        this.config = config;
        this.shell = shell;
        this.router = router;
    }

    public ServiceRegistry services() {
        return services;
    }

    public AppConfig config() {
        return config;
    }

    public AppShell shell() {
        return shell;
    }

    public SceneRouter router() {
        return router;
    }

    /** Unsaved form text that survives switching tabs (cleared on sign-out). */
    public Map<String, String> drafts() {
        return drafts;
    }

    public String currency() {
        return services.getSiteContentService().getSetting("currency_symbol", "₹");
    }

    /** Formats paise as e.g. ₹12,345.50 using Indian digit grouping. */
    public String money(long paise) {
        NumberFormat nf = NumberFormat.getNumberInstance(INDIA);
        nf.setMinimumFractionDigits(2);
        nf.setMaximumFractionDigits(2);
        String sign = paise < 0 ? "-" : "";
        return sign + currency() + nf.format(Math.abs(paise) / 100.0);
    }

    /** Whole-rupee version for large numerals. */
    public String moneyWhole(long paise) {
        NumberFormat nf = NumberFormat.getIntegerInstance(INDIA);
        return currency() + nf.format(paise / 100);
    }

    public static String monthLabel(java.time.YearMonth ym) {
        return ym.getMonth().getDisplayName(TextStyle.FULL, Locale.ENGLISH) + " " + ym.getYear();
    }

    /**
     * Central failure handler: a lost or invalid session sends the user back to sign in
     * instead of showing a broken screen. Returns the message safe to show inline.
     */
    public String handleFailure(Throwable t) {
        Throwable root = t;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        if (t instanceof UnauthorizedRoleException || root instanceof UnauthorizedRoleException) {
            Platform.runLater(() -> {
                drafts.clear();
                router.signOut();
            });
            return "Your session ended. Please sign in again.";
        }
        com.ledgerlite.config.ErrorMonitor.capture(t);
        String msg = t.getMessage();
        return (msg == null || msg.isBlank()) ? "Something went wrong. Please try again." : msg;
    }

    /** Parses a rupee amount like "1,250.50" into paise. Returns -1 on invalid input. */
    public static long parseRupeesToPaise(String raw) {
        if (raw == null) {
            return -1;
        }
        String cleaned = raw.replace(",", "").replace("₹", "").trim();
        if (cleaned.isEmpty() || !cleaned.matches("\\d{1,9}(\\.\\d{1,2})?")) {
            return -1;
        }
        return new java.math.BigDecimal(cleaned).movePointRight(2).longValueExact();
    }
}
