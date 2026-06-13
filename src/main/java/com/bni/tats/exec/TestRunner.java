package com.bni.tats.exec;

import com.bni.tats.data.ExcelDataReader;
import com.bni.tats.model.Browser;
import com.bni.tats.model.Step;
import com.bni.tats.model.TestCase;
import com.bni.tats.report.IterationResult;
import com.bni.tats.report.RunReport;
import com.bni.tats.report.SuiteReport;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** Orchestrates per-step execution for a single test case or a whole suite. */
public class TestRunner {

    private final StepExecutor executor = new StepExecutor();
    private final ExcelDataReader excel = new ExcelDataReader();

    public RunReport runTestCase(String name, List<Step> steps, String dataFilePath, String dataSheet,
                                 Browser browser, int retries, Path shotDir, Consumer<String> log) {
        RunReport report = new RunReport();
        report.testCaseName = name;
        long t0 = System.nanoTime();

        List<Map<String, String>> rows = loadRows(dataFilePath, dataSheet, log);
        int idx = 0;
        for (Map<String, String> row : rows) {
            idx++;
            log.accept("-- Iteration " + idx + "/" + rows.size() + (row.isEmpty() ? "" : "  data=" + row) + " --");
            IterationResult last = null;
            boolean passed = false;
            int attempt = 0;
            for (attempt = 1; attempt <= Math.max(1, retries); attempt++) {
                if (retries > 1) {
                    log.accept("  attempt " + attempt + "/" + retries);
                }
                String prefix = sanitize(name) + "_iter" + idx + "_try" + attempt;
                last = executor.runOnce(steps, row, browser, prefix, shotDir, log);
                if (last.passed) {
                    passed = true;
                    break;
                }
            }
            last.index = idx;
            last.data = row;
            last.attempts = passed ? attempt : Math.max(1, retries);
            report.iterations.add(last);
        }
        report.totalDurationMs = (System.nanoTime() - t0) / 1_000_000;
        return report;
    }

    public SuiteReport runSuite(String suiteName, List<TestCase> testCases, Browser browser, int retries,
                                Path shotDir, String startedAt, Consumer<String> log) {
        SuiteReport suite = new SuiteReport();
        suite.name = suiteName;
        suite.startedAt = startedAt;
        suite.suite = true;
        long t0 = System.nanoTime();
        for (TestCase tc : testCases) {
            log.accept("");
            log.accept("==== Test Case: " + tc.getName() + " ====");
            RunReport r = runTestCase(tc.getName(), tc.getSteps(), tc.getDataFilePath(),
                    tc.getDataSheet(), browser, retries, shotDir, log);
            suite.reports.add(r);
        }
        suite.totalDurationMs = (System.nanoTime() - t0) / 1_000_000;
        return suite;
    }

    private List<Map<String, String>> loadRows(String dataFilePath, String dataSheet, Consumer<String> log) {
        if (dataFilePath == null || dataFilePath.isBlank()) {
            return singleEmptyRow();
        }
        try {
            ExcelDataReader.Data d = excel.read(Paths.get(dataFilePath), dataSheet);
            if (d.rows.isEmpty()) {
                log.accept("  (data file has no rows — running once without data)");
                return singleEmptyRow();
            }
            log.accept("  data-driven: " + d.rows.size() + " row(s) from " + Paths.get(dataFilePath).getFileName());
            return d.rows;
        } catch (Exception e) {
            log.accept("  data read failed (" + e.getMessage() + ") — running once without data");
            return singleEmptyRow();
        }
    }

    private static List<Map<String, String>> singleEmptyRow() {
        List<Map<String, String>> single = new ArrayList<>();
        single.add(Map.of());
        return single;
    }

    private static String sanitize(String s) {
        return (s == null ? "tc" : s).replaceAll("[^a-zA-Z0-9._-]", "_");
    }
}
