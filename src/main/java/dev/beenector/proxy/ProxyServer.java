package dev.beenector.proxy;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import dev.beenector.model.ApiSnapshot;
import dev.beenector.store.SnapshotStore;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * Lightweight local HTTP reverse proxy (zero external dependencies).
 * Forwards requests from proxyPort -> targetBaseUrl and records snapshots.
 */
public class ProxyServer {

    // Hop-by-hop / restricted headers that HttpClient manages itself
    private static final Set<String> SKIP_REQUEST_HEADERS = Set.of(
            "host", "connection", "content-length", "transfer-encoding",
            "keep-alive", "upgrade", "expect", "proxy-authenticate", "proxy-authorization"
    );
    private static final Set<String> SKIP_RESPONSE_HEADERS = Set.of(
            "transfer-encoding", "content-length", "connection", "keep-alive"
    );

    private final int proxyPort;
    private final String targetBaseUrl;
    private final SnapshotStore store;
    private final Consumer<ApiSnapshot> onRecorded;
    private final HttpClient httpClient;
    private HttpServer server;

    public ProxyServer(int proxyPort, String targetBaseUrl, SnapshotStore store, Consumer<ApiSnapshot> onRecorded) {
        this.proxyPort = proxyPort;
        this.targetBaseUrl = targetBaseUrl.replaceAll("/+$", "");
        this.store = store;
        this.onRecorded = onRecorded;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    public void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", proxyPort), 0);
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.createContext("/", this::handle);
        server.start();
    }

    public void stop() {
        if (server != null) {
            server.stop(0);
        }
    }

    private void handle(HttpExchange exchange) throws IOException {
        String method = exchange.getRequestMethod();
        URI reqUri = exchange.getRequestURI();
        String path = reqUri.getRawPath();
        String query = reqUri.getRawQuery() == null ? "" : reqUri.getRawQuery();
        String targetUri = targetBaseUrl + path + (query.isEmpty() ? "" : "?" + query);

        byte[] reqBytes = exchange.getRequestBody().readAllBytes();
        String reqBody = new String(reqBytes, StandardCharsets.UTF_8);

        Map<String, String> capturedReqHeaders = new LinkedHashMap<>();
        HttpRequest.Builder reqBuilder = HttpRequest.newBuilder()
                .uri(URI.create(targetUri))
                .timeout(Duration.ofSeconds(30))
                .method(method, reqBytes.length == 0
                        ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofByteArray(reqBytes));

        exchange.getRequestHeaders().forEach((name, values) -> {
            if (values.isEmpty()) return;
            String joined = String.join(", ", values);
            capturedReqHeaders.put(name, joined);
            if (!SKIP_REQUEST_HEADERS.contains(name.toLowerCase())) {
                reqBuilder.header(name, joined);
            }
        });

        long startNs = System.nanoTime();
        try {
            HttpResponse<byte[]> response = httpClient.send(
                    reqBuilder.build(),
                    HttpResponse.BodyHandlers.ofByteArray()
            );
            long latencyMs = (System.nanoTime() - startNs) / 1_000_000L;
            byte[] resBytes = response.body() == null ? new byte[0] : response.body();
            String resBody = new String(resBytes, StandardCharsets.UTF_8);

            Map<String, String> capturedResHeaders = new LinkedHashMap<>();
            response.headers().map().forEach((name, values) -> {
                if (values.isEmpty() || name.startsWith(":")) return;
                String joined = String.join(", ", values);
                capturedResHeaders.put(name, joined);
                if (!SKIP_RESPONSE_HEADERS.contains(name.toLowerCase())) {
                    exchange.getResponseHeaders().set(name, joined);
                }
            });

            ApiSnapshot snapshot = new ApiSnapshot(
                    ApiSnapshot.keyFor(method, path),
                    method,
                    path,
                    query,
                    Map.copyOf(capturedReqHeaders),
                    reqBody,
                    response.statusCode(),
                    Map.copyOf(capturedResHeaders),
                    resBody,
                    latencyMs,
                    Instant.now()
            );
            store.save(snapshot);
            if (onRecorded != null) {
                onRecorded.accept(snapshot);
            }

            if (response.statusCode() == 204 || resBytes.length == 0) {
                exchange.sendResponseHeaders(response.statusCode(), -1);
            } else {
                exchange.sendResponseHeaders(response.statusCode(), resBytes.length);
                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(resBytes);
                }
            }
        } catch (Exception e) {
            byte[] err = ("{\"error\":\"BeeNector target unreachable: " + e.getMessage() + "\"}")
                    .getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(502, err.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(err);
            }
        } finally {
            exchange.close();
        }
    }
}