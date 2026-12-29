package com.bni.tats.recorder;

import com.bni.tats.model.ActionType;
import com.bni.tats.model.Browser;
import com.bni.tats.model.Step;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.openqa.selenium.By;
import org.openqa.selenium.UnexpectedAlertBehaviour;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebDriverException;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Drives {@link BrowserRecorder#poll()} by hand instead of through its scheduler, so
 * the test and the recorder never issue WebDriver commands at the same time.
 */
class BrowserRecorderDialogTest {

    private WebDriver driver;
    private final List<Step> recorded = new ArrayList<>();

    @AfterEach
    void quit() {
        if (driver != null) {
            try {
                driver.switchTo().alert().accept();
            } catch (Exception ignored) {
                // nothing open
            }
            driver.quit();
            driver = null;
        }
    }

    @Test
    void recordsAlertAsStep() {
        BrowserRecorder recorder = open("/dialogs.html");
        driver.findElement(By.id("fire-alert")).click();

        recorder.poll();
        driver.switchTo().alert().accept();
        recorder.poll(); // dialogs are emitted once the page's events have been drained

        Step dialog = onlyDialogStep();
        assertEquals(ActionType.ALERT_ACCEPT, dialog.getAction());
        assertEquals("Ditambahkan ke keranjang!", dialog.getValue());
        assertEquals("", dialog.getXpath());
    }

    @Test
    void recordsEachDialogOnce() {
        BrowserRecorder recorder = open("/dialogs.html");
        driver.findElement(By.id("fire-alert")).click();

        recorder.poll();
        recorder.poll();
        recorder.poll();
        driver.switchTo().alert().accept();
        recorder.poll();

        assertEquals(1, dialogSteps().size(), "one dialog left open must not be recorded repeatedly");
    }

    @Test
    void recordsTwoDialogsInSequence() {
        BrowserRecorder recorder = open("/dialogs.html");
        driver.findElement(By.id("fire-two")).click();

        recorder.poll();
        driver.switchTo().alert().accept();
        recorder.poll();
        driver.switchTo().alert().accept();
        recorder.poll();

        List<Step> dialogs = dialogSteps();
        assertEquals(2, dialogs.size());
        assertEquals("Pertama", dialogs.get(0).getValue());
        assertEquals("Kedua", dialogs.get(1).getValue());
    }

    @Test
    void survivesDialogClosedBetweenPolls() {
        BrowserRecorder recorder = open("/dialogs.html");
        driver.findElement(By.id("fire-alert")).click();
        driver.switchTo().alert().accept();

        recorder.poll();
        driver.findElement(By.id("fire-confirm")).click();
        driver.switchTo().alert().accept();
        recorder.poll();

        assertTrue(dialogSteps().isEmpty(), "a dialog closed before the poll cannot be recorded");
        assertTrue(recorded.stream().anyMatch(s -> s.getAction() == ActionType.CLICK),
                "the recorder must keep draining DOM events after a missed dialog");
    }

    @Test
    void recordsDialogFiredOnPageLoad() {
        BrowserRecorder recorder = open("/dialog-on-load.html");

        recorder.poll();
        driver.switchTo().alert().accept();
        recorder.poll();

        assertEquals("Selamat datang", onlyDialogStep().getValue());
    }

    @Test
    void recordsTheClickBeforeTheDialogItOpened() {
        BrowserRecorder recorder = open("/dialogs.html");
        driver.findElement(By.id("fire-alert")).click();

        recorder.poll();                        // dialog is open; the click is still queued in the page
        driver.switchTo().alert().accept();
        recorder.poll();                        // the queued click can finally be drained

        int click = indexOf(ActionType.CLICK);
        int dialog = indexOf(ActionType.ALERT_ACCEPT);
        assertTrue(click >= 0 && dialog >= 0, "both steps must be recorded: " + recorded);
        assertTrue(click < dialog,
                "the click that opened the dialog must come before it, or playback waits for a "
                        + "dialog nothing has triggered yet: " + recorded);
    }

    @Test
    void reportsAnUnusableStartUrl() {
        ChromeOptions o = new ChromeOptions();
        o.addArguments("--headless=new");
        o.setUnhandledPromptBehaviour(UnexpectedAlertBehaviour.IGNORE);
        driver = new ChromeDriver(o);
        BrowserRecorder recorder = new BrowserRecorder(Browser.CHROME, recorded::add, () -> driver);

        assertThrows(WebDriverException.class, () -> recorder.openAndInject("notaurl"),
                "a start URL the browser cannot open must reach the user, not be swallowed");
    }

    private BrowserRecorder open(String resource) {
        ChromeOptions o = new ChromeOptions();
        o.addArguments("--headless=new");
        o.setUnhandledPromptBehaviour(UnexpectedAlertBehaviour.IGNORE);
        driver = new ChromeDriver(o);

        BrowserRecorder recorder = new BrowserRecorder(Browser.CHROME, recorded::add, () -> driver);
        recorder.openAndInject(BrowserRecorderDialogTest.class.getResource(resource).toString());
        return recorder;
    }

    private int indexOf(ActionType action) {
        for (int i = 0; i < recorded.size(); i++) {
            if (recorded.get(i).getAction() == action) {
                return i;
            }
        }
        return -1;
    }

    private List<Step> dialogSteps() {
        return recorded.stream()
                .filter(s -> s.getAction() == ActionType.ALERT_ACCEPT || s.getAction() == ActionType.ALERT_DISMISS)
                .toList();
    }

    private Step onlyDialogStep() {
        List<Step> dialogs = dialogSteps();
        assertEquals(1, dialogs.size(), "expected exactly one dialog step, got " + recorded);
        return dialogs.get(0);
    }
}
