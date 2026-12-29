package com.bni.tats.exec;

import com.bni.tats.model.ActionType;
import com.bni.tats.model.Browser;
import com.bni.tats.model.Step;
import com.bni.tats.report.IterationResult;
import com.bni.tats.report.StepResult;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.TakesScreenshot;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Playback must verify a dialog's text rather than swallow the dialog, while a
 *  recording that has no dialog steps keeps behaving exactly as it did before. */
class StepExecutorDialogTest {

    @TempDir
    Path shots;

    private final List<PromptBehaviour> behavioursUsed = new ArrayList<>();
    private boolean keepDriverOpen;
    private WebDriver lastDriver;

    @org.junit.jupiter.api.AfterEach
    void closeKeptDriver() {
        if (lastDriver != null) {
            try {
                lastDriver.quit();
            } catch (Exception ignored) {
                // already gone
            }
            lastDriver = null;
        }
    }

    @Test
    void passesWhenDialogTextMatches() {
        IterationResult r = run(
                open(), click("fire-alert"),
                dialog(ActionType.ALERT_ACCEPT, "Ditambahkan ke keranjang!", null));

        assertAllPassed(r);
    }

    @Test
    void passesWhenOnlyWhitespaceDiffers() {
        IterationResult r = run(
                open(), click("fire-alert"),
                dialog(ActionType.ALERT_ACCEPT, "  Ditambahkan ke keranjang!  ", null));

        assertAllPassed(r);
    }

    @Test
    void failsWhenDialogTextDiffers() {
        IterationResult r = run(
                open(), click("fire-alert"),
                dialog(ActionType.ALERT_ACCEPT, "Gagal menambahkan", null));

        StepResult last = r.steps.get(2);
        assertEquals("FAIL", last.status);
        assertTrue(last.error.contains("Gagal menambahkan"), "error should name the expected text: " + last.error);
        assertTrue(last.error.contains("Ditambahkan ke keranjang!"), "error should name the actual text: " + last.error);
    }

    @Test
    void failsWhenNoDialogAppears() {
        IterationResult r = run(open(), dialog(ActionType.ALERT_ACCEPT, "Ditambahkan ke keranjang!", null));

        StepResult last = r.steps.get(1);
        assertEquals("FAIL", last.status);
        assertTrue(last.error.toLowerCase().contains("dialog"), "error should say no dialog appeared: " + last.error);
    }

    @Test
    void dismissesConfirm() {
        IterationResult r = run(
                open(), click("fire-confirm"),
                dialog(ActionType.ALERT_DISMISS, "Hapus item ini?", null),
                clickXpath("//*[@id='result' and text()='false']"));

        assertAllPassed(r);
    }

    @Test
    void sendsPromptText() {
        IterationResult r = run(
                open(), click("fire-prompt"),
                dialog(ActionType.ALERT_ACCEPT, "Masukkan kode kupon", "KUPON10"),
                clickXpath("//*[@id='result' and text()='KUPON10']"));

        assertAllPassed(r);
    }

    @Test
    void oldRecordingOnAlertPageStillPasses() {
        IterationResult r = run(open(), click("fire-alert"));

        assertAllPassed(r);
        assertEquals(List.of(PromptBehaviour.ACCEPT), behavioursUsed,
                "a recording without dialog steps must keep the old accept-and-carry-on behaviour");
    }

    @Test
    void aTestCaseWithDialogStepsAsksTheDriverToLeaveDialogsAlone() {
        run(open(), click("fire-alert"), dialog(ActionType.ALERT_ACCEPT, "Ditambahkan ke keranjang!", null));

        assertEquals(List.of(PromptBehaviour.IGNORE), behavioursUsed);
    }

    @Test
    void aFailingDismissDoesNotAnswerThePageWithTrue() {
        keepDriverOpen = true;

        IterationResult r = run(
                open(), click("fire-confirm"),
                dialog(ActionType.ALERT_DISMISS, "Teks yang salah", null));

        assertEquals("FAIL", r.steps.get(2).status);
        assertEquals("false", lastDriver.findElement(org.openqa.selenium.By.id("result")).getText(),
                "a dismiss step that fails must still cancel, not confirm the page's action");
    }

    // --- helpers -------------------------------------------------------------

    private IterationResult run(Step... steps) {
        StepExecutor exec = new StepExecutor((browser, prompts) -> {
            behavioursUsed.add(prompts);
            ChromeOptions o = new ChromeOptions();
            o.addArguments("--headless=new");
            o.setUnhandledPromptBehaviour(
                    prompts == PromptBehaviour.IGNORE
                            ? org.openqa.selenium.UnexpectedAlertBehaviour.IGNORE
                            : org.openqa.selenium.UnexpectedAlertBehaviour.ACCEPT);
            WebDriver real = new ChromeDriver(o);
            if (!keepDriverOpen) {
                return real;
            }
            lastDriver = real;
            return surviveQuit(real);
        });
        return exec.runOnce(List.of(steps), Map.of(), Browser.CHROME, "t", shots, msg -> { });
    }

    /** A driver whose quit() is ignored, so a test can inspect the page after the run. */
    private static WebDriver surviveQuit(WebDriver real) {
        return (WebDriver) Proxy.newProxyInstance(
                StepExecutorDialogTest.class.getClassLoader(),
                new Class<?>[]{WebDriver.class, JavascriptExecutor.class, TakesScreenshot.class},
                (proxy, method, args) -> {
                    if ("quit".equals(method.getName())) {
                        return null;
                    }
                    try {
                        return method.invoke(real, args);
                    } catch (InvocationTargetException e) {
                        throw e.getCause();
                    }
                });
    }

    private static void assertAllPassed(IterationResult r) {
        for (StepResult s : r.steps) {
            assertEquals("PASS", s.status,
                    "step " + s.index + " (" + s.action + ") failed: " + s.error);
        }
        assertTrue(r.passed);
    }

    private static Step open() {
        return new Step(ActionType.OPEN, "", fixtureUrl(), "Open fixture");
    }

    private static Step click(String id) {
        return new Step(ActionType.CLICK, "//*[@id='" + id + "']", "", id);
    }

    private static Step clickXpath(String xpath) {
        return new Step(ActionType.CLICK, xpath, "", "assert");
    }

    private static Step dialog(ActionType action, String expectedText, String promptText) {
        Step s = new Step(action, "", expectedText, "Dialog: " + expectedText);
        s.setPromptText(promptText);
        return s;
    }

    private static String fixtureUrl() {
        return StepExecutorDialogTest.class.getResource("/dialogs.html").toString();
    }
}
