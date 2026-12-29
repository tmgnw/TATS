package com.bni.tats.exec;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.openqa.selenium.By;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.NoAlertPresentException;
import org.openqa.selenium.UnexpectedAlertBehaviour;
import org.openqa.selenium.UnhandledAlertException;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Characterizes how ChromeDriver treats an open native dialog, which is the
 * assumption the dialog-support design rests on: with no unhandledPromptBehavior
 * set, a command issued while a dialog is open discards that dialog.
 */
class PromptBehaviourTest {

    private WebDriver driver;

    @AfterEach
    void quit() {
        if (driver != null) {
            try {
                driver.switchTo().alert().accept();
            } catch (Exception ignored) {
                // no dialog left open
            }
            driver.quit();
            driver = null;
        }
    }

    @Test
    void dialogSurvivesWhenBehaviourIsIgnore() {
        driver = newDriver(UnexpectedAlertBehaviour.IGNORE);
        driver.get(fixtureUrl());
        driver.findElement(By.id("fire-alert")).click();

        assertEquals("Ditambahkan ke keranjang!", driver.switchTo().alert().getText());
    }

    @Test
    void dialogIsDiscardedWhenBehaviourUnset() {
        driver = newDriver(null);
        driver.get(fixtureUrl());
        driver.findElement(By.id("fire-alert")).click();

        assertThrows(UnhandledAlertException.class,
                () -> ((JavascriptExecutor) driver).executeScript("return 1;"),
                "a command issued while a dialog is open should report it");
        assertThrows(NoAlertPresentException.class,
                () -> driver.switchTo().alert().getText(),
                "the dialog should have been discarded by that command");
    }

    @Test
    void clickThatOpensDialogSucceedsUnderIgnore() {
        driver = newDriver(UnexpectedAlertBehaviour.IGNORE);
        driver.get(fixtureUrl());

        driver.findElement(By.id("fire-alert")).click();

        assertEquals("Ditambahkan ke keranjang!", driver.switchTo().alert().getText(),
                "playback issues a CLICK that opens a dialog; it must not report an error");
    }

    private static WebDriver newDriver(UnexpectedAlertBehaviour prompts) {
        ChromeOptions o = new ChromeOptions();
        o.addArguments("--headless=new");
        if (prompts != null) {
            o.setUnhandledPromptBehaviour(prompts);
        }
        return new ChromeDriver(o);
    }

    private static String fixtureUrl() {
        return PromptBehaviourTest.class.getResource("/dialogs.html").toString();
    }
}
