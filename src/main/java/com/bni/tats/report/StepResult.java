package com.bni.tats.report;

/** Result of executing a single step, with a screenshot taken afterwards. */
public class StepResult {
    public int index;            // 1-based within the iteration
    public String action;        // OPEN / CLICK / SET_TEXT / SELECT
    public String label;         // human-readable description
    public String target;        // resolved XPath (after data substitution)
    public String value;         // resolved value (after data substitution)
    public String status;        // PASS | FAIL | SKIP
    public String error;         // null unless FAIL
    public long durationMs;
    public String imageBase64;   // PNG screenshot as base64 (null for SKIP)
}
