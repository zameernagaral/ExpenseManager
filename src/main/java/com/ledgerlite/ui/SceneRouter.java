package com.ledgerlite.ui;

import com.ledgerlite.config.AppConfig;
import com.ledgerlite.enums.UserRole;
import com.ledgerlite.ui.components.ErrorBoundaryView;
import javafx.scene.Node;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Strict role-isolated desktop router.
 * Guarantees zero cross-role bleed:
 *  - STUDENT can ONLY access STUDENT_* routes (never ADMIN_*).
 *  - ADMIN can ONLY access ADMIN_* routes (never STUDENT_*).
 *  - DEV_KIT is strictly disabled in production (renders 404 boundary).
 */
public class SceneRouter {

    public enum Route {
        LOGIN("/", UserRole.VISITOR, false),
        DEV_KIT("/dev/kit", UserRole.VISITOR, true),

        STUDENT_OVERVIEW("/student/overview", UserRole.STUDENT, false),
        STUDENT_TRANSACTIONS("/student/transactions", UserRole.STUDENT, false),
        STUDENT_BUDGETS("/student/budgets", UserRole.STUDENT, false),
        STUDENT_ANALYTICS("/student/analytics", UserRole.STUDENT, false),

        ADMIN_USERS("/admin/users", UserRole.ADMIN, false),
        ADMIN_SETTINGS("/admin/settings", UserRole.ADMIN, false),
        ADMIN_AUDIT("/admin/audit", UserRole.ADMIN, false),
        ADMIN_DATABASE("/admin/database", UserRole.ADMIN, false);

        private final String path;
        private final UserRole requiredRole;
        private final boolean devOnly;

        Route(String path, UserRole requiredRole, boolean devOnly) {
            this.path = path;
            this.requiredRole = requiredRole;
            this.devOnly = devOnly;
        }

        public String getPath() {
            return path;
        }

        public UserRole getRequiredRole() {
            return requiredRole;
        }

        public boolean isDevOnly() {
            return devOnly;
        }
    }

    public static final List<AppShell.NavItem> STUDENT_TABS = List.of(
            new AppShell.NavItem(Route.STUDENT_OVERVIEW.name(), "Overview"),
            new AppShell.NavItem(Route.STUDENT_TRANSACTIONS.name(), "Transactions"),
            new AppShell.NavItem(Route.STUDENT_BUDGETS.name(), "Budgets"),
            new AppShell.NavItem(Route.STUDENT_ANALYTICS.name(), "Analytics")
    );

    public static final List<AppShell.NavItem> ADMIN_TABS = List.of(
            new AppShell.NavItem(Route.ADMIN_USERS.name(), "Users"),
            new AppShell.NavItem(Route.ADMIN_SETTINGS.name(), "App Settings"),
            new AppShell.NavItem(Route.ADMIN_AUDIT.name(), "Audit Logs"),
            new AppShell.NavItem(Route.ADMIN_DATABASE.name(), "Database")
    );

    private final AppConfig config;
    private final AppShell shell;
    private final Map<Route, Supplier<Node>> viewFactories = new EnumMap<>(Route.class);

    private UserRole activeRole = UserRole.VISITOR;
    private String activeUsername = "";
    private Route currentRoute = Route.LOGIN;

    public SceneRouter(AppConfig config, AppShell shell) {
        this.config = config;
        this.shell = shell;

        this.shell.setOnTabSelected(key -> {
            try {
                navigate(Route.valueOf(key));
            } catch (IllegalArgumentException ex) {
                renderNotFound(key);
            }
        });

        this.shell.setOnSignOut(this::signOut);
    }

    public void registerView(Route route, Supplier<Node> factory) {
        viewFactories.put(route, factory);
    }

    /**
     * Post-login strict role dispatch:
     * ADMIN -> ADMIN_USERS; STUDENT -> STUDENT_OVERVIEW.
     */
    public Route dispatchAfterLogin(UserRole role, String username) {
        if (role == null || !role.isAuthenticated()) {
            throw new IllegalArgumentException("Cannot dispatch unauthenticated role: " + role);
        }
        this.activeRole = role;
        this.activeUsername = username == null ? "" : username;

        Route landing = (role == UserRole.ADMIN) ? Route.ADMIN_USERS : Route.STUDENT_OVERVIEW;
        navigate(landing);
        return landing;
    }

    public void signOut() {
        this.activeRole = UserRole.VISITOR;
        this.activeUsername = "";
        navigate(Route.LOGIN);
    }

    /**
     * Navigates to the requested route if permitted for the active role and environment.
     * Returns true if navigation succeeded, false if blocked by role or environment guard.
     */
    public boolean navigate(Route target) {
        if (target == null) {
            renderNotFound("null");
            return false;
        }

        // Dev-only route guard (404 in production)
        if (target.isDevOnly() && config.isProduction()) {
            renderNotFound(target.getPath());
            return false;
        }

        // Strict role isolation guard
        if (!isRouteAllowed(target, activeRole)) {
            Route fallback = defaultRouteFor(activeRole);
            if (fallback != target) {
                renderRoute(fallback);
            } else {
                renderNotFound(target.getPath());
            }
            return false;
        }

        renderRoute(target);
        return true;
    }

    public boolean isRouteAllowed(Route target, UserRole role) {
        if (target == Route.DEV_KIT) {
            return config.isDevelopment();
        }
        if (target == Route.LOGIN) {
            return true;
        }
        return target.getRequiredRole() == role;
    }

    public Route getCurrentRoute() {
        return currentRoute;
    }

    public UserRole getActiveRole() {
        return activeRole;
    }

    private void renderRoute(Route route) {
        this.currentRoute = route;
        List<AppShell.NavItem> tabs = switch (activeRole) {
            case STUDENT -> STUDENT_TABS;
            case ADMIN -> ADMIN_TABS;
            case VISITOR -> List.of();
        };
        shell.configureForRole(activeRole, activeUsername, tabs, route.name());

        Supplier<Node> factory = viewFactories.get(route);
        if (factory == null) {
            renderNotFound(route.getPath());
            return;
        }

        try {
            Node view = factory.get();
            shell.setContent(view);
        } catch (Exception ex) {
            com.ledgerlite.config.ErrorMonitor.capture(ex);
            shell.setContent(ErrorBoundaryView.unexpectedError(
                    "Unable to render " + route.getPath() + ". Please try again.",
                    () -> navigate(route)
            ));
        }
    }

    private void renderNotFound(String path) {
        shell.setContent(ErrorBoundaryView.notFound(path, () -> navigate(defaultRouteFor(activeRole))));
    }

    private Route defaultRouteFor(UserRole role) {
        return switch (role) {
            case ADMIN -> Route.ADMIN_USERS;
            case STUDENT -> Route.STUDENT_OVERVIEW;
            case VISITOR -> Route.LOGIN;
        };
    }
}
