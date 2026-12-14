package com.ledgerlite.ui;

import com.ledgerlite.enums.ExpenseCategory;
import com.ledgerlite.enums.PaymentMode;
import com.ledgerlite.exception.BudgetExceededException;
import com.ledgerlite.exception.InvalidTransactionException;
import com.ledgerlite.model.Expense;
import com.ledgerlite.model.Income;
import com.ledgerlite.model.Transaction;
import com.ledgerlite.service.LedgerService;
import com.ledgerlite.service.OperationResult;
import com.ledgerlite.ui.components.SignatureButton;
import com.ledgerlite.ui.components.SignatureEmptyState;
import com.ledgerlite.ui.components.SignatureInput;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.util.StringConverter;

import java.io.File;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Transactions: add form, filters, table with delete + undo, and CSV import/export on worker threads. */
public class TransactionsView extends VBox {

    private static final String DRAFT_AMOUNT = "tx.amount";
    private static final String DRAFT_NOTE = "tx.note";

    private final UiContext ctx;
    private final LedgerService ledger;

    private final ComboBox<String> typeBox = new ComboBox<>(FXCollections.observableArrayList("Expense", "Income"));
    private final SignatureInput amount = SignatureInput.text("Amount", "0.00");
    private final ComboBox<ExpenseCategory> categoryBox = new ComboBox<>();
    private final ComboBox<PaymentMode> modeBox = new ComboBox<>(FXCollections.observableArrayList(PaymentMode.values()));
    private final DatePicker datePicker = new DatePicker(LocalDate.now());
    private final SignatureInput note = SignatureInput.text("Note", "What was it for?");
    private final SignatureButton addBtn = SignatureButton.primary("Add transaction");
    private final Label formStatus = new Label();

    private final ComboBox<ExpenseCategory> filterCategory = new ComboBox<>();
    private final TextField filterKeyword = new TextField();
    private final TableView<Transaction> table = new TableView<>();
    private final Label countLabel = new Label();
    private final Label actionStatus = new Label();
    private final SignatureButton undoBtn = SignatureButton.outline("Undo delete");
    private final SignatureButton exportBtn = SignatureButton.outline("Export CSV");
    private final SignatureButton importBtn = SignatureButton.outline("Import CSV");

    private boolean saving = false;

    public TransactionsView(UiContext ctx) {
        super(24);
        this.ctx = ctx;
        this.ledger = ctx.services().getLedgerService();
        setId("view-transactions");
        setPadding(new Insets(32, 0, 48, 0));

        Label h1 = new Label("All transactions");
        h1.setId("page-h1");
        h1.getStyleClass().add("type-h1");
        getChildren().addAll(h1, buildForm(), buildToolbar(), buildTable());
        refresh();
    }

    private VBox buildForm() {
        typeBox.setValue("Expense");
        typeBox.setAccessibleText("Transaction type");
        typeBox.valueProperty().addListener((o, a, b) -> {
            boolean income = "Income".equals(b);
            categoryBox.setDisable(income);
            if (income) {
                categoryBox.setValue(ExpenseCategory.ALLOWANCE);
            } else if (categoryBox.getValue() == ExpenseCategory.ALLOWANCE) {
                categoryBox.setValue(ExpenseCategory.FOOD);
            }
        });

        categoryBox.setItems(FXCollections.observableArrayList(ExpenseCategory.values()));
        categoryBox.setConverter(new StringConverter<>() {
            @Override
            public String toString(ExpenseCategory c) {
                return c == null ? "" : c.getDisplayName();
            }

            @Override
            public ExpenseCategory fromString(String s) {
                return null;
            }
        });
        categoryBox.setValue(ExpenseCategory.FOOD);
        categoryBox.setAccessibleText("Category");

        modeBox.setConverter(new StringConverter<>() {
            @Override
            public String toString(PaymentMode m) {
                return m == null ? "" : m.getDisplayName();
            }

            @Override
            public PaymentMode fromString(String s) {
                return null;
            }
        });
        modeBox.setValue(PaymentMode.UPI);
        modeBox.setAccessibleText("Payment mode");
        datePicker.setAccessibleText("Transaction date");
        datePicker.setEditable(false);

        for (var c : List.of(typeBox, categoryBox, modeBox, datePicker)) {
            c.setMinHeight(36);
        }

        amount.setValue(ctx.drafts().getOrDefault(DRAFT_AMOUNT, ""));
        note.setValue(ctx.drafts().getOrDefault(DRAFT_NOTE, ""));
        amount.getControl().textProperty().addListener((o, a, b) -> ctx.drafts().put(DRAFT_AMOUNT, b));
        note.getControl().textProperty().addListener((o, a, b) -> ctx.drafts().put(DRAFT_NOTE, b));

        FlowPane fields = new FlowPane(16, 12,
                labeled("Type", typeBox), amount, labeled("Category", categoryBox),
                labeled("Payment", modeBox), labeled("Date", datePicker), note);
        fields.setPrefWrapLength(1000);
        amount.setPrefWidth(120);
        note.setPrefWidth(200);

        formStatus.getStyleClass().add("type-small");
        formStatus.setWrapText(true);
        formStatus.setVisible(false);
        formStatus.setManaged(false);
        formStatus.setId("tx-form-status");

        addBtn.setOnAction(e -> submit());
        HBox actions = new HBox(16, addBtn, formStatus);
        actions.setAlignment(Pos.CENTER_LEFT);

        VBox box = new VBox(16, fields, actions);
        box.getStyleClass().add("sig-card");
        return box;
    }

