package com.ledgerlite.ui;

import javafx.scene.text.Font;

import java.io.InputStream;
import java.util.List;
import java.util.logging.Logger;

/**
 * Loads bundled OFL fonts before the first JavaFX Scene is constructed.
 * All fonts are local TTF resources under /fonts/ (zero external network fetches).
 */
public final class FontRegistry {

    private static final Logger LOGGER = Logger.getLogger(FontRegistry.class.getName());

    private static final List<String> FONT_PATHS = List.of(
            "/fonts/Archivo_SemiCondensed-Bold.ttf",
            "/fonts/IBMPlexSans-Regular.ttf",
            "/fonts/IBMPlexSans-Medium.ttf",
            "/fonts/IBMPlexSans-SemiBold.ttf",
            "/fonts/IBMPlexSans-Bold.ttf",
            "/fonts/IBMPlexMono-Regular.ttf",
            "/fonts/IBMPlexMono-Medium.ttf"
    );

    private static boolean loaded = false;
    private static String displayFamily = "Archivo SemiCondensed";
    private static String bodyFamily = "IBM Plex Sans";
    private static String monoFamily = "IBM Plex Mono";

    private FontRegistry() {
    }

    public static synchronized void loadAll() {
        if (loaded) {
            return;
        }
        for (String path : FONT_PATHS) {
            try (InputStream stream = FontRegistry.class.getResourceAsStream(path)) {
                if (stream == null) {
                    throw new IllegalStateException("Missing bundled font resource: " + path);
                }
                Font font = Font.loadFont(stream, 14);
                if (font == null) {
                    throw new IllegalStateException("JavaFX failed to parse bundled font: " + path);
                }
                if (path.contains("Archivo")) {
                    displayFamily = font.getFamily();
                } else if (path.contains("IBMPlexSans-Regular")) {
                    bodyFamily = font.getFamily();
                } else if (path.contains("IBMPlexMono-Regular")) {
                    monoFamily = font.getFamily();
                }
            } catch (Exception e) {
                LOGGER.severe("Font load failure for " + path + ": " + e.getMessage());
                throw new IllegalStateException("Unable to load bundled font: " + path, e);
            }
        }
        loaded = true;
    }

    public static boolean isLoaded() {
        return loaded;
    }

    public static String getDisplayFamily() {
        return displayFamily;
    }

    public static String getBodyFamily() {
        return bodyFamily;
    }

    public static String getMonoFamily() {
        return monoFamily;
    }
}
