package com.bni.tats.recorder;

import com.bni.tats.exec.PromptBehaviour;
import com.bni.tats.exec.WebDriverFactory;
import com.bni.tats.model.ActionType;
import com.bni.tats.model.Browser;
import com.bni.tats.model.Step;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.NoAlertPresentException;
import org.openqa.selenium.UnhandledAlertException;
import org.openqa.selenium.WebDriver;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Supplier;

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
    private final String recorderJs;
    private final Supplier<WebDriver> driverFactory;

    private volatile WebDriver driver;
    private volatile boolean recording;
    private ScheduledExecutorService poller;
    /** Text of the dialog seen by the previous poll, so one dialog yields one step. */
    private String lastSeenDialog;
    /** Dialogs seen but not yet emitted; see {@link #poll()} for why they wait. */
    private final List<String> queuedDialogs = new ArrayList<>();

    public BrowserRecorder(Browser browser, Consumer<Step> onStep) {
        this(browser, onStep, () -> WebDriverFactory.create(browser, PromptBehaviour.IGNORE));
    }

    /** Visible for tests: supply the driver instead of building one from {@code browser}. */
    BrowserRecorder(Browser browser, Consumer<Step> onStep, Supplier<WebDriver> driverFactory) {
        this.onStep = onStep;
        this.driverFactory = driverFactory;
        this.recorderJs = loadResource("/recorder.js");
    }

    /** Launch the chosen browser, navigate to {@code url} (if any) and capture events. */
    public void start(String url) {
        openAndInject(url);
        startPolling();
    }

    /**
     * Open the browser on {@code url} and inject the page recorder, without starting
     * the background poller. A dialog fired during load blocks injection; the first
     * poll that finds no dialog retries it.
     */
    void openAndInject(String url) {
        driver = driverFactory.get();
        quietly(() -> driver.manage().window().maximize());

        if (url != null && !url.isBlank() && !url.trim().equals("https://")) {
            String target = url.trim();
            navigate(target);
            onStep.accept(new Step(ActionType.OPEN, "", target, "Open " + target));
        }
        quietly(this::injectRecorder);
        recording = true;
    }

    void startPolling() {
        poller = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "recorder-poller");
            t.setDaemon(true);
            return t;
        });
        poller.scheduleWithFixedDelay(this::poll, 300, 300, TimeUnit.MILLISECONDS);
    }

    /**
     * Navigate, tolerating only the one failure this class causes itself: a dialog
     * fired during load leaves a prompt open, which {@code poll()} then records.
     * Everything else — a URL the browser rejects, a browser that will not drive —
     * propagates, so the user sees it instead of recording against a blank page.
     */
    private void navigate(String target) {
        try {
            driver.get(target);
        } catch (UnhandledAlertException ignored) {
            // a dialog opened while the page was loading
        }
    }

    private static void quietly(Runnable action) {
        try {
            action.run();
        } catch (Exception ignored) {
            // a dialog may be open, or the page may be mid-navigation
        }
    }

    public boolean isRecording() {
        return recording;
    }

    /**
     * Record an open native dialog, otherwise drain captured DOM events. Runs
     * sequentially on the poller thread.
     *
     * <p>A dialog is noticed first and alone: every WebDriver command other than the
     * alert API fails while one is open, and issuing one would discard the dialog
     * before the user has answered it. The dialog is left open — the user closes it —
     * and {@code lastSeenDialog} keeps one dialog from being queued on every poll.
     *
     * <p>A noticed dialog is <em>queued</em>, not emitted. The click that opened it is
     * still sitting in the page's event buffer, unreachable until the dialog closes.
     * Emitting straight away would put the dialog ahead of its own cause, and playback
     * would then wait for a dialog nothing has triggered yet. So the queue is flushed
     * only after the buffer has been drained.
     */
    void poll() {
        if (!recording) {
            return;
        }
        WebDriver d = driver;
        if (d == null) {
            return;
        }

        String dialog = dialogTextOrNull(d);
        if (dialog != null) {
            if (!dialog.equals(lastSeenDialog)) {
                lastSeenDialog = dialog;
                queuedDialogs.add(dialog);
            }
            return;
        }
        lastSeenDialog = null;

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
            return; // page mid-navigation: keep the queue, the next poll will recover
        }
        flushDialogs();
    }

    private void flushDialogs() {
        for (String text : queuedDialogs) {
            onStep.accept(new Step(ActionType.ALERT_ACCEPT, "", text, "Dialog: " + text));
        }
        queuedDialogs.clear();
    }

    private static String dialogTextOrNull(WebDriver d) {
        try {
            return d.switchTo().alert().getText();
        } catch (NoAlertPresentException e) {
            return null;
        } catch (Exception e) {
            return null; // driver not ready, or the dialog vanished mid-read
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
        flushDialogs(); // a dialog queued but never flushed is one the user saw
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
