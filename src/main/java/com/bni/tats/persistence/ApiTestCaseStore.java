package com.bni.tats.persistence;

import com.bni.tats.model.ApiTestCase;
import com.bni.tats.model.Project;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Saves/loads API {@link ApiTestCase}s as JSON under the project's {@code test-cases} folder. */
public class ApiTestCaseStore {

    private final Project project;
    private final Gson gson = new GsonBuilder().setPrettyPrinting().create();

    public ApiTestCaseStore(Project project) {
        this.project = project;
    }

    public void save(ApiTestCase tc) throws IOException {
        Files.createDirectories(project.testCases());
        Files.writeString(file(tc.getName()), gson.toJson(tc), StandardCharsets.UTF_8);
    }

    public ApiTestCase load(String name) throws IOException {
        ApiTestCase tc = gson.fromJson(Files.readString(file(name), StandardCharsets.UTF_8), ApiTestCase.class);
        if (tc.getName() == null) {
            tc.setName(name);
        }
        if (tc.getRequest() == null) {
            tc.setRequest(new com.bni.tats.model.ApiRequest());
        }
        return tc;
    }

    public List<String> list() throws IOException {
        Path dir = project.testCases();
        if (!Files.isDirectory(dir)) {
            return List.of();
        }
        try (Stream<Path> s = Files.list(dir)) {
            return s.filter(p -> p.toString().endsWith(".json"))
                    .map(p -> p.getFileName().toString().replaceAll("\\.json$", ""))
                    .sorted()
                    .collect(Collectors.toList());
        }
    }

    public void delete(String name) throws IOException {
        Files.deleteIfExists(file(name));
    }

    public boolean exists(String name) {
        return Files.exists(file(name));
    }

    public void rename(String oldName, String newName) throws IOException {
        ApiTestCase tc = load(oldName);
        tc.setName(newName);
        Path oldFile = file(oldName);
        Path newFile = file(newName);
        Files.writeString(newFile, gson.toJson(tc), StandardCharsets.UTF_8);
        if (!oldFile.equals(newFile)) {
            Files.deleteIfExists(oldFile);
        }
    }

    private Path file(String name) {
        return project.testCases().resolve(sanitize(name) + ".json");
    }

    private static String sanitize(String s) {
        return (s == null ? "api_test_case" : s).replaceAll("[^a-zA-Z0-9._ -]", "_").trim();
    }
}