    private VBox labeled(String label, javafx.scene.Node control) {
        Label l = new Label(label);
        l.getStyleClass().add("sig-input-label");
        return new VBox(6, l, control);
    }

    private void showStatus(Label target, String text, boolean error) {
        target.setText(text);
        target.getStyleClass().removeAll("sig-input-error", "type-small");
        target.getStyleClass().add(error ? "sig-input-error" : "type-small");
        target.setVisible(text != null && !text.isBlank());
        target.setManaged(text != null && !text.isBlank());
    }

    private void submit() {
        if (saving) {
            return;
        }
        amount.clearError();
        showStatus(formStatus, "", false);

        long paise = UiContext.parseRupeesToPaise(amount.getValue());
        if (paise <= 0) {
            amount.setError("Enter an amount above zero, like 250 or 250.50.");
            return;
        }
        LocalDate date = datePicker.getValue() == null ? LocalDate.now() : datePicker.getValue();
        String noteText = note.getValue().trim();
        long userId = ctx.services().getSessionManager().getCurrentUser().map(u -> u.getId()).orElse(0L);

        Transaction tx = "Income".equals(typeBox.getValue())
                ? new Income(userId, modeBox.getValue(), paise, noteText, date)
                : new Expense(userId, categoryBox.getValue(), modeBox.getValue(), paise, noteText, date);

        saving = true;
        addBtn.setDisable(true);
        addBtn.setText("Saving…");
        try {
            try {
                ledger.addTransaction(tx, false);
                onSaved();
            } catch (BudgetExceededException ex) {
                boolean proceed = Dialogs.confirm(ctx, "Over budget",
                        ex.getMessage() + " Add it anyway?", "Add anyway", true);
                if (proceed) {
                    ledger.addTransaction(tx, true);
                    onSaved();
                } else {
                    showStatus(formStatus, "Not added.", false);
                }
            }
        } catch (InvalidTransactionException ex) {
            showStatus(formStatus, ex.getMessage(), true);
        } catch (Exception ex) {
            showStatus(formStatus, ctx.handleFailure(ex), true);
        } finally {
            saving = false;
            addBtn.setDisable(false);
            addBtn.setText("Add transaction");
        }
    }

    private void onSaved() {
        ctx.drafts().remove(DRAFT_AMOUNT);
        ctx.drafts().remove(DRAFT_NOTE);
        amount.setValue("");
        note.setValue("");
        showStatus(formStatus, "Saved.", false);
        refresh();
    }

