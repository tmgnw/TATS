package com.bni.tats.report;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Outcome of one execution (one data row, or a single run when there is no data). */
public class IterationResult {
    public int index;                 // 1-based
    public Map<String, String> data;  // the data row used (empty when no data file)
    public boolean passed;
    public int attempts;
    public String error;              // first failing step's error, null when passed
    public long durationMs;
    public List<StepResult> steps = new ArrayList<>();
}
