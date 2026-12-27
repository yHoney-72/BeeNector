package dev.beenector.model;

import java.time.Instant;
import java.util.Map;
import java.util.Objects;

public record ApiSnapshot(
        String key,
        String method,
        String path,
        String query,
        Map<String, String> requestHeaders,
        String requestBody,
        int statusCode,
        Map<String, String> responseHeaders,
        String responseBody,
        long latencyMs,
        Instant recordedAt
) {
    public ApiSnapshot {
        Objects.requireNonNull(method, "method cannot be null");
        Objects.requireNonNull(path, "path cannot be null");
        method = method.toUpperCase();
        query = (query == null) ? "" : query;
        requestBody = (requestBody == null) ? "" : requestBody;
        responseBody = (responseBody == null) ? "" : responseBody;
        requestHeaders = (requestHeaders == null) ? Map.of() : Map.copyOf(requestHeaders);
        responseHeaders = (responseHeaders == null) ? Map.of() : Map.copyOf(responseHeaders);
    }

    public boolean isSafeMethod() {
        return "GET".equalsIgnoreCase(method) || "HEAD".equalsIgnoreCase(method);
    }

    public static String keyFor(String method, String path) {
        return method.toUpperCase() + " " + path;
    }
}