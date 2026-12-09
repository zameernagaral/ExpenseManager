package com.ledgerlite.ui;

import com.ledgerlite.exception.DatabaseOperationException;
import com.ledgerlite.ui.components.SignatureCard;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;

/** Registers every route's view factory and wires shell callbacks (sign-out, footer dialogs, DB-backed brand). */
public final class ViewRegistry {

    private ViewRegistry() {
    }

    public static void install(UiContext ctx) {
        AppShell shell = ctx.shell();
        SceneRouter router = ctx.router();
        var services = ctx.services();

        var content = services.getSiteContentService();
        shell.setWordmarkText(content.getSetting("app_title", "LEDGERLITE"));
        shell.setFooterContact(content.getSetting("footer_contact", ""));
        shell.applyAccentOverride(content.getSetting("accent_color", ""));
        shell.setOnFooterLink(slug -> Dialogs.showLegal(ctx, slug));
        shell.setOnSignOut(() -> signOut(ctx));

        router.registerView(SceneRouter.Route.DEV_KIT, () -> new DevKitView(ctx.config().isReduceMotion()));
        router.registerView(SceneRouter.Route.LOGIN, () -> new LoginView(ctx));
        router.registerView(SceneRouter.Route.STUDENT_OVERVIEW, () -> new OverviewView(ctx));
        router.registerView(SceneRouter.Route.STUDENT_TRANSACTIONS, () -> new TransactionsView(ctx));
        router.registerView(SceneRouter.Route.STUDENT_BUDGETS, () -> new BudgetsView(ctx));
        router.registerView(SceneRouter.Route.STUDENT_ANALYTICS, () -> new AnalyticsView(ctx));

        // Admin screens are built in Step 6 (/admin); until then each route shows an honest stub.
        router.registerView(SceneRouter.Route.ADMIN_USERS, () -> stub("view-admin-users", "Users"));
        router.registerView(SceneRouter.Route.ADMIN_SETTINGS, () -> stub("view-admin-settings", "App settings"));
        router.registerView(SceneRouter.Route.ADMIN_AUDIT, () -> stub("view-admin-audit", "Audit logs"));
        router.registerView(SceneRouter.Route.ADMIN_DATABASE, () -> stub("view-admin-database", "Database"));
    }

    public static void signOut(UiContext ctx) {
        var services = ctx.services();
        try {
            services.getAuthService().logout();
        } catch (DatabaseOperationException ignored) {
            // the in-memory session is cleared below regardless
        }
        services.getSessionManager().clear();
        services.getLedgerService().clearUndoStack();
        ctx.drafts().clear();
        ctx.router().signOut();
    }

    private static VBox stub(String id, String title) {
        Label h1 = new Label(title);
        h1.setId("page-h1");
        h1.getStyleClass().add("type-h1");
        Label lead = new Label("This admin screen is built in the next step.");
        lead.getStyleClass().add("type-lead");
        VBox box = new VBox(16, new SignatureCard(h1, lead));
        box.setId(id);
        return box;
    }
}
