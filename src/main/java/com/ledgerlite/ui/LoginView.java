package com.ledgerlite.ui;

import com.ledgerlite.exception.AuthenticationException;
import com.ledgerlite.service.AuthService;
import com.ledgerlite.ui.components.SignatureButton;
import com.ledgerlite.ui.components.SignatureInput;
import com.ledgerlite.ui.components.SignatureTabs;
import javafx.geometry.Pos;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

import java.util.List;

/**
 * Sign in / create account. Headline and subcopy come from app_settings (editable by admin).
 * Draft text stays in the fields if the user switches mode or the window loses focus.
 */
public class LoginView extends VBox {

    private final UiContext ctx;
    private final SignatureTabs modeTabs;
    private final SignatureInput username = SignatureInput.text("Username", "e.g. aarav");
    private final SignatureInput fullName = SignatureInput.text("Full name", "As you want it shown");
    private final SignatureInput password = SignatureInput.password("Password", "At least 8 characters");
    private final SignatureInput allowance = SignatureInput.text("Monthly allowance (optional)", "e.g. 12000");
    private final CheckBox consent = new CheckBox();
    private final Label consentError = new Label();
    private final Label formError = new Label();
    private final SignatureButton submit = SignatureButton.primary("Sign In");
    private boolean registerMode = false;
    private boolean submitting = false;

    public LoginView(UiContext ctx) {
        super(24);
        this.ctx = ctx;
        setId("view-login");
        setAlignment(Pos.TOP_CENTER);

        String headlineText = ctx.services().getSiteContentService()
                .getSetting("login_headline", "Track every rupee before the month runs out.");
        String subcopyText = ctx.services().getSiteContentService()
                .getSetting("login_subcopy", "");

        Label h1 = new Label(headlineText);
        h1.setId("page-h1");
        h1.getStyleClass().add("type-h1");
        h1.setWrapText(true);
        h1.setMaxWidth(560);

        Label lead = new Label(subcopyText);
        lead.getStyleClass().add("type-lead");
        lead.setWrapText(true);
        lead.setMaxWidth(560);

        VBox intro = new VBox(12, h1, lead);
        intro.setAlignment(Pos.CENTER_LEFT);
        intro.setMaxWidth(560);

        modeTabs = new SignatureTabs(
                List.of(new SignatureTabs.TabItem("login", "Sign in"),
                        new SignatureTabs.TabItem("register", "Create account")),
                "login",
                key -> setMode("register".equals(key))
        );

        consent.setText("I understand my ledger is stored only on this computer, and I accept the Privacy Policy.");
        consent.setWrapText(true);
        consent.setSelected(false);
        consent.setId("consent-checkbox");
        consent.setAccessibleText("Accept local storage and privacy policy");
        consent.setMaxWidth(400);

        consentError.getStyleClass().add("sig-input-error");
        consentError.setVisible(false);
        consentError.setManaged(false);

        formError.getStyleClass().add("sig-input-error");
        formError.setWrapText(true);
        formError.setMaxWidth(400);
        formError.setVisible(false);
        formError.setManaged(false);
        formError.setId("login-form-error");

        username.getControl().setId("login-username");
        password.getControl().setId("login-password");
        submit.setMaxWidth(Double.MAX_VALUE);
        submit.setDefaultButton(true);
        submit.setOnAction(e -> onSubmit());

        VBox form = new VBox(16, modeTabs, username, fullName, password, allowance, consent, consentError, formError, submit);
        form.setMaxWidth(400);
        form.setPrefWidth(400);

        if (!ctx.config().isProduction()) {
            Label demoHint = new Label("Demo accounts (development builds only)");
            demoHint.getStyleClass().add("type-caption");
            SignatureButton demoStudent = SignatureButton.outline("Demo Student");
            demoStudent.setOnAction(e -> {
                setTabQuiet("login");
                username.setValue("aarav");
                password.setValue("student123");
                password.getControl().requestFocus();
            });
            SignatureButton demoAdmin = SignatureButton.outline("Demo Admin");
            demoAdmin.setOnAction(e -> {
                setTabQuiet("login");
                username.setValue("admin");
                password.setValue("admin123");
                password.getControl().requestFocus();
            });
            HBox demos = new HBox(8, demoStudent, demoAdmin);
            form.getChildren().addAll(demoHint, demos);
        }

        VBox column = new VBox(32, intro, form);
        column.setAlignment(Pos.TOP_LEFT);
        column.setMaxWidth(560);
        column.setPadding(new javafx.geometry.Insets(48, 0, 48, 0));
        getChildren().add(column);

        // Restore any draft typed before an interruption (not passwords)
        username.setValue(ctx.drafts().getOrDefault("login.username", ""));
        username.getControl().textProperty().addListener((o, a, b) -> ctx.drafts().put("login.username", b));

        setMode(false);
    }

    private void setTabQuiet(String key) {
        registerMode = "register".equals(key);
        modeTabs.select(key);
    }

    private void setMode(boolean register) {
        this.registerMode = register;
        fullName.setVisible(register);
        fullName.setManaged(register);
        allowance.setVisible(register);
        allowance.setManaged(register);
        consent.setVisible(register);
        consent.setManaged(register);
        submit.setText(register ? "Create Account" : "Sign In");
        clearErrors();
    }

    private void clearErrors() {
        username.clearError();
        fullName.clearError();
        password.clearError();
        allowance.clearError();
        consentError.setVisible(false);
        consentError.setManaged(false);
        formError.setVisible(false);
        formError.setManaged(false);
    }

    private void showFormError(String message) {
        formError.setText(message);
        formError.setVisible(true);
        formError.setManaged(true);
    }

    private void onSubmit() {
        if (submitting) {
            return;
        }
        clearErrors();
        boolean valid = true;
        if (username.getValue().isBlank()) {
            username.setError("Enter your username.");
            valid = false;
        }
        if (password.getValue().isEmpty()) {
            password.setError("Enter your password.");
            valid = false;
        }
        long allowancePaise = 0L;
        if (registerMode) {
            if (fullName.getValue().trim().length() < 2) {
                fullName.setError("Enter your full name.");
                valid = false;
            }
            if (!allowance.getValue().isBlank()) {
                allowancePaise = UiContext.parseRupeesToPaise(allowance.getValue());
                if (allowancePaise < 0) {
                    allowance.setError("Use digits only, like 12000 or 12000.50.");
                    valid = false;
                }
            }
            if (!consent.isSelected()) {
                consentError.setText("Tick the box to create an account.");
                consentError.setVisible(true);
                consentError.setManaged(true);
                valid = false;
            }
        }
        if (!valid) {
            return;
        }

        submitting = true;
        submit.setDisable(true);
        String originalText = submit.getText();
        submit.setText(registerMode ? "Creating…" : "Signing in…");
        try {
            AuthService auth = ctx.services().getAuthService();
            if (registerMode) {
                auth.registerStudent(username.getValue(), fullName.getValue(), password.getValue(), allowancePaise, true);
            }
            AuthService.AuthResult result = auth.login(username.getValue(), password.getValue());
            ctx.drafts().clear();
            ctx.router().dispatchAfterLogin(result.user().getRole(), result.user().getUsername());
        } catch (AuthenticationException e) {
            showFormError(e.getMessage());
        } catch (Exception e) {
            showFormError(ctx.handleFailure(e));
        } finally {
            submitting = false;
            submit.setDisable(false);
            submit.setText(originalText);
            password.setValue("");
        }
    }
}
