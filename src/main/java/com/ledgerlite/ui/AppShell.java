package com.ledgerlite.ui;

import com.ledgerlite.enums.UserRole;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

/**
 * ONE Unified AppShell shared across Login, Student Dashboard, Admin Console, and DevKit.
 * Enforces identical 56px TopBar geometry, 1120px centered content container, and 32px footer.
 * Zero sidebar anywhere; strict role-based tab isolation.
 */
public class AppShell extends BorderPane {

    public static final double TOP_BAR_HEIGHT = 56.0;
    public static final double CONTAINER_MAX_WIDTH = 1120.0;
    public static final double NARROW_BREAKPOINT = 768.0;

    private final Label wordmark;
    private final HBox topBar;
    private final HBox desktopTabBar;
    private final HBox rightControls;
    private final Region leftSpacer;
    private final Region rightSpacer;
    private final Button narrowMenuBtn;
    private final VBox narrowNavDrawer;
    private final ProgressBar dohertyProgress;
    private final VBox pageContainer;
    private final Label footerContactLabel;
    private final HBox footer;

    private UserRole currentRole = UserRole.VISITOR;
    private String currentUsername = "";
    private List<NavItem> currentNavItems = List.of();
    private String activeNavKey = "";
    private boolean narrowMode = false;
    private boolean drawerOpen = false;

    private Consumer<String> onTabSelected;
    private Runnable onSignOut;
    private Consumer<String> onFooterLink;

    public AppShell() {
        setId("app-shell");
        getStyleClass().add("app-shell");

        // 1. Wordmark (left)
        wordmark = new Label("LEDGERLITE");
        wordmark.setId("app-wordmark");
        wordmark.getStyleClass().add("wordmark");
        wordmark.setMinWidth(Region.USE_PREF_SIZE);

        // 2. Center tabs (desktop)
        desktopTabBar = new HBox(24);
        desktopTabBar.setId("top-nav-tabs");
        desktopTabBar.setAlignment(Pos.CENTER);

        // 3. Narrow menu toggle (visible only <768px when role has tabs)
        narrowMenuBtn = new Button("Menu");
        narrowMenuBtn.setId("narrow-menu-toggle");
        narrowMenuBtn.getStyleClass().addAll("sig-btn", "sig-btn-text");
        narrowMenuBtn.setMinWidth(Region.USE_PREF_SIZE);
        narrowMenuBtn.setVisible(false);
        narrowMenuBtn.setManaged(false);
        narrowMenuBtn.setOnAction(e -> toggleNarrowDrawer());

        // 4. Right controls (user pill + Sign Out OR About)
        rightControls = new HBox(12);
        rightControls.setId("top-nav-right");
        rightControls.setAlignment(Pos.CENTER_RIGHT);

        leftSpacer = new Region();
        rightSpacer = new Region();
        HBox.setHgrow(leftSpacer, Priority.ALWAYS);
        HBox.setHgrow(rightSpacer, Priority.ALWAYS);

        topBar = new HBox(16, wordmark, leftSpacer, desktopTabBar, rightSpacer, narrowMenuBtn, rightControls);
        topBar.setId("top-bar");
        topBar.getStyleClass().add("top-bar");
        topBar.setMinHeight(TOP_BAR_HEIGHT);
        topBar.setPrefHeight(TOP_BAR_HEIGHT);
        topBar.setMaxHeight(TOP_BAR_HEIGHT);

        // Narrow push-down drawer
        narrowNavDrawer = new VBox(4);
        narrowNavDrawer.setId("narrow-nav-drawer");
        narrowNavDrawer.getStyleClass().add("narrow-nav-drawer");
        narrowNavDrawer.setVisible(false);
        narrowNavDrawer.setManaged(false);

        // 2px Doherty progress bar
        dohertyProgress = new ProgressBar(ProgressBar.INDETERMINATE_PROGRESS);
        dohertyProgress.setId("doherty-progress");
        dohertyProgress.getStyleClass().add("doherty-progress");
        dohertyProgress.setMaxWidth(Double.MAX_VALUE);
        dohertyProgress.setVisible(false);
        dohertyProgress.setManaged(false);

        VBox headerStack = new VBox(topBar, narrowNavDrawer, dohertyProgress);
        setTop(headerStack);

        // Centered 1120px content area
        pageContainer = new VBox();
        pageContainer.setId("page-container");
        pageContainer.getStyleClass().add("page-container");
        pageContainer.setMaxWidth(CONTAINER_MAX_WIDTH);
        pageContainer.setFillWidth(true);

        StackPane centeringWrapper = new StackPane(pageContainer);
        centeringWrapper.setAlignment(Pos.TOP_CENTER);
        centeringWrapper.setStyle("-fx-background-color: -ground;");

        ScrollPane scrollPane = new ScrollPane(centeringWrapper);
        scrollPane.getStyleClass().add("app-scroll");
        scrollPane.setFitToWidth(true);
        scrollPane.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scrollPane.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        setCenter(scrollPane);

        // 32px footer
        footerContactLabel = new Label("LedgerLite Local · Student Edition");
        footerContactLabel.setId("footer-contact");
        footerContactLabel.getStyleClass().add("type-caption");
        footerContactLabel.setMinWidth(0);

        Region footerSpacer = new Region();
        HBox.setHgrow(footerSpacer, Priority.ALWAYS);

        Button privacyBtn = footerLinkButton("Privacy", "privacy");
        Button termsBtn = footerLinkButton("Terms", "terms");
        Button aboutBtn = footerLinkButton("About", "about");

        footer = new HBox(8, footerContactLabel, footerSpacer, privacyBtn, termsBtn, aboutBtn);
        footer.setId("app-footer");
        footer.getStyleClass().add("app-footer");
        setBottom(footer);

        // Responsive narrow-window listener (<768px)
        widthProperty().addListener((obs, oldW, newW) -> updateResponsiveLayout(newW.doubleValue()));

        configureForRole(UserRole.VISITOR, "", List.of(), "");
    }

