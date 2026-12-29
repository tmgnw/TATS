package com.bni.tats.exec;

import com.bni.tats.model.ApiItem;
import com.bni.tats.report.IterationResult;
import com.bni.tats.report.RunReport;
import com.bni.tats.report.StepResult;
import com.bni.tats.report.SuiteReport;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** Runs every request in a Postman collection (depth-first) and builds a report. */
public class ApiRunner {

    private final ApiExecutor executor = new ApiExecutor();

    public SuiteReport run(String collectionName, List<ApiItem> items, Map<String, String> vars,
                           String startedAt, Consumer<String> log) {
        List<ApiItem> requests = new ArrayList<>();
        flatten(items, requests);

        SuiteReport suite = new SuiteReport();
        suite.name = collectionName;
        suite.startedAt = startedAt;
        suite.suite = true; // each request becomes its own row in the summary (Postman-style)

        long t0 = System.nanoTime();
        int i = 0;
        for (ApiItem item : requests) {
            i++;
            ApiExecutor.Result res = executor.send(item.request, vars);

            StepResult sr = new StepResult();
            sr.index = 1;
            sr.action = "REQUEST";
            sr.label = item.name;
            sr.target = res.method + " " + res.resolvedUrl;
            sr.value = res.ok ? (res.status + " · " + res.timeMs + " ms")
                    : ((res.error == null ? "FAILED" : res.error) + " · " + res.timeMs + " ms");
            sr.status = res.ok ? "PASS" : "FAIL";
            if (!res.ok) {
                String snippet = res.body == null ? "" : res.body.replaceAll("\\s+", " ").trim();
                if (snippet.length() > 300) {
                    snippet = snippet.substring(0, 300) + "…";
                }
                sr.error = (res.error == null ? "failed" : res.error) + (snippet.isEmpty() ? "" : " — " + snippet);
            }
            sr.durationMs = res.timeMs;

            IterationResult iter = new IterationResult();
            iter.index = 1;
            iter.passed = res.ok;
            iter.attempts = 1;
            iter.durationMs = res.timeMs;
            iter.error = sr.error;
            iter.steps.add(sr);

            RunReport rr = new RunReport();
            rr.testCaseName = item.name;
            rr.totalDurationMs = res.timeMs;
            rr.iterations.add(iter);
            suite.reports.add(rr);

            log.accept("  " + i + ". [" + sr.status + "] " + res.method + " " + item.name + " — " + sr.value);
        }
        suite.totalDurationMs = (System.nanoTime() - t0) / 1_000_000;
        return suite;
    }

    public static void flatten(List<ApiItem> items, List<ApiItem> out) {
        if (items == null) {
            return;
        }
        for (ApiItem it : items) {
            if (it.folder) {
                flatten(it.children, out);
            } else if (it.request != null) {
                out.add(it);
            }
        }
    }
}
