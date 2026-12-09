package com.ledgerlite.ui.components;

import javafx.animation.FadeTransition;
import javafx.scene.layout.Region;
import javafx.util.Duration;

/**
 * Hairline loading skeleton block. Skips pulse animation when reduceMotion is true.
 */
public class LoadingSkeleton extends Region {

    private final FadeTransition pulse;

    public LoadingSkeleton(double width, double height, boolean reduceMotion) {
        getStyleClass().add("sig-skeleton");
        setPrefSize(width, height);
        setMinHeight(height);
        setMaxHeight(height);

        if (!reduceMotion) {
            pulse = new FadeTransition(Duration.millis(900), this);
            pulse.setFromValue(1.0);
            pulse.setToValue(0.45);
            pulse.setAutoReverse(true);
            pulse.setCycleCount(FadeTransition.INDEFINITE);
            pulse.play();
        } else {
            pulse = null;
        }
    }

    public void stop() {
        if (pulse != null) {
            pulse.stop();
            setOpacity(1.0);
        }
    }
}
