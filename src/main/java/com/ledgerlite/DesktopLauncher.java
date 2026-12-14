package com.ledgerlite;

/** Entry point for the classpath-based desktop installers. */
public final class DesktopLauncher {
    private DesktopLauncher() {
    }

    public static void main(String[] args) {
        System.setProperty("ledgerlite.installed", "true");
        MainApp.main(args);
    }
}
