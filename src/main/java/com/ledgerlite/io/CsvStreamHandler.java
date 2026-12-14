package com.ledgerlite.io;

import com.ledgerlite.enums.ExpenseCategory;
import com.ledgerlite.enums.PaymentMode;
import com.ledgerlite.enums.TransactionType;
import com.ledgerlite.exception.DatabaseOperationException;
import com.ledgerlite.exception.InvalidTransactionException;
import com.ledgerlite.model.Expense;
import com.ledgerlite.model.Exportable;
import com.ledgerlite.model.Income;
import com.ledgerlite.model.RecurringExpense;
import com.ledgerlite.model.Transaction;
import com.ledgerlite.repository.TransactionRepository;

import com.ledgerlite.service.SessionManager;
import com.ledgerlite.enums.UserRole;
import com.ledgerlite.exception.UnauthorizedRoleException;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

/**
 * RFC-4180 CSV exporter and importer using Java Byte Streams
 * (BufferedOutputStream/FileOutputStream & BufferedInputStream/FileInputStream)
 * with synchronized file-access locks and atomic SQLite rollback on malformed rows.
 * Owned by Member 2 (JDBC, Generics, Collections, I/O & Threads).
 */
public class CsvStreamHandler {

    private static final int MAX_CSV_BYTES = 5 * 1024 * 1024; // 5 MB safety cap
    private final Object fileLock = new Object();
    private final TransactionRepository transactionRepository;

    private final SessionManager sessions;

    public CsvStreamHandler(TransactionRepository transactionRepository, SessionManager sessions) {
        this.sessions = sessions;
        this.transactionRepository = transactionRepository;
    }

    /**
     * Exports a list of transactions to an RFC-4180 CSV file via BufferedOutputStream.
     */
    public int exportTransactions(Path targetFile, List<Transaction> transactions)
            throws DatabaseOperationException {
        synchronized (fileLock) {
            long owner = sessions.requireRole(UserRole.STUDENT).getId();
            if (transactions.stream().anyMatch(tx -> tx.getUserId() != owner)) {
                throw new UnauthorizedRoleException("Cannot export another student's ledger.");
            }
            try (BufferedOutputStream out = new BufferedOutputStream(new FileOutputStream(targetFile.toFile()))) {
                out.write((Exportable.csvHeader() + "\r\n").getBytes(StandardCharsets.UTF_8));
                int count = 0;
                for (Transaction tx : transactions) {
                    out.write((tx.toCsvRow() + "\r\n").getBytes(StandardCharsets.UTF_8));
                    count++;
                }
                out.flush();
                return count;
            } catch (IOException e) {
                throw new DatabaseOperationException("Failed to export CSV to " + targetFile, e);
            }
        }
    }

    /**
     * Imports transactions from a CSV file via BufferedInputStream.
     * Validates every row before writing; commits all rows atomically or rolls back cleanly.
     */
    public List<Transaction> importTransactions(Path sourceFile, long userId)
            throws DatabaseOperationException {
        synchronized (fileLock) {
            sessions.requireOwnership(userId);
            String content = readFileBytes(sourceFile);
            List<String> lines = splitCsvLines(content);
            if (lines.isEmpty()) {
                throw new DatabaseOperationException("CSV file is empty.");
            }

            List<Transaction> parsed = new ArrayList<>();
            int startIndex = lines.get(0).trim().toLowerCase().startsWith("id,") ? 1 : 0;

            for (int i = startIndex; i < lines.size(); i++) {
                String line = lines.get(i).trim();
                if (line.isEmpty()) {
                    continue;
                }
                int lineNumber = i + 1;
                Transaction tx = parseAndValidateRow(line, lineNumber, userId);
                parsed.add(tx);
            }

            if (parsed.isEmpty()) {
                throw new DatabaseOperationException("CSV file contains no transaction rows to import.");
            }

            // Atomic insert: if any SQLite constraint fails, entire batch rolls back
            sessions.requireOwnership(userId);
            return transactionRepository.saveAllAtomic(parsed);
        }
    }

