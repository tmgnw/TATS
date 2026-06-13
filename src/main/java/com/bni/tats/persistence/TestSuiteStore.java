package com.bni.tats.persistence;

import com.bni.tats.model.Project;
import com.bni.tats.model.TestSuite;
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

/** Saves/loads {@link TestSuite}s as JSON under the project's {@code test-suites} folder. */
public class TestSuiteStore {

    private final Project project;
    private final Gson gson = new GsonBuilder().setPrettyPrinting().create();

    public TestSuiteStore(Project project) {
        this.project = project;
    }

    public void save(TestSuite ts) throws IOException {
        Files.createDirectories(project.testSuites());
        Files.writeString(file(ts.getName()), gson.toJson(ts), StandardCharsets.UTF_8);
    }

    public TestSuite load(String name) throws IOException {
        TestSuite ts = gson.fromJson(Files.readString(file(name), StandardCharsets.UTF_8), TestSuite.class);
        if (ts.getName() == null) {
            ts.setName(name);
        }
        if (ts.getTestCaseNames() == null) {
            ts.setTestCaseNames(new ArrayList<>());
        }
        return ts;
    }

    public List<String> list() throws IOException {
        Path dir = project.testSuites();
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

    private Path file(String name) {
        return project.testSuites().resolve(sanitize(name) + ".json");
    }

    private static String sanitize(String s) {
        return (s == null ? "test_suite" : s).replaceAll("[^a-zA-Z0-9._ -]", "_").trim();
    }
}
