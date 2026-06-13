package com.bni.tats.exec;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Tiny macOS helper: list foreground apps and bring one to the front (via osascript). */
public final class MacApps {

    private MacApps() {
    }

    /** Names of currently-running, non-background applications (sorted). */
    public static List<String> running() {
        List<String> apps = new ArrayList<>();
        try {
            Process p = new ProcessBuilder("osascript", "-e",
                    "tell application \"System Events\" to get name of (every process whose background only is false)")
                    .redirectErrorStream(true).start();
            String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            p.waitFor();
            for (String s : out.split(",")) {
                String t = s.trim();
                if (!t.isEmpty()) {
                    apps.add(t);
                }
            }
            Collections.sort(apps);
        } catch (Exception ignored) {
            // osascript unavailable (non-mac) -> empty list
        }
        return apps;
    }

    /** The Unix pid of a running application by name, or -1 if not found. */
    public static int pidOf(String app) {
        if (app == null || app.isBlank()) {
            return -1;
        }
        try {
            Process p = new ProcessBuilder("osascript", "-e",
                    "tell application \"System Events\" to get unix id of process \""
                            + app.replace("\"", "\\\"") + "\"")
                    .redirectErrorStream(true).start();
            String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
            p.waitFor();
            String digits = out.replaceAll("[^0-9]", "");
            return digits.isEmpty() ? -1 : Integer.parseInt(digits);
        } catch (Exception e) {
            return -1;
        }
    }

    /** Bring an application to the front and wait briefly for it to settle. */
    public static void activate(String app) {
        if (app == null || app.isBlank()) {
            return;
        }
        try {
            new ProcessBuilder("osascript", "-e",
                    "tell application \"" + app.replace("\"", "\\\"") + "\" to activate").start().waitFor();
            Thread.sleep(800);
        } catch (Exception ignored) {
            // best effort
        }
    }
}