    private VBox buildToolbar() {
        filterCategory.setItems(FXCollections.observableArrayList(ExpenseCategory.values()));
        filterCategory.setPromptText("All categories");
        filterCategory.setMinHeight(36);
        filterCategory.setAccessibleText("Filter by category");
        filterCategory.setConverter(new StringConverter<>() {
            @Override
            public String toString(ExpenseCategory c) {
                return c == null ? "All categories" : c.getDisplayName();
            }

            @Override
            public ExpenseCategory fromString(String s) {
                return null;
            }
        });
        filterCategory.valueProperty().addListener((o, a, b) -> refresh());

        filterKeyword.setPromptText("Search notes");
        filterKeyword.getStyleClass().add("sig-input-field");
        filterKeyword.setAccessibleText("Search notes");
        filterKeyword.setPrefWidth(220);
        filterKeyword.textProperty().addListener((o, a, b) -> refresh());

        SignatureButton clear = SignatureButton.text("Clear filters");
        clear.setOnAction(e -> {
            filterCategory.setValue(null);
            filterKeyword.clear();
        });

        countLabel.getStyleClass().add("type-small");
        actionStatus.getStyleClass().add("type-small");
        actionStatus.setWrapText(true);

        undoBtn.setOnAction(e -> undo());
        exportBtn.setOnAction(e -> exportCsv());
        importBtn.setOnAction(e -> importCsv());

        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);
        HBox row = new HBox(12, filterCategory, filterKeyword, clear, sp, undoBtn, importBtn, exportBtn);
        row.setAlignment(Pos.CENTER_LEFT);

