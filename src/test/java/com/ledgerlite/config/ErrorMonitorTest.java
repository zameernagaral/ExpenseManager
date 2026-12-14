package com.ledgerlite.config;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ErrorMonitorTest {
    @Test
    void offlineByDefaultAndReportsOnlyExceptionType() {
        ErrorMonitor.configure("");
        assertFalse(ErrorMonitor.enabled());
        ErrorMonitor.capture(new IllegalStateException("private"));
        assertThrows(IllegalStateException.class, () -> ErrorMonitor.configure("https://key@localhost/1"));
        try {
            ErrorMonitor.configure("https://test@o1.ingest.sentry.io/1");
            assertTrue(ErrorMonitor.enabled());
            String payload = ErrorMonitor.envelope(new IllegalStateException("private"));
            assertTrue(payload.contains("java.lang.IllegalStateException"));
            assertFalse(payload.contains("private"));
            assertEquals(3, payload.lines().count());
        } finally {
            ErrorMonitor.configure("");
        }
    }
}
