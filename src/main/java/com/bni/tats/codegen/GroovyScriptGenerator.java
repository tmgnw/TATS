package com.bni.tats.codegen;

import com.bni.tats.model.Browser;
import com.bni.tats.model.Step;

import java.util.List;

/**
 * Turns a list of {@link Step}s into a standalone Selenium script in Groovy for the
 * chosen {@link Browser}. The script creates its own WebDriver, so it can be run by
 * this app or pasted into Katalon Studio's script view.
 */
public class GroovyScriptGenerator {

    private static final int WAIT_SECONDS = 15;

    public String generate(List<Step> steps, Browser browser) {
        StringBuilder sb = new StringBuilder();
        sb.append(header(browser));

        int i = 0;
        for (Step s : steps) {
            i++;
            sb.append("\n    // STEP ").append(i).append(": ")
              .append(s.getAction()).append(" — ").append(oneLine(s.getLabel())).append('\n');
            switch (s.getAction()) {
                case OPEN -> sb.append("    driver.get(").append(q(s.getValue())).append(")\n");
                case CLICK -> sb.append("    click(").append(q(s.getXpath())).append(")\n");
                case SET_TEXT -> sb.append("    setText(").append(q(s.getXpath()))
                        .append(", ").append(q(s.getValue())).append(")\n");
                case SELECT -> sb.append("    selectValue(").append(q(s.getXpath()))
                        .append(", ").append(q(s.getValue())).append(")\n");
            }
        }

        sb.append(footer());
        return sb.toString();
    }

    private String header(Browser browser) {
        return "" +
                "import org.openqa.selenium.By\n" +
                "import org.openqa.selenium.JavascriptExecutor\n" +
                "import org.openqa.selenium.UnexpectedAlertBehaviour\n" +
                "import org.openqa.selenium.WebDriver\n" +
                "import org.openqa.selenium.WebElement\n" +
                driverImports(browser) +
                "import org.openqa.selenium.support.ui.ExpectedConditions\n" +
                "import org.openqa.selenium.support.ui.WebDriverWait\n" +
                "import org.openqa.selenium.support.ui.Select\n" +
                "import java.time.Duration\n" +
                "\n" +
                "// Auto-accept native JS dialogs (alert/confirm) so playback isn't blocked by\n" +
                "// 'unexpected alert open' (e.g. an 'Added to cart' alert() fired after a click).\n" +
                driverCreation(browser) +
                "WebDriverWait wait = new WebDriverWait(driver, Duration.ofSeconds(" + WAIT_SECONDS + "))\n" +
                "JavascriptExecutor js = (JavascriptExecutor) driver\n" +
                "\n" +
                "// Helpers: clear any leftover native alert, scroll target to center, then act.\n" +
                "// If a native click is intercepted by an overlay/sticky bar, fall back to JS click.\n" +
                "def acceptAlerts = { try { driver.switchTo().alert().accept() } catch (Exception ignored) { } }\n" +
                "def find = { String xp -> acceptAlerts(); wait.until(ExpectedConditions.presenceOfElementLocated(By.xpath(xp))) }\n" +
                "def scrollTo = { WebElement el -> js.executeScript(\"arguments[0].scrollIntoView({block:'center', inline:'center'});\", el); Thread.sleep(150) }\n" +
                "def click = { String xp ->\n" +
                "    WebElement el = find(xp)\n" +
                "    scrollTo(el)\n" +
                "    try {\n" +
                "        wait.until(ExpectedConditions.elementToBeClickable(By.xpath(xp))).click()\n" +
                "    } catch (Exception ignored) {\n" +
                "        js.executeScript(\"arguments[0].click();\", el)\n" +
                "    }\n" +
                "}\n" +
                "def setText = { String xp, String val ->\n" +
                "    WebElement el = find(xp)\n" +
                "    scrollTo(el)\n" +
                "    try { el.clear() } catch (Exception ignored) { }\n" +
                "    el.sendKeys(val)\n" +
                "}\n" +
                "def selectValue = { String xp, String val ->\n" +
                "    WebElement el = find(xp)\n" +
                "    scrollTo(el)\n" +
                "    new Select(el).selectByValue(val)\n" +
                "}\n" +
                "\n" +
                "try {\n" +
                "    driver.manage().window().maximize()\n";
    }

