package com.ledgerlite.ui.components;

import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;

/**
 * Custom 404 Not Found and 500 Unexpected Error boundary views.
 * Keeps users inside the unified shell with a clear recovery action.
 */
public class ErrorBoundaryView extends VBox {

    private ErrorBoundaryView(String id, String code, String heading, String detail, String actionText, Runnable onRecover) {
        super(12);
        setId(id);
        setAlignment(Pos.CENTER_LEFT);
        getStyleClass().add("sig-card");
        setMaxWidth(560);

        Label codeLbl = new Label(code);
        codeLbl.getStyleClass().add("type-mono");

        Label h1 = new Label(heading);
        h1.getStyleClass().add("type-h2");

        Label body = new Label(detail);
        body.getStyleClass().add("type-small");
        body.setWrapText(true);

        SignatureButton recover = SignatureButton.primary(actionText);
        recover.setOnAction(e -> {
            if (onRecover != null) {
                onRecover.run();
            }
        });

        getChildren().addAll(codeLbl, h1, body, recover);
    }

    public static ErrorBoundaryView notFound(String routeName, Runnable onBack) {
        return new ErrorBoundaryView(
                "view-not-found",
                "404",
                "View not available",
                "The requested screen (" + routeName + ") does not exist or is disabled in this environment.",
                "Return to home",
                onBack
        );
    }

    public static ErrorBoundaryView unexpectedError(String safeMessage, Runnable onRetry) {
        return new ErrorBoundaryView(
                "view-error-boundary",
                "500",
                "Something interrupted this screen",
                safeMessage == null || safeMessage.isBlank()
                        ? "An unexpected error occurred while rendering this view. Your saved data is intact."
                        : safeMessage,
                "Reload view",
                onRetry
        );
    }
}
