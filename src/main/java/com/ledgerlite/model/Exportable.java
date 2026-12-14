package com.ledgerlite.model;

/**
 * Contract for RFC-4180 CSV exportable domain rows.
 * Demonstrates default, static, and private interface methods.
 * Owned by Member 1 (Core OOP, Domain & Exceptions).
 */
public interface Exportable {

    String CSV_HEADER = "id,date,type,category,payment_mode,amount_inr,recurrence_days,note";

    String toCsvRow();

    static String csvHeader() {
        return CSV_HEADER;
    }

    default String escapeCsv(String raw) {
        return formatRfc4180(raw);
    }

    private static String formatRfc4180(String raw) {
        if (raw == null) {
            return "";
        }
        // Spreadsheet programs may evaluate even quoted cells as formulas.
        String trimmed = raw.stripLeading();
        if (!trimmed.isEmpty() && "=+-@".indexOf(trimmed.charAt(0)) >= 0) {
            raw = "'" + raw;
        }
        boolean needsQuotes = raw.contains(",") || raw.contains("\"")
                || raw.contains("\n") || raw.contains("\r");
        if (!needsQuotes) {
            return raw;
        }
        return "\"" + raw.replace("\"", "\"\"") + "\"";
    }
}
