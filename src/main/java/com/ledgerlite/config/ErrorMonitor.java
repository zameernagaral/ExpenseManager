package com.ledgerlite.config;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.UUID;

/** Optional hosted Sentry transport. Never include messages, stack traces, paths or user data. */
public final class ErrorMonitor {
    private static volatile ErrorMonitor active;
    private final URI endpoint;
    private final HttpClient client;

    private ErrorMonitor(URI endpoint) {
        this.endpoint = endpoint;
        client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
    }

    private static final java.util.regex.Pattern DSN = java.util.regex.Pattern.compile(
            "https://([a-zA-Z0-9]+)@([a-zA-Z0-9.-]+[.]ingest(?:[.][a-z]+)?[.]sentry[.]io)/([0-9]+)/?");

    public static void configure(String dsn) {
        active = null;
        if (dsn.isBlank()) return;
        var match = DSN.matcher(dsn);
        if (!match.matches()) throw new IllegalStateException("Expected a hosted Sentry HTTPS DSN.");
        active = new ErrorMonitor(URI.create("https://" + match.group(2) + "/api/" + match.group(3)
                + "/envelope/?sentry_version=7&sentry_key=" + match.group(1)));
    }

    public static boolean enabled() {
        return active != null;
    }

    static String envelope(Throwable error) {
        String id = UUID.randomUUID().toString().replace("-", "");
        String type = error.getClass().getName().replaceAll("[^a-zA-Z0-9.$_]", "_");
        return """
                {"event_id":"%s"}
                {"type":"event"}
                {"event_id":"%s","platform":"java","level":"error","message":"%s"}
                """.formatted(id, id, type);
    }

    public static void capture(Throwable error) {
        var monitor = active;
        if (monitor == null) return;
        try {
            var request = HttpRequest.newBuilder(monitor.endpoint)
                    .timeout(Duration.ofSeconds(5))
                    .header("Content-Type", "application/x-sentry-envelope")
                    .POST(HttpRequest.BodyPublishers.ofString(envelope(error))).build();
            monitor.client.sendAsync(request, HttpResponse.BodyHandlers.discarding());
        } catch (RuntimeException ignored) {
            // Reporting must never interrupt recovery.
        }
    }
}