    public void configureForRole(UserRole role, String username, List<NavItem> navItems, String activeKey) {
        this.currentRole = role == null ? UserRole.VISITOR : role;
        this.currentUsername = username == null ? "" : username;
        this.currentNavItems = navItems == null ? List.of() : List.copyOf(navItems);
        this.activeNavKey = activeKey == null ? "" : activeKey;
        this.drawerOpen = false;

        rebuildTabs();
        rebuildRightControls();
        updateResponsiveLayout(getWidth() > 0 ? getWidth() : 1440.0);
    }

    public void setActiveNavKey(String key) {
        this.activeNavKey = key == null ? "" : key;
        rebuildTabs();
    }

    public void setContent(Node view) {
        pageContainer.getChildren().setAll(view);
    }

    public void setBusy(boolean busy) {
        dohertyProgress.setVisible(busy);
        dohertyProgress.setManaged(busy);
    }

    public void setWordmarkText(String title) {
        if (title != null && !title.isBlank()) {
            wordmark.setText(title.toUpperCase());
        }
    }

    public void setFooterContact(String contact) {
        if (contact != null && !contact.isBlank()) {
            footerContactLabel.setText(contact);
        }
    }

    /**
     * Supports runtime theme override from DB app_settings without editing CSS files.
     */
    public void applyAccentOverride(String hexColor) {
        if (hexColor != null && hexColor.matches("^#[0-9A-Fa-f]{6}$")) {
            setStyle("-accent: " + hexColor + ";");
        }
    }

    public void setOnTabSelected(Consumer<String> onTabSelected) {
        this.onTabSelected = onTabSelected;
    }

    public void setOnSignOut(Runnable onSignOut) {
        this.onSignOut = onSignOut;
    }

    public void setOnFooterLink(Consumer<String> onFooterLink) {
        this.onFooterLink = onFooterLink;
    }

    public UserRole getCurrentRole() {
        return currentRole;
    }

    public double getTopBarPrefHeight() {
        return topBar.getPrefHeight();
    }

    public HBox getTopBar() {
        return topBar;
    }

    public VBox getPageContainer() {
        return pageContainer;
    }

    public boolean isNarrowMode() {
        return narrowMode;
    }

    public List<String> getVisibleTabLabels() {
        List<String> labels = new ArrayList<>();
        for (NavItem item : currentNavItems) {
            labels.add(item.label());
        }
        return Collections.unmodifiableList(labels);
    }

