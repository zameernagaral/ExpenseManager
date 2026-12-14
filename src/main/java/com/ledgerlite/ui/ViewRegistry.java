package com.ledgerlite.ui;

import com.ledgerlite.exception.DatabaseOperationException;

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

        router.registerView(SceneRouter.Route.ADMIN_USERS, () -> new AdminUsersView(ctx));
        router.registerView(SceneRouter.Route.ADMIN_SETTINGS, () -> new AdminSettingsView(ctx));
        router.registerView(SceneRouter.Route.ADMIN_AUDIT, () -> new AdminAuditView(ctx));
        router.registerView(SceneRouter.Route.ADMIN_DATABASE, () -> new AdminDatabaseView(ctx));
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
}