    private String readFileBytes(Path sourceFile) throws DatabaseOperationException {
        try (BufferedInputStream in = new BufferedInputStream(new FileInputStream(sourceFile.toFile()));
             ByteArrayOutputStream buffer = new ByteArrayOutputStream()) {
            byte[] chunk = new byte[4096];
            int read;
            int total = 0;
            while ((read = in.read(chunk)) != -1) {
                total += read;
                if (total > MAX_CSV_BYTES) {
                    throw new DatabaseOperationException("CSV file exceeds maximum allowed size of 5 MB.");
                }
                buffer.write(chunk, 0, read);
            }
            String csv = StandardCharsets.UTF_8.newDecoder()
                    .decode(java.nio.ByteBuffer.wrap(buffer.toByteArray())).toString();
            if (csv.indexOf(0) >= 0) throw new DatabaseOperationException("Expected a UTF-8 CSV file.");
            return csv;
        } catch (IOException e) {
            throw new DatabaseOperationException("Failed to read CSV file " + sourceFile, e);
        }
    }

    private Transaction parseAndValidateRow(String line, int lineNumber, long userId)
            throws DatabaseOperationException {
        List<String> cols = parseRfc4180Fields(line);
        // Header: id,date,type,category,payment_mode,amount_inr,recurrence_days,note
        if (cols.size() != 8) {
            throw new DatabaseOperationException(
                    "Malformed CSV at line " + lineNumber + ": expected 8 columns, found " + cols.size() + "."
            );
        }
        try {
            LocalDate date = LocalDate.parse(cols.get(1).trim());
            TransactionType type = TransactionType.valueOf(cols.get(2).trim().toUpperCase());
            ExpenseCategory category = ExpenseCategory.valueOf(cols.get(3).trim().toUpperCase());
            PaymentMode mode = PaymentMode.valueOf(cols.get(4).trim().toUpperCase());

            String amount = cols.get(5).trim();
            if (!amount.matches("[0-9]{1,17}([.][0-9]{1,2})?")) {
                throw new IllegalArgumentException("Invalid amount.");
            }
            BigDecimal amountInr = new BigDecimal(amount);
            long amountPaise = amountInr.multiply(BigDecimal.valueOf(100))
                    .setScale(0, RoundingMode.HALF_UP)
                    .longValueExact();

            String recStr = cols.get(6).trim();
            int recurrenceDays = recStr.isEmpty() ? 0 : Integer.parseInt(recStr);
            String note = cols.get(7).trim();

            Transaction tx = switch (type) {
                case EXPENSE -> new Expense(userId, category, mode, amountPaise, note, date);
                case RECURRING -> new RecurringExpense(userId, category, mode, amountPaise, note, date, recurrenceDays);
                case INCOME -> new Income(null, userId, category, mode, amountPaise, note, date, null, null, null);
            };
            tx.validate();
            return tx;
        } catch (DateTimeParseException | IllegalArgumentException | ArithmeticException
                 | InvalidTransactionException e) {
            throw new DatabaseOperationException(
                    "Invalid CSV data at line " + lineNumber + ": " + e.getMessage(), e
            );
        }
    }

    /**
     * Splits CSV text into logical lines while preserving quoted newlines.
     */
    private List<String> splitCsvLines(String content) throws DatabaseOperationException {
        List<String> lines = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < content.length(); i++) {
            char c = content.charAt(i);
            if (c == '"') {
                inQuotes = !inQuotes;
                current.append(c);
            } else if ((c == '\n' || c == '\r') && !inQuotes) {
                if (c == '\r' && i + 1 < content.length() && content.charAt(i + 1) == '\n') {
                    i++;
                }
                lines.add(current.toString());
                current.setLength(0);
            } else {
                current.append(c);
            }
        }
        if (inQuotes) throw new DatabaseOperationException("Unclosed CSV field.");
        if (!current.isEmpty()) {
            lines.add(current.toString());
        }
        return lines;
    }

    /**
     * Parses a single RFC-4180 CSV line supporting quoted fields and escaped "" quotes.
     */
    private List<String> parseRfc4180Fields(String line) {
        List<String> fields = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < line.length() && line.charAt(i + 1) == '"') {
                        current.append('"');
                        i++;
                    } else {
                        inQuotes = false;
                    }
                } else {
                    current.append(c);
                }
            } else {
                if (c == '"') {
                    inQuotes = true;
                } else if (c == ',') {
                    fields.add(current.toString());
                    current.setLength(0);
                } else {
                    current.append(c);
                }
            }
        }
        fields.add(current.toString());
        return fields;
    }
}
