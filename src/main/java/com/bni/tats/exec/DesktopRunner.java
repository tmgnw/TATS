package com.bni.tats.exec;

import com.bni.tats.model.Step;
import com.bni.tats.model.TestCase;
import com.bni.tats.report.IterationResult;
import com.bni.tats.report.RunReport;
import com.bni.tats.report.SuiteReport;

import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;

/** Orchestrates desktop test-case / suite runs (single iteration, with retries). */
public class DesktopRunner {

    private final DesktopExecutor executor = new DesktopExecutor();

    public RunReport runTestCase(String name, List<Step> steps, int retries, Path shotDir, Consumer<String> log) {
        RunReport report = new RunReport();
        report.testCaseName = name;
        long t0 = System.nanoTime();

        IterationResult last = null;
        boolean passed = false;
        int attempt = 0;
        for (attempt = 1; attempt <= Math.max(1, retries); attempt++) {
            if (retries > 1) {
                log.accept("  attempt " + attempt + "/" + retries);
            }
            last = executor.runOnce(steps, sanitize(name) + "_try" + attempt, shotDir, log);
            if (last.passed) {
                passed = true;
                break;
            }
        }
        last.index = 1;
        last.attempts = passed ? attempt : Math.max(1, retries);
        report.iterations.add(last);
        report.totalDurationMs = (System.nanoTime() - t0) / 1_000_000;
        return report;
    }

    public SuiteReport runSuite(String suiteName, List<TestCase> testCases, int retries,
                                Path shotDir, String startedAt, Consumer<String> log) {
        SuiteReport suite = new SuiteReport();
        suite.name = suiteName;
        suite.startedAt = startedAt;
        suite.suite = true;
        long t0 = System.nanoTime();
        for (TestCase tc : testCases) {
            log.accept("");
            log.accept("==== Test Case: " + tc.getName() + " ====");
            suite.reports.add(runTestCase(tc.getName(), tc.getSteps(), retries, shotDir, log));
        }
        suite.totalDurationMs = (System.nanoTime() - t0) / 1_000_000;
        return suite;
    }

    private static String sanitize(String s) {
        return (s == null ? "tc" : s).replaceAll("[^a-zA-Z0-9._-]", "_");
    }
}
