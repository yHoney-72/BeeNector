package dev.beenector.model;

import java.time.Instant;
import java.util.Map;

/**
 * Immutable snapshot of one captured HTTP request/response pair.
 */
public record ApiSnapshot(
        String key,                          // e.g. "GET /api/payments"
        String method,                       // GET, POST, PUT, DELETE...
        String path,                         // e.g. "/api/payments"
        String query,                        // e.g. "limit=10" (or "")
        Map<String, String> requestHeaders,
        String requestBody,
        int statusCode,                      // e.g. 200, 404, 500
        Map<String, String> responseHeaders,
        String responseBody,
        long latencyMs,
        Instant recordedAt
) {
    /** Only GET and HEAD are auto-replayed by default (ADR-003). */
    public boolean isSafeMethod() {
        return "GET".equalsIgnoreCase(method) || "HEAD".equalsIgnoreCase(method);
    }

    /** Normalized lookup key: "METHOD /path". */
    public static String keyFor(String method, String path) {
        return method.toUpperCase() + " " + path;
    }
}