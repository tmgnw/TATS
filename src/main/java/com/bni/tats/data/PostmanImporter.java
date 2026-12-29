package com.bni.tats.data;

import com.bni.tats.model.ApiItem;
import com.bni.tats.model.ApiRequest;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Parses a Postman collection (v2.1) export and Postman environment exports.
 * Robust to the schema's variations (url as string or object, missing fields).
 * Postman test/pre-request scripts are NOT executed.
 */
public class PostmanImporter {

    public static class Collection {
        public String name = "Collection";
        public List<ApiItem> items = new ArrayList<>();
        public Map<String, String> variables = new LinkedHashMap<>();
    }

    public Collection importCollection(Path file) throws IOException {
        Collection c = new Collection();
        JsonObject root = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
        if (root.has("info") && root.getAsJsonObject("info").has("name")) {
            c.name = root.getAsJsonObject("info").get("name").getAsString();
        }
        if (root.has("item") && root.get("item").isJsonArray()) {
            c.items = parseItems(root.getAsJsonArray("item"));
        }
        if (root.has("variable") && root.get("variable").isJsonArray()) {
            for (JsonElement v : root.getAsJsonArray("variable")) {
                JsonObject o = v.getAsJsonObject();
                if (o.has("key")) {
                    c.variables.put(str(o, "key"), str(o, "value"));
                }
            }
        }
        return c;
    }

    /** Parse a Postman environment export into a key→value map (enabled values only). */
    public Map<String, String> importEnvironment(Path file) throws IOException {
        Map<String, String> env = new LinkedHashMap<>();
        JsonObject root = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
        if (root.has("values") && root.get("values").isJsonArray()) {
            for (JsonElement v : root.getAsJsonArray("values")) {
                JsonObject o = v.getAsJsonObject();
                boolean enabled = !o.has("enabled") || o.get("enabled").getAsBoolean();
                if (o.has("key") && enabled) {
                    env.put(str(o, "key"), str(o, "value"));
                }
            }
        }
        return env;
    }

    private List<ApiItem> parseItems(JsonArray arr) {
        List<ApiItem> out = new ArrayList<>();
        for (JsonElement e : arr) {
            if (!e.isJsonObject()) {
                continue;
            }
            JsonObject o = e.getAsJsonObject();
            String name = str(o, "name");
            if (o.has("item") && o.get("item").isJsonArray()) {
                ApiItem folder = ApiItem.folder(name);
                folder.children = parseItems(o.getAsJsonArray("item"));
                out.add(folder);
            } else if (o.has("request")) {
                ApiRequest req = parseRequest(o.get("request"));
                parseEvents(o, req);
                out.add(ApiItem.request(name, req));
            }
        }
        return out;
    }

    private ApiRequest parseRequest(JsonElement reqEl) {
        ApiRequest r = new ApiRequest();
        if (reqEl == null || !reqEl.isJsonObject()) {
            return r;
        }
        JsonObject req = reqEl.getAsJsonObject();
        if (req.has("method")) {
            r.method = req.get("method").getAsString();
        }
        // URL can be a plain string or an object with a "raw" field.
        if (req.has("url")) {
            JsonElement urlEl = req.get("url");
            if (urlEl.isJsonObject() && urlEl.getAsJsonObject().has("raw")) {
                r.url = urlEl.getAsJsonObject().get("raw").getAsString();
            } else if (urlEl.isJsonPrimitive()) {
                r.url = urlEl.getAsString();
            }
        }
        if (req.has("header") && req.get("header").isJsonArray()) {
            for (JsonElement h : req.getAsJsonArray("header")) {
                JsonObject ho = h.getAsJsonObject();
                boolean disabled = ho.has("disabled") && ho.get("disabled").getAsBoolean();
                if (ho.has("key") && !disabled) {
                    r.headers.add(new String[]{str(ho, "key"), str(ho, "value")});
                }
            }
        }
        if (req.has("auth") && req.get("auth").isJsonObject()) {
            JsonObject auth = req.getAsJsonObject("auth");
            r.authType = str(auth, "type");
            if (!r.authType.isEmpty() && auth.has(r.authType) && auth.get(r.authType).isJsonArray()) {
                for (JsonElement p : auth.getAsJsonArray(r.authType)) {
                    JsonObject po = p.getAsJsonObject();
                    if (po.has("key")) {
                        r.authParams.put(str(po, "key"), str(po, "value"));
                    }
                }
            }
        }
        if (req.has("body") && req.get("body").isJsonObject()) {
            JsonObject body = req.getAsJsonObject("body");
            String mode = str(body, "mode");
            r.bodyMode = mode;
            // raw language lives at body.options.raw.language
            if (body.has("options") && body.get("options").isJsonObject()) {
                JsonObject opts = body.getAsJsonObject("options");
                if (opts.has("raw") && opts.get("raw").isJsonObject()) {
                    r.rawLanguage = str(opts.getAsJsonObject("raw"), "language");
                }
            }
            if ("raw".equals(mode)) {
                r.body = str(body, "raw");
            } else if ("urlencoded".equals(mode) && body.has("urlencoded")) {
                StringBuilder sb = new StringBuilder();
                for (JsonElement f : body.getAsJsonArray("urlencoded")) {
                    JsonObject fo = f.getAsJsonObject();
                    if (fo.has("disabled") && fo.get("disabled").getAsBoolean()) {
                        continue;
                    }
                    if (sb.length() > 0) {
                        sb.append("&");
                    }
                    sb.append(str(fo, "key")).append("=").append(str(fo, "value"));
                }
                r.body = sb.toString();
            }
        }
        return r;
    }

    private void parseEvents(JsonObject item, ApiRequest r) {
        if (!item.has("event") || !item.get("event").isJsonArray()) {
            return;
        }
        for (JsonElement e : item.getAsJsonArray("event")) {
            JsonObject ev = e.getAsJsonObject();
            String listen = str(ev, "listen");
            if (!ev.has("script") || !ev.get("script").isJsonObject()) {
                continue;
            }
            JsonObject script = ev.getAsJsonObject("script");
            StringBuilder sb = new StringBuilder();
            if (script.has("exec")) {
                if (script.get("exec").isJsonArray()) {
                    for (JsonElement line : script.getAsJsonArray("exec")) {
                        sb.append(line.isJsonNull() ? "" : line.getAsString()).append("\n");
                    }
                } else if (script.get("exec").isJsonPrimitive()) {
                    sb.append(script.get("exec").getAsString());
                }
            }
            String code = sb.toString();
            if ("prerequest".equals(listen)) {
                r.preRequestScript = code;
            } else if ("test".equals(listen)) {
                r.testScript = code;
            }
        }
    }

    private static String str(JsonObject o, String key) {
        try {
            return o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsString() : "";
        } catch (Exception e) {
            return "";
        }
    }
}
