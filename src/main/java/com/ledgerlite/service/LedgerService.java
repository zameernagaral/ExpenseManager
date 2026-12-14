package com.ledgerlite.service;

import com.ledgerlite.enums.ExpenseCategory;
import com.ledgerlite.enums.PaymentMode;
import com.ledgerlite.enums.UserRole;
import com.ledgerlite.exception.BudgetExceededException;
import com.ledgerlite.exception.DatabaseOperationException;
import com.ledgerlite.exception.InvalidTransactionException;
import com.ledgerlite.model.Transaction;
import com.ledgerlite.model.User;
import com.ledgerlite.repository.TransactionRepository;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.LinkedList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Student ledger service supporting CRUD, filtering, cursor pagination,
 * LinkedList undo stack for soft deletes, IDOR checks, and BudgetExceededException flow.
 * Owned by Member 2 (JDBC, Generics, Collections, I/O & Threads).
 */
public class LedgerService {

    private static final int MAX_UNDO_STACK_SIZE = 25;

    private final TransactionRepository transactionRepository;
    private final BudgetService budgetService;
    private final SessionManager sessionManager;
    private final LinkedList<Transaction> undoStack = new LinkedList<>();
    private volatile Consumer<Pair<Long, YearMonth>> onLedgerMutated;

    public LedgerService(
            TransactionRepository transactionRepository,
            BudgetService budgetService,
            SessionManager sessionManager
    ) {
        this.transactionRepository = transactionRepository;
        this.budgetService = budgetService;
        this.sessionManager = sessionManager;
    }

    public void setOnLedgerMutated(Consumer<Pair<Long, YearMonth>> listener) {
        this.onLedgerMutated = listener;
    }

    public record TransactionFilter(
            ExpenseCategory category,
            PaymentMode paymentMode,
            LocalDate fromDate,
            LocalDate toDate,
            String keyword,
            Long cursorId,
            int limit
    ) {
        public static TransactionFilter all() {
            return new TransactionFilter(null, null, null, null, null, null, 200);
        }

        public static TransactionFilter forMonth(YearMonth month) {
            return new TransactionFilter(null, null, month.atDay(1), month.atEndOfMonth(), null, null, 500);
        }
    }

    public Transaction addTransaction(Transaction tx, boolean allowBudgetOverride)
            throws InvalidTransactionException, BudgetExceededException, DatabaseOperationException {
        User student = sessionManager.requireRole(UserRole.STUDENT);
        tx.setUserId(student.getId());
        tx.validate();

        if (!allowBudgetOverride) {
            budgetService.checkBudgetImpact(tx, null);
        }

        Transaction saved = transactionRepository.save(tx);
        notifyMutated(student.getId(), YearMonth.from(saved.getTxDate()));
        return saved;
    }

    public Transaction updateTransaction(Transaction tx, boolean allowBudgetOverride)
            throws InvalidTransactionException, BudgetExceededException, DatabaseOperationException {
        User student = sessionManager.requireRole(UserRole.STUDENT);
        if (tx.getId() == null || tx.getId() <= 0L) {
            throw new InvalidTransactionException("id", "Transaction ID is required for update.");
        }

        Transaction existing = transactionRepository.findById(tx.getId())
                .orElseThrow(() -> new InvalidTransactionException("id", "Transaction not found."));
        sessionManager.requireOwnership(existing.getUserId());

        if (tx.getUpdatedAt() == null || !tx.getUpdatedAt().equals(existing.getUpdatedAt())) {
            throw new InvalidTransactionException("id", "Transaction changed. Reload before editing.");
        }
        tx.setUserId(student.getId());
        tx.validate();

        if (!allowBudgetOverride) {
            budgetService.checkBudgetImpact(tx, tx.getId());
        }

        boolean updated = transactionRepository.update(tx);
        if (!updated) {
            throw new DatabaseOperationException("Could not update transaction " + tx.getId());
        }
        notifyMutated(student.getId(), YearMonth.from(tx.getTxDate()));
        return tx;
    }

    public boolean softDelete(long txId) throws DatabaseOperationException {
        User student = sessionManager.requireRole(UserRole.STUDENT);
        Optional<Transaction> maybeTx = transactionRepository.findById(txId);
        if (maybeTx.isEmpty()) {
            return false;
        }
        Transaction target = maybeTx.get();
        sessionManager.requireOwnership(target.getUserId());

        boolean deleted = transactionRepository.deleteById(txId);
        if (deleted) {
            synchronized (undoStack) {
                undoStack.push(target);
                while (undoStack.size() > MAX_UNDO_STACK_SIZE) {
                    undoStack.removeLast();
                }
            }
            notifyMutated(student.getId(), YearMonth.from(target.getTxDate()));
        }
        return deleted;
    }

    public OperationResult<Transaction> undoLastDelete() throws DatabaseOperationException {
        User student = sessionManager.requireRole(UserRole.STUDENT);
        Transaction last;
        synchronized (undoStack) {
            if (undoStack.isEmpty()) {
                return OperationResult.fail("Nothing to undo.");
            }
            last = undoStack.pop();
        }
        if (last.getUserId() != student.getId()) {
            return OperationResult.fail("No deleted transaction available for this account.");
        }
        boolean restored = transactionRepository.restoreById(last.getId(), student.getId());
        if (!restored) {
            return OperationResult.fail("Transaction could not be restored.");
        }
        last.setDeletedAt(null);
        notifyMutated(student.getId(), YearMonth.from(last.getTxDate()));
        return OperationResult.ok(last, "Restored \"" + last.getNote() + "\".");
    }

    public int getUndoStackSize() {
        synchronized (undoStack) {
            return undoStack.size();
        }
    }

    public void clearUndoStack() {
        synchronized (undoStack) {
            undoStack.clear();
        }
    }

    public List<Transaction> filterTransactions(TransactionFilter filter) throws DatabaseOperationException {
        User student = sessionManager.requireRole(UserRole.STUDENT);
        TransactionFilter f = filter != null ? filter : TransactionFilter.all();
        return transactionRepository.findFiltered(
                student.getId(),
                f.category(),
                f.paymentMode(),
                f.fromDate(),
                f.toDate(),
                f.keyword(),
                f.cursorId(),
                f.limit()
        );
    }

    public List<Transaction> getMonthTransactions(YearMonth month) throws DatabaseOperationException {
        User student = sessionManager.requireRole(UserRole.STUDENT);
        return transactionRepository.findByUserAndMonth(student.getId(), month);
    }

    private void notifyMutated(long userId, YearMonth month) {
        Consumer<Pair<Long, YearMonth>> listener = this.onLedgerMutated;
        if (listener != null) {
            listener.accept(Pair.of(userId, month));
        }
    }
}
