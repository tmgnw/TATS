package com.bni.tats.report;

import java.util.ArrayList;
import java.util.List;

/** Result of running one test case (one or more data iterations). */
public class RunReport {
    public String testCaseName;
    public String startedAt;       // human-readable timestamp (optional)
    public long totalDurationMs;
    public List<IterationResult> iterations = new ArrayList<>();

    public int total() {
        return iterations.size();
    }

    public int passedCount() {
        int n = 0;
        for (IterationResult it : iterations) {
            if (it.passed) {
                n++;
            }
        }
        return n;
    }

    /** A test case passes only when every iteration passed. */
    public boolean passed() {
        return total() > 0 && passedCount() == total();
    }
}
