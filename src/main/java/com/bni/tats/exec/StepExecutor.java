package com.bni.tats.exec;

import com.bni.tats.model.ActionType;
import com.bni.tats.model.Browser;
import com.bni.tats.model.Step;
import com.bni.tats.report.IterationResult;
import com.bni.tats.report.StepResult;
import org.openqa.selenium.Alert;
import org.openqa.selenium.By;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.OutputType;
import org.openqa.selenium.TimeoutException;
import org.openqa.selenium.TakesScreenshot;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.Select;
import org.openqa.selenium.support.ui.WebDriverWait;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.Consumer;

/**
 * Runs the steps of a single iteration natively with Selenium, taking a screenshot
 * that documents each step. The screenshot is the step's evidence, so it is taken
 * at the point that matches the step's narration:
 * <ul>
 *   <li><b>CLICK</b> — <i>before</i> clicking (the click may navigate/transition,
 *       so we capture the page the action is performed on);</li>
 *   <li><b>SET_TEXT / SELECT</b> — <i>after</i> the value is entered (the page does
 *       not change, and this shows the entered value);</li>
 *   <li><b>OPEN</b> — <i>after</i> the page has loaded;</li>
 *   <li>on <b>failure</b> — the page at the moment of failure.</li>
 * </ul>
 * A failing step stops the iteration; the remaining steps are recorded as SKIP.
 */
public class StepExecutor {

    private static final int WAIT_SECONDS = 15;
    private static final int SHOT_WIDTH = 760;

    private final BiFunction<Browser, PromptBehaviour, WebDriver> driverFactory;

    public StepExecutor() {
        this(WebDriverFactory::create);
    }

    /** Visible for tests: supply the driver instead of building one from {@code browser}. */
    StepExecutor(BiFunction<Browser, PromptBehaviour, WebDriver> driverFactory) {
        this.driverFactory = driverFactory;
    }

    private static boolean isDialogStep(ActionType action) {
        return action == ActionType.ALERT_ACCEPT || action == ActionType.ALERT_DISMISS;
    }

    public IterationResult runOnce(List<Step> steps, Map<String, String> row, Browser browser,
                                   String shotPrefix, Path shotDir, Consumer<String> log) {
        IterationResult iter = new IterationResult();
        iter.data = row;
        long t0 = System.nanoTime();
        WebDriver driver = null;
        boolean failed = false;
        try {
            // Only leave dialogs alone when a step actually inspects one. Without a
            // dialog step the run keeps the old accept-and-carry-on behaviour exactly.
            boolean inspectsDialogs = steps.stream().anyMatch(s -> isDialogStep(s.getAction()));
            driver = driverFactory.apply(browser,
                    inspectsDialogs ? PromptBehaviour.IGNORE : PromptBehaviour.ACCEPT);
            driver.manage().window().maximize();
            WebDriverWait wait = new WebDriverWait(driver, Duration.ofSeconds(WAIT_SECONDS));

            int i = 0;
            for (Step step : steps) {
                i++;
                StepResult sr = new StepResult();
                sr.index = i;
                sr.action = step.getAction().name();
                sr.label = step.getLabel();
                sr.target = subst(step.getXpath(), row);
                sr.value = subst(step.getValue(), row);

                if (failed) {
                    sr.status = "SKIP";
                    iter.steps.add(sr);
                    continue;
                }

                long s0 = System.nanoTime();
                String shotName = shotPrefix + "_step" + i;
                try {
                    if (!isDialogStep(step.getAction())) {
                        acceptAlerts(driver); // sweep a stray dialog no step accounts for
                    }
                    switch (step.getAction()) {
                        case OPEN -> {
                            driver.get(sr.value);
                            sr.imageBase64 = screenshot(driver, shotDir, shotName); // after load
                        }
                        case CLICK -> {
                            WebElement el = wait.until(ExpectedConditions.presenceOfElementLocated(By.xpath(sr.target)));
                            scrollTo(driver, el);
                            sr.imageBase64 = screenshot(driver, shotDir, shotName); // BEFORE the click
                            try {
                                wait.until(ExpectedConditions.elementToBeClickable(By.xpath(sr.target))).click();
                            } catch (Exception ex) {
                                ((JavascriptExecutor) driver).executeScript("arguments[0].click();", el);
                            }
                        }
                        case SET_TEXT -> {
                            WebElement el = wait.until(ExpectedConditions.presenceOfElementLocated(By.xpath(sr.target)));
                            scrollTo(driver, el);
                            try {
                                el.clear();
                            } catch (Exception ignored) {
                                // some inputs reject clear(); proceed to type
                            }
                            el.sendKeys(sr.value);
                            sr.imageBase64 = screenshot(driver, shotDir, shotName); // after typing
                        }
                        case SELECT -> {
                            WebElement el = wait.until(ExpectedConditions.presenceOfElementLocated(By.xpath(sr.target)));
                            scrollTo(driver, el);
                            new Select(el).selectByValue(sr.value);
                            sr.imageBase64 = screenshot(driver, shotDir, shotName); // after select
                        }
                        case ALERT_ACCEPT, ALERT_DISMISS -> {
                            Alert alert = awaitDialog(wait, sr.value);
                            String actual = alert.getText();
                            if (!actual.trim().equals(sr.value.trim())) {
                                closeQuietly(alert, step.getAction());
                                throw new IllegalStateException("Dialog text did not match. Expected \""
                                        + sr.value.trim() + "\" but the dialog showed \"" + actual.trim() + "\"");
                            }
                            String typed = step.getPromptText();
                            if (typed != null && !typed.isEmpty()) {
                                alert.sendKeys(typed);
                            }
                            if (step.getAction() == ActionType.ALERT_DISMISS) {
                                alert.dismiss();
                            } else {
                                alert.accept();
                            }
                            sr.imageBase64 = screenshot(driver, shotDir, shotName); // dialog is gone; a native one never shows up in a screenshot anyway
                        }
                    }
                    sr.status = "PASS";
                } catch (Throwable t) {
                    sr.status = "FAIL";
                    sr.error = rootMessage(t);
                    failed = true;
                    if (iter.error == null) {
                        iter.error = "Step " + i + " (" + sr.action + "): " + sr.error;
                    }
                    if (sr.imageBase64 == null) {
                        sr.imageBase64 = screenshot(driver, shotDir, shotName + "_fail"); // evidence at failure
                    }
                }
                sr.durationMs = (System.nanoTime() - s0) / 1_000_000;
                iter.steps.add(sr);
                log.accept("  STEP " + i + " [" + sr.status + "] " + sr.action + " " + oneLine(sr.label)
                        + (sr.error != null ? " — " + sr.error : ""));
            }
        } catch (Throwable t) {
            failed = true;
            if (iter.error == null) {
                iter.error = rootMessage(t);
            }
            log.accept("  ENGINE ERROR: " + iter.error);
        } finally {
            if (driver != null) {
                try {
                    driver.quit();
                } catch (Exception ignored) {
                    // browser may already be gone
                }
            }
        }
        iter.passed = !failed;
        iter.durationMs = (System.nanoTime() - t0) / 1_000_000;
        return iter;
    }

