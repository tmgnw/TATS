package com.bni.tats.persistence;

import com.bni.tats.model.Project;
import com.bni.tats.model.TestCase;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Saves/loads {@link TestCase}s as JSON under the project's {@code test-cases} folder. */
public class TestCaseStore {

    private final Project project;
    private final Gson gson = new GsonBuilder().setPrettyPrinting().create();

    public TestCaseStore(Project project) {
        this.project = project;
    }

    public void save(TestCase tc) throws IOException {
        Files.createDirectories(project.testCases());
        Files.writeString(file(tc.getName()), gson.toJson(tc), StandardCharsets.UTF_8);
    }

    public TestCase load(String name) throws IOException {
        String json = Files.readString(file(name), StandardCharsets.UTF_8);
        TestCase tc = gson.fromJson(json, TestCase.class);
        if (tc.getName() == null) {
            tc.setName(name);
        }
        if (tc.getSteps() == null) {
            tc.setSteps(new ArrayList<>());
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

    /** Rename a test case (writes the new file, removes the old one). */
    public void rename(String oldName, String newName) throws IOException {
        TestCase tc = load(oldName);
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
        return (s == null ? "test_case" : s).replaceAll("[^a-zA-Z0-9._ -]", "_").trim();
    }
}
