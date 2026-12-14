package com.ledgerlite.ui;

import com.ledgerlite.model.LegalDocument;
import com.ledgerlite.ui.components.SignatureButton;
import com.ledgerlite.ui.components.SignatureCard;
import com.ledgerlite.ui.components.SignatureInput;
import com.ledgerlite.ui.components.SignatureTabs;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Admin: DB-backed app settings (brand, copy, threshold, accent) and legal document editor. */
public class AdminSettingsView extends VBox {

    private static final Map<String, String> FIELDS = new LinkedHashMap<>();

    static {
        FIELDS.put("app_title", "App name (top bar)");
        FIELDS.put("app_subtitle", "Subtitle");
        FIELDS.put("institution_label", "Institution label");
        FIELDS.put("currency_symbol", "Currency symbol");
        FIELDS.put("warning_threshold_pct", "Budget warning threshold (%)");
        FIELDS.put("accent_color", "Accent colour (#RRGGBB, blank for default)");
        FIELDS.put("login_headline", "Sign-in headline");
        FIELDS.put("login_subcopy", "Sign-in sub-copy");
        FIELDS.put("footer_contact", "Footer line");
    }

    private final UiContext ctx;
    private final Map<String, SignatureInput> inputs = new LinkedHashMap<>();
    private final Label settingsStatus = AdminUi.status("admin-settings-status");
    private final Label legalStatus = AdminUi.status("admin-legal-status");
    private final VBox legalEditor = new VBox(12);
    private String legalSlug;

    public AdminSettingsView(UiContext ctx) {
        super(0);
        this.ctx = ctx;
        VBox page = AdminUi.page("view-admin-settings", "App settings",
                "Changes save to the database and show up in the top bar and sign-in screen straight away.");

        VBox form = new VBox(16);
        try {
            Map<String, String> current = ctx.services().getAdminService().getSettings();
            for (Map.Entry<String, String> f : FIELDS.entrySet()) {
                SignatureInput in = SignatureInput.text(f.getValue(), "");
                in.getControl().setId("setting-" + f.getKey());
                in.setValue(current.getOrDefault(f.getKey(), ""));
                inputs.put(f.getKey(), in);
                form.getChildren().add(in);
            }
        } catch (Exception e) {
            AdminUi.say(settingsStatus, ctx.handleFailure(e), true);
        }
        SignatureButton save = SignatureButton.outline("Save settings");
        save.setId("save-settings-button");
        save.setOnAction(e -> saveSettings());
        form.getChildren().addAll(save, settingsStatus);
        form.setMaxWidth(640);

        page.getChildren().addAll(new SignatureCard(16, AdminUi.heading("Brand and copy"), form),
                AdminUi.heading("Legal documents"), legalEditor, legalStatus);
        getChildren().add(page);
        buildLegal();
    }

    private void saveSettings() {
        try {
            Map<String, String> current = ctx.services().getAdminService().getSettings();
            for (SignatureInput in : inputs.values()) {
                in.clearError();
            }
            String accent = inputs.get("accent_color").getValue().trim();
            if (!accent.isEmpty() && !accent.matches("^#[0-9A-Fa-f]{6}$")) {
                inputs.get("accent_color").setError("Use a six-digit hex colour like #1A1A1A.");
                return;
            }
            List<String> changed = new ArrayList<>();
            for (Map.Entry<String, SignatureInput> en : inputs.entrySet()) {
                String v = en.getValue().getValue().trim();
                if (v.equals(current.getOrDefault(en.getKey(), ""))) {
                    continue;
                }
                if (v.isEmpty() && !"accent_color".equals(en.getKey())) {
                    en.getValue().setError("This can't be empty.");
                    return;
                }
                try {
                    ctx.services().getAdminService().updateSetting(en.getKey(), v);
                } catch (NumberFormatException nfe) {
                    en.getValue().setError("Enter a whole number.");
                    return;
                } catch (IllegalArgumentException iae) {
                    en.getValue().setError(iae.getMessage());
                    return;
                }
                changed.add(en.getKey());
            }
            var content = ctx.services().getSiteContentService();
            ctx.shell().setWordmarkText(content.getSetting("app_title", "LEDGERLITE"));
            ctx.shell().setFooterContact(content.getSetting("footer_contact", ""));
            ctx.shell().applyAccentOverride(content.getSetting("accent_color", ""));
            AdminUi.say(settingsStatus, changed.isEmpty() ? "Nothing to save." : "Saved " + changed.size() + " setting(s).", false);
        } catch (Exception e) {
            AdminUi.say(settingsStatus, ctx.handleFailure(e), true);
        }
    }

    private void buildLegal() {
        legalEditor.getChildren().clear();
        try {
            List<LegalDocument> docs = ctx.services().getAdminService().listLegalDocuments();
            if (docs.isEmpty()) {
                return;
            }
            if (legalSlug == null) {
                legalSlug = docs.get(0).slug();
            }
            List<SignatureTabs.TabItem> tabs = docs.stream()
                    .map(d -> new SignatureTabs.TabItem(d.slug(), d.title())).toList();
            SignatureTabs strip = new SignatureTabs(tabs, legalSlug, key -> {
                legalSlug = key;
                buildLegal();
            });
            LegalDocument doc = docs.stream().filter(d -> d.slug().equals(legalSlug)).findFirst().orElse(docs.get(0));
            SignatureInput title = SignatureInput.text("Title", "");
            title.getControl().setId("legal-title");
            title.setValue(doc.title());
            TextArea body = new TextArea(doc.bodyMarkdown());
            body.setId("legal-body");
            body.setWrapText(true);
            body.setPrefRowCount(12);
            body.getStyleClass().add("sig-input-field");
            body.setAccessibleText("Document body");
            SignatureButton saveDoc = SignatureButton.outline("Save document");
            saveDoc.setId("save-legal-button");
            saveDoc.setOnAction(e -> {
                title.clearError();
                if (title.getValue().isBlank() || body.getText().isBlank()) {
                    title.setError("Title and body can't be empty.");
                    return;
                }
                try {
                    ctx.services().getAdminService().updateLegalDocument(doc.slug(), title.getValue().trim(), body.getText());
                    AdminUi.say(legalStatus, "Saved '" + doc.slug() + "'.", false);
                    buildLegal();
                } catch (Exception ex) {
                    AdminUi.say(legalStatus, ctx.handleFailure(ex), true);
                }
            });
            legalEditor.getChildren().addAll(strip, new SignatureCard(12, title, body, saveDoc));
        } catch (Exception e) {
            AdminUi.say(legalStatus, ctx.handleFailure(e), true);
        }
    }
}
