package com.bni.tats.report;

import java.util.ArrayList;
import java.util.List;

/**
 * Top-level report. A single test-case run is represented as a suite with one
 * {@link RunReport}; a test-suite run holds one RunReport per test case.
 */
public class SuiteReport {
    public String name;
    public String startedAt;
    public String browser;         // browser used for the run (display name)
    public long totalDurationMs;
    public boolean suite;          // true if this represents a multi-test-case suite
    public List<RunReport> reports = new ArrayList<>();

    public int totalTestCases() {
        return reports.size();
    }

    public int passedTestCases() {
        int n = 0;
        for (RunReport r : reports) {
            if (r.passed()) {
                n++;
            }
        }
        return n;
    }

    public boolean allPassed() {
        return totalTestCases() > 0 && passedTestCases() == totalTestCases();
    }
}
