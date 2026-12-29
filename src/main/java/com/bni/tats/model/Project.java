package com.bni.tats.model;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * A TATS project (à la Katalon): a self-contained folder holding its own test
 * cases, suites, data files, reports and scripts, so projects never collide.
 * The descriptor fields (name/type/description) are persisted as JSON; {@code root}
 * is the on-disk location and is set when the project is created/opened.
 */
public class Project {
    private String name;
    private ProjectType type = ProjectType.WEB;
    private String description;
    private String apiCollectionPath;   // API projects: imported Postman collection
    private String apiEnvironmentPath;  // API projects: imported Postman environment
    private transient Path root;

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public ProjectType getType() {
        return type;
    }

    public void setType(ProjectType type) {
        this.type = type;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getApiCollectionPath() {
        return apiCollectionPath;
    }

    public void setApiCollectionPath(String apiCollectionPath) {
        this.apiCollectionPath = apiCollectionPath;
    }

    public String getApiEnvironmentPath() {
        return apiEnvironmentPath;
    }

    public void setApiEnvironmentPath(String apiEnvironmentPath) {
        this.apiEnvironmentPath = apiEnvironmentPath;
    }

    public Path getRoot() {
        return root;
    }

    public void setRoot(Path root) {
        this.root = root;
    }

    public Path testCases() {
        return root.resolve("test-cases");
    }

    public Path testSuites() {
        return root.resolve("test-suites");
    }

    public Path dataFiles() {
        return root.resolve("data-files");
    }

    public Path reports() {
        return root.resolve("reports");
    }

    public Path scripts() {
        return root.resolve("scripts");
    }

    /** Create the project's subfolders if missing. Safe to call repeatedly. */
    public void ensureDirs() throws IOException {
        Files.createDirectories(testCases());
        Files.createDirectories(testSuites());
        Files.createDirectories(dataFiles());
        Files.createDirectories(reports());
        Files.createDirectories(scripts());
    }
}
