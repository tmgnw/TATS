package com.bni.tats.persistence;

import com.google.gson.Gson;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Tracks recently opened projects in {@code ~/.tats/recent.json} (app-level).
 * Shows at most the {@value #MAX_SHOWN} most recently opened projects, and drops
 * any project not opened within the last month (or whose folder no longer exists).
 */
public class RecentProjects {

    private static final Path DIR = Paths.get(System.getProperty("user.home"), ".tats");
    private static final Path FILE = DIR.resolve("recent.json");
    private static final int MAX_SHOWN = 5;
    private static final long EXPIRY_MS = 30L * 24 * 60 * 60 * 1000; // ~1 month

    private final Gson gson = new Gson();

    /** One recent entry: a project folder and when it was last opened (epoch millis). */
    private static class Entry {
        String path;
        long lastOpened;

        Entry() {
        }

        Entry(String path, long lastOpened) {
            this.path = path;
            this.lastOpened = lastOpened;
        }
    }

    /** Recent project folders, most-recent first, pruned to the rules above. */
    public List<String> list() {
        List<String> out = new ArrayList<>();
        for (Entry e : prune(loadAll())) {
            out.add(e.path);
        }
        return out;
    }

    /** Record that {@code path} was just opened. */
    public void add(String path) {
        try {
            List<Entry> all = loadAll();
            all.removeIf(e -> e.path != null && e.path.equals(path));
            all.add(new Entry(path, System.currentTimeMillis()));
            List<Entry> pruned = prune(all);
            Files.createDirectories(DIR);
            Files.writeString(FILE, gson.toJson(pruned), StandardCharsets.UTF_8);
        } catch (Exception ignored) {
            // best effort
        }
    }

    private List<Entry> loadAll() {
        try {
            if (!Files.exists(FILE)) {
                return new ArrayList<>();
            }
            String json = Files.readString(FILE, StandardCharsets.UTF_8);
            try {
                Entry[] arr = gson.fromJson(json, Entry[].class);
                if (arr != null) {
                    List<Entry> out = new ArrayList<>();
                    for (Entry e : arr) {
                        if (e != null && e.path != null) {
                            out.add(e);
                        }
                    }
                    return out;
                }
            } catch (Exception legacy) {
                // older format was a plain array of paths — migrate, treating them as just opened
                String[] paths = gson.fromJson(json, String[].class);
                List<Entry> out = new ArrayList<>();
                long now = System.currentTimeMillis();
                if (paths != null) {
                    for (String p : paths) {
                        if (p != null) {
                            out.add(new Entry(p, now));
                        }
                    }
                }
                return out;
            }
        } catch (Exception ignored) {
            // corrupt/missing -> empty
        }
        return new ArrayList<>();
    }

    /** Most-recent-first, drop expired/missing/duplicates, cap to {@value #MAX_SHOWN}. */
    private List<Entry> prune(List<Entry> all) {
        long cutoff = System.currentTimeMillis() - EXPIRY_MS;
        all.sort((a, b) -> Long.compare(b.lastOpened, a.lastOpened));
        List<Entry> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (Entry e : all) {
            if (e == null || e.path == null) {
                continue;
            }
            if (e.lastOpened < cutoff) {
                continue; // not opened within the last month
            }
            if (!Files.isDirectory(Paths.get(e.path))) {
                continue; // project folder no longer exists
            }
            if (!seen.add(e.path)) {
                continue; // duplicate
            }
            out.add(e);
            if (out.size() >= MAX_SHOWN) {
                break;
            }
        }
        return out;
    }
}