        HBox statusRow = new HBox(16, countLabel, actionStatus);
        statusRow.setAlignment(Pos.CENTER_LEFT);
        return new VBox(8, row, statusRow);
    }

    @SuppressWarnings("unchecked")
    private VBox buildTable() {
        table.setFixedCellSize(40);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setPlaceholder(new SignatureEmptyState("Nothing matches",
                "Add a transaction above, or clear the filters.", null, null));
        table.setId("transactions-table");

        TableColumn<Transaction, String> dateCol = new TableColumn<>("Date");
        dateCol.setCellValueFactory(c -> new javafx.beans.property.SimpleStringProperty(c.getValue().getTxDate().toString()));
        dateCol.setPrefWidth(110);
        dateCol.setSortable(false);

        TableColumn<Transaction, String> noteCol = new TableColumn<>("Note");
        noteCol.setCellValueFactory(c -> new javafx.beans.property.SimpleStringProperty(
                c.getValue().getNote() == null ? "" : c.getValue().getNote()));
        noteCol.setPrefWidth(300);
        noteCol.setSortable(false);

        TableColumn<Transaction, String> catCol = new TableColumn<>("Category");
        catCol.setCellValueFactory(c -> new javafx.beans.property.SimpleStringProperty(
                c.getValue().getCategory().getDisplayName()));
        catCol.setPrefWidth(170);
        catCol.setSortable(false);

        TableColumn<Transaction, String> modeCol = new TableColumn<>("Payment");
        modeCol.setCellValueFactory(c -> new javafx.beans.property.SimpleStringProperty(
                c.getValue().getPaymentMode() == null ? "" : c.getValue().getPaymentMode().getDisplayName()));
        modeCol.setPrefWidth(120);
        modeCol.setSortable(false);

        TableColumn<Transaction, String> amtCol = new TableColumn<>("Amount");
        amtCol.getStyleClass().add("amount-col");
        amtCol.setCellValueFactory(c -> new javafx.beans.property.SimpleStringProperty(
                ctx.money(c.getValue().signedAmountPaise())));
        amtCol.setPrefWidth(140);
        amtCol.setSortable(false);
        amtCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty ? null : item);
                setStyle("-fx-alignment: CENTER-RIGHT; -fx-font-family: \"IBM Plex Mono\";");
            }
        });

        TableColumn<Transaction, Void> delCol = new TableColumn<>("");
        delCol.setPrefWidth(90);
        delCol.setSortable(false);
        delCol.setCellFactory(col -> new TableCell<>() {
            private final SignatureButton del = SignatureButton.text("Delete");

            {
                del.setMinHeight(28);
                setAlignment(Pos.CENTER_RIGHT);
                del.setOnAction(e -> {
                    Transaction tx = getTableView().getItems().get(getIndex());
                    delete(tx);
                });
            }

            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                setGraphic(empty ? null : del);
            }
        });

        table.getColumns().addAll(dateCol, noteCol, catCol, modeCol, amtCol, delCol);
        VBox box = new VBox(table);
        return box;
    }

    private void refresh() {
        try {
            LedgerService.TransactionFilter f = new LedgerService.TransactionFilter(
                    filterCategory.getValue(), null, null, null,
                    filterKeyword.getText() == null || filterKeyword.getText().isBlank() ? null : filterKeyword.getText().trim(),
                    null, 200);
            List<Transaction> rows = ledger.filterTransactions(f);
            table.setItems(FXCollections.observableArrayList(rows));
            int visibleRows = Math.max(3, Math.min(rows.size(), 12));
            double h = visibleRows * 40 + 42;
            table.setMinHeight(h);
            table.setPrefHeight(h);
            table.setMaxHeight(h);
            countLabel.setText(rows.size() + (rows.size() == 1 ? " transaction" : " transactions"));
            undoBtn.setDisable(ledger.getUndoStackSize() == 0);
        } catch (Exception e) {
            showStatus(actionStatus, ctx.handleFailure(e), true);
        }
    }

    private void delete(Transaction tx) {
        try {
            if (ledger.softDelete(tx.getId())) {
                showStatus(actionStatus, "Deleted \"" + (tx.getNote() == null ? "" : tx.getNote()) + "\". You can undo it.", false);
            }
            refresh();
        } catch (Exception e) {
            showStatus(actionStatus, ctx.handleFailure(e), true);
        }
    }

    private void undo() {
        try {
            OperationResult<Transaction> r = ledger.undoLastDelete();
            showStatus(actionStatus, r.getMessage(), !r.isSuccess());
            refresh();
        } catch (Exception e) {
            showStatus(actionStatus, ctx.handleFailure(e), true);
        }
    }

    private void exportCsv() {
        FileChooser fc = new FileChooser();
        fc.setTitle("Export transactions");
        fc.setInitialFileName("ledgerlite-transactions.csv");
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("CSV files", "*.csv"));
        File file = fc.showSaveDialog(getScene() == null ? null : getScene().getWindow());
        if (file == null) {
            return;
        }
        List<Transaction> rows = new ArrayList<>(table.getItems());
        setCsvBusy(true, "Exporting…", exportBtn, "Export CSV");
        ctx.services().getBackgroundTaskManager().exportCsvAsync(
                Path.of(file.getAbsolutePath()), rows,
                count -> Platform.runLater(() -> {
                    setCsvBusy(false, null, exportBtn, "Export CSV");
                    showStatus(actionStatus, "Exported " + count + " rows to " + file.getName() + ".", false);
                }),
                err -> Platform.runLater(() -> {
                    setCsvBusy(false, null, exportBtn, "Export CSV");
                    showStatus(actionStatus, "Export failed: " + err.getMessage(), true);
                }));
    }

    private void importCsv() {
        FileChooser fc = new FileChooser();
        fc.setTitle("Import transactions");
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("CSV files", "*.csv"));
        File file = fc.showOpenDialog(getScene() == null ? null : getScene().getWindow());
        if (file == null) {
            return;
        }
        long userId = ctx.services().getSessionManager().getCurrentUser().map(u -> u.getId()).orElse(0L);
        setCsvBusy(true, "Importing…", importBtn, "Import CSV");
        ctx.services().getBackgroundTaskManager().importCsvAsync(
                Path.of(file.getAbsolutePath()), userId,
                imported -> Platform.runLater(() -> {
                    setCsvBusy(false, null, importBtn, "Import CSV");
                    showStatus(actionStatus, "Imported " + imported.size() + " rows from " + file.getName() + ".", false);
                    refresh();
                }),
                err -> Platform.runLater(() -> {
                    setCsvBusy(false, null, importBtn, "Import CSV");
                    showStatus(actionStatus, "Import failed, nothing was saved: " + err.getMessage(), true);
                }));
    }

    private void setCsvBusy(boolean busy, String busyText, SignatureButton which, String idleText) {
        ctx.shell().setBusy(busy);
        exportBtn.setDisable(busy);
        importBtn.setDisable(busy);
        which.setText(busy ? busyText : idleText);
    }
}