    private void rebuildTabs() {
        desktopTabBar.getChildren().clear();
        narrowNavDrawer.getChildren().clear();

        for (NavItem item : currentNavItems) {
            Button desktopBtn = buildTabButton(item);
            Button narrowBtn = buildTabButton(item);
            narrowBtn.setMaxWidth(Double.MAX_VALUE);
            narrowBtn.setAlignment(Pos.CENTER_LEFT);
            desktopTabBar.getChildren().add(desktopBtn);
            narrowNavDrawer.getChildren().add(narrowBtn);
        }
    }

    private Button buildTabButton(NavItem item) {
        Button btn = new Button(item.label());
        btn.setId("nav-tab-" + item.key());
        btn.getStyleClass().add("nav-tab");
        btn.setFocusTraversable(true);
        if (item.key().equals(activeNavKey)) {
            btn.getStyleClass().add("nav-tab-active");
        }
        btn.setOnAction(e -> {
            drawerOpen = false;
            narrowNavDrawer.setVisible(false);
            narrowNavDrawer.setManaged(false);
            if (onTabSelected != null) {
                onTabSelected.accept(item.key());
            }
        });
        return btn;
    }

    private void rebuildRightControls() {
        rightControls.getChildren().clear();
        if (currentRole.isAuthenticated()) {
            Label pill = new Label(currentUsername + " · " + currentRole.getDisplayLabel());
            pill.setId("user-pill");
            pill.getStyleClass().add("user-pill");
            pill.setMinWidth(Region.USE_PREF_SIZE);

            Button signOutBtn = new Button("Sign Out");
            signOutBtn.setId("sign-out-button");
            signOutBtn.getStyleClass().addAll("sig-btn", "sig-btn-text");
            signOutBtn.setMinWidth(Region.USE_PREF_SIZE);
            signOutBtn.setOnAction(e -> {
                if (onSignOut != null) {
                    onSignOut.run();
                }
            });
            rightControls.getChildren().addAll(pill, signOutBtn);
        } else {
            Button aboutBtn = new Button("About");
            aboutBtn.setId("top-about-button");
            aboutBtn.getStyleClass().addAll("sig-btn", "sig-btn-text");
            aboutBtn.setMinWidth(Region.USE_PREF_SIZE);
            aboutBtn.setOnAction(e -> {
                if (onFooterLink != null) {
                    onFooterLink.accept("about");
                }
            });
            rightControls.getChildren().add(aboutBtn);
        }
    }

    private void updateResponsiveLayout(double width) {
        boolean hasTabs = !currentNavItems.isEmpty();
        narrowMode = width > 0 && width < NARROW_BREAKPOINT;

        desktopTabBar.setVisible(hasTabs && !narrowMode);
        desktopTabBar.setManaged(hasTabs && !narrowMode);
        rightSpacer.setVisible(!narrowMode);
        rightSpacer.setManaged(!narrowMode);

        narrowMenuBtn.setVisible(hasTabs && narrowMode);
        narrowMenuBtn.setManaged(hasTabs && narrowMode);

        topBar.setSpacing(narrowMode ? 6 : 16);
        rightControls.setSpacing(narrowMode ? 4 : 12);
        topBar.getStyleClass().remove("top-bar-narrow");
        footer.getStyleClass().remove("app-footer-narrow");
        pageContainer.getStyleClass().remove("page-container-narrow");
        if (narrowMode) {
            topBar.getStyleClass().add("top-bar-narrow");
            footer.getStyleClass().add("app-footer-narrow");
            pageContainer.getStyleClass().add("page-container-narrow");
        }

        if (!narrowMode) {
            drawerOpen = false;
        }
        narrowNavDrawer.setVisible(hasTabs && narrowMode && drawerOpen);
        narrowNavDrawer.setManaged(hasTabs && narrowMode && drawerOpen);
    }

    private void toggleNarrowDrawer() {
        drawerOpen = !drawerOpen;
        narrowNavDrawer.setVisible(drawerOpen);
        narrowNavDrawer.setManaged(drawerOpen);
    }

    private Button footerLinkButton(String label, String slug) {
        Button btn = new Button(label);
        btn.setId("footer-link-" + slug);
        btn.getStyleClass().add("footer-link");
        btn.setMinWidth(Region.USE_PREF_SIZE);
        btn.setOnAction(e -> {
            if (onFooterLink != null) {
                onFooterLink.accept(slug);
            }
        });
        return btn;
    }

    public record NavItem(String key, String label) {
    }
}