    private String driverImports(Browser browser) {
        return switch (browser) {
            case FIREFOX -> "import org.openqa.selenium.firefox.FirefoxDriver\n"
                    + "import org.openqa.selenium.firefox.FirefoxOptions\n";
            case EDGE -> "import org.openqa.selenium.edge.EdgeDriver\n"
                    + "import org.openqa.selenium.edge.EdgeOptions\n";
            case SAFARI -> "import org.openqa.selenium.safari.SafariDriver\n"
                    + "import org.openqa.selenium.safari.SafariOptions\n";
            default -> "import org.openqa.selenium.chrome.ChromeDriver\n"
                    + "import org.openqa.selenium.chrome.ChromeOptions\n"; // CHROME, OPERA, PRISMA_ACCESS
        };
    }

    private String driverCreation(Browser browser) {
        return switch (browser) {
            case FIREFOX -> "FirefoxOptions options = new FirefoxOptions()\n"
                    + "options.setUnhandledPromptBehaviour(UnexpectedAlertBehaviour.ACCEPT)\n"
                    + "WebDriver driver = new FirefoxDriver(options)\n";
            case EDGE -> "EdgeOptions options = new EdgeOptions()\n"
                    + "options.setUnhandledPromptBehaviour(UnexpectedAlertBehaviour.ACCEPT)\n"
                    + "WebDriver driver = new EdgeDriver(options)\n";
            case SAFARI -> "SafariOptions options = new SafariOptions()\n"
                    + "options.setUnhandledPromptBehaviour(UnexpectedAlertBehaviour.ACCEPT)\n"
                    + "WebDriver driver = new SafariDriver(options)\n";
            case OPERA -> "// Opera is driven via ChromeDriver pointed at the Opera binary.\n"
                    + "ChromeOptions options = new ChromeOptions()\n"
                    + "options.setBinary('/Applications/Opera.app/Contents/MacOS/Opera')\n"
                    + "options.setUnhandledPromptBehaviour(UnexpectedAlertBehaviour.ACCEPT)\n"
                    + "WebDriver driver = new ChromeDriver(options)\n";
            case PRISMA_ACCESS -> "// Prisma Access (Chromium) via ChromeDriver — adjust the binary path if needed.\n"
                    + "ChromeOptions options = new ChromeOptions()\n"
                    + "options.setBinary('/Applications/Prisma Access Browser.app/Contents/MacOS/Prisma Access Browser')\n"
                    + "options.setUnhandledPromptBehaviour(UnexpectedAlertBehaviour.ACCEPT)\n"
                    + "WebDriver driver = new ChromeDriver(options)\n";
            default -> "ChromeOptions options = new ChromeOptions()\n"
                    + "options.setUnhandledPromptBehaviour(UnexpectedAlertBehaviour.ACCEPT)\n"
                    + "WebDriver driver = new ChromeDriver(options)\n";
        };
    }

    private String footer() {
        return "" +
                "\n    println 'RESULT: PASSED'\n" +
                "} catch (Throwable _t) {\n" +
                "    println 'RESULT: FAILED - ' + _t.getMessage()\n" +
                "    throw _t\n" +
                "} finally {\n" +
                "    driver.quit()\n" +
                "}\n";
    }

    /** Produce a safely-escaped Groovy single-quoted string literal. */
    private String q(String s) {
        return "'" + escapeForGroovy(s) + "'";
    }

    /**
     * Escape a string for embedding inside a Groovy single-quoted literal (no
     * surrounding quotes). Reused when injecting Excel data into a generated script.
     */
    public static String escapeForGroovy(String s) {
        if (s == null) {
            return "";
        }
        return s.replace("\\", "\\\\")
                .replace("'", "\\'")
                .replace("\n", "\\n")
                .replace("\r", "\\r");
    }

    private String oneLine(String s) {
        return s == null ? "" : s.replaceAll("\\s+", " ").trim();
    }
}
