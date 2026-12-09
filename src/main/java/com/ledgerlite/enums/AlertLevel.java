package com.ledgerlite.enums;

/**
 * Threshold evaluation level for monthly category budgets.
 * Owned by Member 1 (Core OOP, Domain & Exceptions).
 */
public enum AlertLevel {
    SAFE("On Track"),
    WARNING_80("Approaching Limit"),
    EXCEEDED("Budget Exceeded");

    private final String label;

    AlertLevel(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    public static AlertLevel fromUtilization(double utilizationPct, int warningThresholdPct) {
        if (utilizationPct >= 100.0) {
            return EXCEEDED;
        }
        if (utilizationPct >= warningThresholdPct) {
            return WARNING_80;
        }
        return SAFE;
    }
}
