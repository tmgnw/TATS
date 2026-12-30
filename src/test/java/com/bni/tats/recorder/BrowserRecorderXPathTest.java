package com.bni.tats.recorder;

import com.bni.tats.model.ActionType;
import com.bni.tats.model.Browser;
import com.bni.tats.model.Step;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.openqa.selenium.By;
import org.openqa.selenium.UnexpectedAlertBehaviour;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BrowserRecorderXPathTest {

    private WebDriver driver;
    private final List<Step> recorded = new ArrayList<>();

    @AfterEach
    void quit() {
        if (driver != null) {
            driver.quit();
            driver = null;
        }
    }

    @Test
    void buildsSemanticXPathsForOrangeHrmForm() {
        BrowserRecorder recorder = open("/xpath-fixture.html");

        driver.findElement(By.cssSelector("input[name='username']")).sendKeys("Admin");
        driver.findElement(By.cssSelector("input[name='password']")).sendKeys("admin123");

        // Clicking an inner icon inside the submit button must target the button itself.
        driver.findElement(By.cssSelector("button[type='submit'] .icon")).click();
        driver.findElement(By.cssSelector(".orangehrm-login-forgot-header")).click();

        recorder.poll();

        List<Step> actions = recorded.stream().filter(s -> s.getAction() != ActionType.OPEN).toList();
        assertEquals(4, actions.size(), "expected 4 recorded actions, got " + actions);
        assertEquals("//input[@name='username']", actions.get(0).getXpath());
        assertEquals("//input[@type='password' and @name='password']", actions.get(1).getXpath());
        assertEquals("//button[@type='submit' and normalize-space()='Login']", actions.get(2).getXpath());
        assertEquals("//p[normalize-space()='Forgot your password?']", actions.get(3).getXpath());

        // Every generated XPath must resolve uniquely back to a real element.
        for (Step step : actions) {
            assertEquals(1, driver.findElements(By.xpath(step.getXpath())).size(),
                    "XPath must resolve uniquely: " + step.getXpath());
        }
    }

    @Test
    void disambiguatesRadiosEscapesQuotesAndFallsBackPositionally() {
        BrowserRecorder recorder = open("/xpath-fixture.html");

        driver.findElement(By.cssSelector("input[name='role'][value='guest']")).click();
        driver.findElement(By.cssSelector("#extras input[type='text']")).sendKeys("ok");
        driver.findElement(By.cssSelector("#extras > div:nth-of-type(2) > span")).click();

        recorder.poll();

        List<Step> actions = recorded.stream().filter(s -> s.getAction() != ActionType.OPEN).toList();
        assertEquals(3, actions.size(), "expected 3 recorded actions, got " + actions);
        assertEquals("//input[@type='radio' and @name='role' and @value='guest']", actions.get(0).getXpath());
        assertTrue(actions.get(1).getXpath().contains("concat("),
                "mixed quotes must use XPath concat(): " + actions.get(1).getXpath());
        assertEquals("//*[@id='extras']/div[2]/span[1]", actions.get(2).getXpath());

        for (Step step : actions) {
            assertEquals(1, driver.findElements(By.xpath(step.getXpath())).size(),
                    "XPath must resolve uniquely: " + step.getXpath());
        }
    }

    private BrowserRecorder open(String resource) {
        ChromeOptions o = new ChromeOptions();
        o.addArguments("--headless=new");
        o.setUnhandledPromptBehaviour(UnexpectedAlertBehaviour.IGNORE);
        driver = new ChromeDriver(o);

        BrowserRecorder recorder = new BrowserRecorder(Browser.CHROME, recorded::add, () -> driver);
        recorder.openAndInject(BrowserRecorderXPathTest.class.getResource(resource).toString());
        return recorder;
    }
}
