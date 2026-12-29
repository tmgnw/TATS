package com.bni.tats.recorder;

import com.bni.tats.exec.PromptBehaviour;
import com.bni.tats.exec.WebDriverFactory;
import com.bni.tats.model.ActionType;
import com.bni.tats.model.Browser;
import com.bni.tats.model.Step;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.WebDriver;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Drives Chrome via Selenium for recording. Injects {@code recorder.js} into every
 * page, then polls {@code window.__recorder.events} on a background thread and turns
 * each captured browser event into a {@link Step} delivered through {@code onStep}.
 */
public class BrowserRecorder {

    private static final String DRAIN_JS =
            "var e = (window.__recorder && window.__recorder.events) ? window.__recorder.events : [];" +
            "if (window.__recorder) { window.__recorder.events = []; }" +
            "return e;";

    private final Consumer<Step> onStep;
    private final Browser browser;
    private final String recorderJs;

    private volatile WebDriver driver;
    private volatile boolean recording;
    private ScheduledExecutorService poller;

    public BrowserRecorder(Browser browser, Consumer<Step> onStep) {
        this.browser = browser;
        this.onStep = onStep;
        this.recorderJs = loadResource("/recorder.js");
    }

    /** Launch the chosen browser, navigate to {@code url} (if any) and capture events. */
    public void start(String url) {
        driver = WebDriverFactory.create(browser, PromptBehaviour.IGNORE);
        driver.manage().window().maximize();

        if (url != null && !url.isBlank() && !url.trim().equals("https://")) {
            driver.get(url.trim());
            onStep.accept(new Step(ActionType.OPEN, "", url.trim(), "Open " + url.trim()));
        }
        injectRecorder();

        recording = true;
        poller = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "recorder-poller");
            t.setDaemon(true);
            return t;
        });
        poller.scheduleWithFixedDelay(this::poll, 300, 300, TimeUnit.MILLISECONDS);
    }

    public boolean isRecording() {
        return recording;
    }

    /** Drain captured events from the page. Runs sequentially on the poller thread. */
    private void poll() {
        if (!recording) {
            return;
        }
        WebDriver d = driver;
        if (d == null) {
            return;
        }
        try {
            ensureInjected(d);
            Object raw = ((JavascriptExecutor) d).executeScript(DRAIN_JS);
            if (raw instanceof List<?> events) {
                for (Object o : events) {
                    if (o instanceof Map<?, ?> m) {
                        emit(m);
                    }
                }
            }
        } catch (Exception ex) {
            // Page is probably mid-navigation; the next poll will recover.
        }
    }

    private void emit(Map<?, ?> m) {
        ActionType action;
        try {
            action = ActionType.valueOf(str(m.get("action")));
        } catch (IllegalArgumentException ignored) {
            return; // unknown action type
        }
        Step step = new Step(action, str(m.get("xpath")), str(m.get("value")), str(m.get("label")));
        onStep.accept(step);
    }

    private void ensureInjected(WebDriver d) {
        try {
            Object installed = ((JavascriptExecutor) d).executeScript("return !!window.__recorderInstalled;");
            if (!Boolean.TRUE.equals(installed)) {
                injectRecorder();
            }
        } catch (Exception ignored) {
            // ignore transient errors during navigation
        }
    }

    private void injectRecorder() {
        WebDriver d = driver;
        if (d != null) {
            ((JavascriptExecutor) d).executeScript(recorderJs);
        }
    }

    /** Stop polling and close the browser. Safe to call once after {@link #start}. */
    public synchronized void stop() {
        recording = false;
        if (poller != null) {
            poller.shutdown();
            try {
                poller.awaitTermination(3, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            poller = null;
        }
        WebDriver d = driver;
        if (d != null) {
            try {
                d.quit();
            } catch (Exception ignored) {
                // browser may already be gone
            }
            driver = null;
        }
    }

    private static String str(Object o) {
        return o == null ? "" : o.toString();
    }

    private static String loadResource(String path) {
        try (InputStream in = BrowserRecorder.class.getResourceAsStream(path)) {
            if (in == null) {
                throw new IllegalStateException("Resource not found on classpath: " + path);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new RuntimeException("Failed to load " + path, e);
        }
    }
}
