package dev.beenector;

import dev.beenector.model.ApiSnapshot;
import dev.beenector.proxy.ProxyServer;
import dev.beenector.store.SnapshotStore;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.concurrent.CountDownLatch;
import java.util.regex.Pattern;

public class Main {

    // ANSI colors (BeeNector Golden Amber Theme)
    private static final String RESET = "\u001B[0m";
    private static final String BOLD = "\u001B[1m";
    private static final String AMBER_LIGHT = "\u001B[38;2;251;191;36m";
    private static final String AMBER = "\u001B[38;2;245;158;11m";
    private static final String AMBER_DEEP = "\u001B[38;2;217;119;6m";
    private static final String GREEN = "\u001B[38;2;63;185;80m";
    private static final String RED = "\u001B[38;2;248;81;73m";
    private static final String BLUE = "\u001B[38;2;88;166;255m";
    private static final String MUTED = "\u001B[38;2;139;148;158m";

    // Matches CSI color codes and OSC-8 hyperlink wrappers so padding ignores them
    private static final Pattern ANSI_PATTERN =
            Pattern.compile("\u001B\\[[0-9;]*m|\u001B\\]8;;.*?\u0007");

    private static final int DEFAULT_PROXY_PORT = 9090;
    private static final String DEFAULT_TARGET_URL = "http://localhost:8080";
    private static final String CREDIT_URL = "https://github.com/yHoney-72";

    public static void main(String[] args) throws Exception {
        int proxyPort = DEFAULT_PROXY_PORT;
        String targetUrl = DEFAULT_TARGET_URL;

        for (int i = 0; i < args.length - 1; i++) {
            if ("--port".equals(args[i])) {
                proxyPort = Integer.parseInt(args[i + 1]);
            } else if ("--target".equals(args[i])) {
                targetUrl = args[i + 1];
            }
        }

        String targetHost = targetUrl.replaceFirst("^https?://", "");
        int innerWidth = Math.max(40, detectWidth() - 4);
        String divider = "  " + MUTED + "─".repeat(innerWidth) + RESET;

        // OSC-0: rename terminal title bar -> BeeNector
        System.out.print("\u001B]0;BeeNector\u0007");

        // Zone 1: Header (compact stack on narrow terminals)
        String headerLeft = String.format(
                "%s● %s● %s●  %s%sBeeNector%s %s(bn) v0.1%s  │  %slocalhost:%d%s %s→%s %s%s%s",
                AMBER_LIGHT, AMBER, AMBER_DEEP,
                BOLD, AMBER_LIGHT, RESET,
                MUTED, RESET,
                AMBER_LIGHT, proxyPort, RESET,
                MUTED, RESET,
                BLUE, targetHost, RESET
        );
        String headerRight = GREEN + "● WATCHING" + RESET;

        System.out.println();
        if (visibleLength(headerLeft) + visibleLength(headerRight) + 2 <= innerWidth) {
            System.out.println("  " + alignRow(headerLeft, headerRight, innerWidth));
        } else {
            System.out.println("  " + headerLeft);
            System.out.println("  " + headerRight);
        }
        System.out.println(divider);

        // Start proxy + live [REC] logging
        SnapshotStore store = new SnapshotStore();
        ProxyServer proxy = new ProxyServer(proxyPort, targetUrl, store, Main::printRecorded);
        proxy.start();

        String footerLeft = MUTED + "safe mode " + GREEN + "ON" + RESET
                + MUTED + " · Ctrl+C to quit" + RESET;
        String footerRight = MUTED + "\u001B]8;;" + CREDIT_URL + "\u0007made by honey ↗\u001B]8;;\u0007" + RESET;
        System.out.println("  " + MUTED + "Listening on http://localhost:" + proxyPort
                + " — send requests here." + RESET);
        System.out.println(divider);
        System.out.println("  " + alignRow(footerLeft, footerRight, innerWidth));
        System.out.println();

        CountDownLatch keepAlive = new CountDownLatch(1);
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            proxy.stop();
            System.out.println("\n  " + MUTED + "BeeNector stopped. Saved " + store.size() + " snapshot(s)." + RESET);
            keepAlive.countDown();
        }));
        keepAlive.await();
    }

    private static void printRecorded(ApiSnapshot snap) {
        String statusColor = snap.statusCode() >= 400 ? RED : GREEN;
        String note = snap.isSafeMethod()
                ? MUTED + "(snapshot saved)" + RESET
                : AMBER_DEEP + "(saved — won't auto-replay)" + RESET;

        System.out.printf("  %s[REC]%s  %-6s %-24s %s%d%s  %4dms  %s%n",
                AMBER_LIGHT, RESET,
                snap.method(),
                snap.path(),
                statusColor, snap.statusCode(), RESET,
                snap.latencyMs(),
                note);
    }

    private static String alignRow(String left, String right, int width) {
        int gap = Math.max(2, width - visibleLength(left) - visibleLength(right));
        return left + " ".repeat(gap) + right;
    }

    private static int visibleLength(String text) {
        String plain = ANSI_PATTERN.matcher(text).replaceAll("");
        return plain.codePointCount(0, plain.length());
    }

    private static int detectWidth() {
        // Prefer live TTY size so resizing the window between runs is always picked up
        try {
            Process p = new ProcessBuilder("sh", "-c", "stty size < /dev/tty 2>/dev/null").start();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
                String out = reader.readLine();
                if (out != null && p.waitFor() == 0) {
                    String[] parts = out.trim().split("\\s+");
                    if (parts.length == 2) return Integer.parseInt(parts[1]);
                }
            }
        } catch (Exception ignored) {}

        String envCols = System.getenv("COLUMNS");
        if (envCols != null) {
            try {
                return Integer.parseInt(envCols.trim());
            } catch (NumberFormatException ignored) {}
        }
        return 80;
    }
}
