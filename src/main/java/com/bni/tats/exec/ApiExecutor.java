package com.bni.tats.exec;

import com.bni.tats.model.ApiRequest;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Sends a single HTTP request (resolving {@code {{variable}}} and applying auth), à la Postman "Send". */
public class ApiExecutor {

    // java.net.http forbids setting these headers; skip them silently.
    private static final Set<String> RESTRICTED = Set.of(
            "connection", "content-length", "date", "expect", "from", "host", "upgrade", "via", "warning");

    private final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    public static class Result {
        public String resolvedUrl = "";
        public String method = "";
        public int status;
        public long timeMs;
        public String body = "";
        public boolean ok;
        public String error; // null when ok
        public List<String[]> headers = new ArrayList<>(); // response headers [key, value]
    }

    public Result send(ApiRequest req, Map<String, String> vars) {
        Result r = new Result();
        r.method = req.method == null ? "GET" : req.method.toUpperCase();
        long t0 = System.nanoTime();
        try {
            String url = resolve(req.url, vars).trim();

            List<String[]> headers = new ArrayList<>();
            boolean hasAuthHeader = false;
            for (String[] h : req.headers) {
                String k = resolve(h[0], vars).trim();
                String v = resolve(h.length > 1 ? h[1] : "", vars);
                if (k.isEmpty() || RESTRICTED.contains(k.toLowerCase())) {
                    continue;
                }
                if (k.equalsIgnoreCase("authorization")) {
                    hasAuthHeader = true;
                }
                headers.add(new String[]{k, v});
            }
            if (!hasAuthHeader && req.authType != null && !req.authType.isBlank()) {
                url = applyAuth(req, vars, headers, url);
            }
            r.resolvedUrl = url;

            HttpRequest.Builder b = HttpRequest.newBuilder().uri(URI.create(url)).timeout(Duration.ofSeconds(30));
            for (String[] h : headers) {
                try {
                    b.header(h[0], h[1]);
                } catch (IllegalArgumentException ignored) {
                    // header rejected by the client; skip it
                }
            }
            String body = resolve(req.body, vars);
            HttpRequest.BodyPublisher pub = (body == null || body.isEmpty())
                    ? HttpRequest.BodyPublishers.noBody()
                    : HttpRequest.BodyPublishers.ofString(body);
            b.method(r.method, pub);

            HttpResponse<String> resp = client.send(b.build(), HttpResponse.BodyHandlers.ofString());
            r.timeMs = (System.nanoTime() - t0) / 1_000_000;
            r.status = resp.statusCode();
            r.body = resp.body() == null ? "" : resp.body();
            resp.headers().map().forEach((k, vs) -> {
                for (String v : vs) {
                    r.headers.add(new String[]{k, v});
                }
            });
            r.ok = r.status >= 200 && r.status < 300;
            if (!r.ok) {
                r.error = "HTTP " + r.status;
            }
        } catch (Throwable e) {
            r.timeMs = (System.nanoTime() - t0) / 1_000_000;
            r.ok = false;
            r.error = rootMessage(e);
        }
        return r;
    }

    /** Apply Postman auth onto the header list (and possibly the URL for apikey-in-query). */
    private String applyAuth(ApiRequest req, Map<String, String> vars, List<String[]> headers, String url) {
        switch (req.authType.toLowerCase()) {
            case "bearer" -> headers.add(new String[]{"Authorization",
                    "Bearer " + resolve(req.authParams.getOrDefault("token", ""), vars)});
            case "basic" -> {
                String u = resolve(req.authParams.getOrDefault("username", ""), vars);
                String p = resolve(req.authParams.getOrDefault("password", ""), vars);
                String enc = Base64.getEncoder().encodeToString((u + ":" + p).getBytes(StandardCharsets.UTF_8));
                headers.add(new String[]{"Authorization", "Basic " + enc});
            }
            case "apikey" -> {
                String key = resolve(req.authParams.getOrDefault("key", ""), vars);
                String val = resolve(req.authParams.getOrDefault("value", ""), vars);
                String in = req.authParams.getOrDefault("in", "header");
                if ("query".equalsIgnoreCase(in)) {
                    String sep = url.contains("?") ? "&" : "?";
                    url = url + sep + enc(key) + "=" + enc(val);
                } else {
                    headers.add(new String[]{key, val});
                }
            }
            default -> {
                // unsupported auth type — leave as-is
            }
        }
        return url;
    }

    public static String resolve(String s, Map<String, String> vars) {
        if (s == null || s.isEmpty()) {
            return s == null ? "" : s;
        }
        String out = s;
        if (vars != null) {
            for (Map.Entry<String, String> e : vars.entrySet()) {
                if (out.contains("{{")) {
                    out = out.replace("{{" + e.getKey() + "}}", e.getValue() == null ? "" : e.getValue());
                }
            }
        }
        return out;
    }

    private static String enc(String s) {
        return URLEncoder.encode(s == null ? "" : s, StandardCharsets.UTF_8);
    }

    private static String rootMessage(Throwable t) {
        Throwable r = t;
        while (r.getCause() != null && r.getCause() != r) {
            r = r.getCause();
        }
        String m = r.getMessage();
        return (m == null || m.isBlank()) ? r.getClass().getSimpleName() : m.split("\n", 2)[0];
    }
}