    private static Alert awaitDialog(WebDriverWait wait, String expected) {
        try {
            return wait.until(ExpectedConditions.alertIsPresent());
        } catch (TimeoutException e) {
            throw new IllegalStateException("No dialog appeared within " + WAIT_SECONDS
                    + "s; expected one showing \"" + expected.trim() + "\"");
        }
    }

    /**
     * Close a dialog whose text did not match, the same way the step asked for. A
     * dismiss step that accepted here would answer the page's confirm() with true —
     * going through with the very action the failing step meant to cancel.
     */
    private static void closeQuietly(Alert alert, ActionType action) {
        try {
            if (action == ActionType.ALERT_DISMISS) {
                alert.dismiss();
            } else {
                alert.accept();
            }
        } catch (Exception ignored) {
            // leave it to the next step's sweep
        }
    }

    private void acceptAlerts(WebDriver driver) {
        try {
            driver.switchTo().alert().accept();
        } catch (Exception ignored) {
            // no alert present
        }
    }

    private void scrollTo(WebDriver driver, WebElement el) {
        try {
            ((JavascriptExecutor) driver).executeScript(
                    "arguments[0].scrollIntoView({block:'center', inline:'center'});", el);
            Thread.sleep(150);
        } catch (Exception ignored) {
            // best effort
        }
    }

    private String screenshot(WebDriver driver, Path shotDir, String name) {
        try {
            byte[] png = ((TakesScreenshot) driver).getScreenshotAs(OutputType.BYTES);
            byte[] scaled = scalePng(png, SHOT_WIDTH);
            try {
                Files.createDirectories(shotDir);
                Files.write(shotDir.resolve(sanitize(name) + ".png"), scaled);
            } catch (Exception ignored) {
                // disk save is best-effort; the report still embeds the image
            }
            return Base64.getEncoder().encodeToString(scaled);
        } catch (Exception e) {
            return null;
        }
    }

    private static byte[] scalePng(byte[] png, int maxWidth) {
        try {
            BufferedImage img = ImageIO.read(new ByteArrayInputStream(png));
            if (img == null || img.getWidth() <= maxWidth) {
                return png;
            }
            int w = maxWidth;
            int h = (int) ((long) img.getHeight() * maxWidth / img.getWidth());
            BufferedImage scaled = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = scaled.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(img, 0, 0, w, h, null);
            g.dispose();
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            ImageIO.write(scaled, "png", bos);
            return bos.toByteArray();
        } catch (Exception e) {
            return png;
        }
    }

    private static String subst(String s, Map<String, String> row) {
        if (s == null) {
            return "";
        }
        String out = s;
        for (Map.Entry<String, String> e : row.entrySet()) {
            out = out.replace("${" + e.getKey() + "}", e.getValue() == null ? "" : e.getValue());
        }
        return out;
    }

    private static String oneLine(String s) {
        return s == null ? "" : s.replaceAll("\\s+", " ").trim();
    }

    private static String sanitize(String s) {
        return (s == null ? "shot" : s).replaceAll("[^a-zA-Z0-9._-]", "_");
    }

    private static String rootMessage(Throwable t) {
        Throwable r = t;
        while (r.getCause() != null && r.getCause() != r) {
            r = r.getCause();
        }
        String m = r.getMessage();
        if (m == null || m.isBlank()) {
            return r.getClass().getSimpleName();
        }
        return m.split("\n", 2)[0];
    }
}
