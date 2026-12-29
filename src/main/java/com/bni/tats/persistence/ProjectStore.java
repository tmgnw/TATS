package com.bni.tats.persistence;

import com.bni.tats.model.Project;
import com.bni.tats.model.ProjectType;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** Creates and opens {@link Project}s on disk (descriptor + folder structure). */
public class ProjectStore {

    public static final String DESCRIPTOR = "project.tats.json";

    private final Gson gson = new GsonBuilder().setPrettyPrinting().create();

    /** Create a new project at {@code location/<name>} and write its descriptor. */
    public Project create(Path location, String name, ProjectType type, String description) throws IOException {
        Path root = location.resolve(sanitize(name));
        Files.createDirectories(root);
        Project p = new Project();
        p.setName(name);
        p.setType(type);
        p.setDescription(description);
        p.setRoot(root);
        Files.writeString(root.resolve(DESCRIPTOR), gson.toJson(p), StandardCharsets.UTF_8);
        p.ensureDirs();
        return p;
    }

    /** Open an existing project folder (must contain the descriptor). */
    public Project open(Path root) throws IOException {
        Project p = gson.fromJson(Files.readString(root.resolve(DESCRIPTOR), StandardCharsets.UTF_8), Project.class);
        if (p == null) {
            p = new Project();
        }
        if (p.getName() == null) {
            p.setName(root.getFileName().toString());
        }
        if (p.getType() == null) {
            p.setType(ProjectType.WEB);
        }
        p.setRoot(root);
        p.ensureDirs();
        return p;
    }

    /** Rewrite a project's descriptor (e.g. after changing its API collection path). */
    public void save(Project p) throws IOException {
        if (p.getRoot() != null) {
            Files.writeString(p.getRoot().resolve(DESCRIPTOR), gson.toJson(p), StandardCharsets.UTF_8);
        }
    }

    public boolean isProjectDir(Path dir) {
        return dir != null && Files.isRegularFile(dir.resolve(DESCRIPTOR));
    }

    private static String sanitize(String s) {
        return (s == null ? "project" : s).replaceAll("[^a-zA-Z0-9._ -]", "_").trim();
    }
}
