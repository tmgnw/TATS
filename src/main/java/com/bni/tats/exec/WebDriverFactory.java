package com.bni.tats.exec;

import com.bni.tats.model.Browser;
import org.openqa.selenium.UnexpectedAlertBehaviour;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.edge.EdgeDriver;
import org.openqa.selenium.edge.EdgeOptions;
import org.openqa.selenium.firefox.FirefoxDriver;
import org.openqa.selenium.firefox.FirefoxOptions;
import org.openqa.selenium.safari.SafariDriver;
import org.openqa.selenium.safari.SafariOptions;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Creates a {@link WebDriver} for the chosen {@link Browser}. Chrome/Firefox/Edge/
 * Safari are first-class; Opera and Prisma Access (Chromium-based) are driven via
 * ChromeDriver with their app binary, which is best-effort (driver version may
 * mismatch, and enterprise browsers may block automation).
 */
public final class WebDriverFactory {

    private WebDriverFactory() {
    }

    public static WebDriver create(Browser browser, boolean acceptAlerts) {
        switch (browser) {
            case CHROME -> {
                ChromeOptions o = new ChromeOptions();
                if (acceptAlerts) {
                    o.setUnhandledPromptBehaviour(UnexpectedAlertBehaviour.ACCEPT);
                }
                return new ChromeDriver(o);
            }
            case EDGE -> {
                EdgeOptions o = new EdgeOptions();
                if (acceptAlerts) {
                    o.setUnhandledPromptBehaviour(UnexpectedAlertBehaviour.ACCEPT);
                }
                return new EdgeDriver(o);
            }
            case FIREFOX -> {
                FirefoxOptions o = new FirefoxOptions();
                if (acceptAlerts) {
                    o.setUnhandledPromptBehaviour(UnexpectedAlertBehaviour.ACCEPT);
                }
                return new FirefoxDriver(o);
            }
            case SAFARI -> {
                SafariOptions o = new SafariOptions();
                if (acceptAlerts) {
                    o.setUnhandledPromptBehaviour(UnexpectedAlertBehaviour.ACCEPT);
                }
                return new SafariDriver(o);
            }
            case OPERA -> {
                return chromiumWithBinary(browser.label(), acceptAlerts,
                        findBinaryIn("/Applications/Opera.app"));
            }
            case PRISMA_ACCESS -> {
                return chromiumWithBinary(browser.label(), acceptAlerts,
                        findBinaryIn("/Applications/Prisma Access Browser.app", "/Applications/Prisma Access.app"));
            }
            default -> throw new IllegalArgumentException("Unsupported browser: " + browser);
        }
    }

    private static WebDriver chromiumWithBinary(String name, boolean acceptAlerts, String binary) {
        if (binary == null) {
            throw new IllegalStateException(name + " was not found under /Applications. "
                    + "Install it, or it may not expose a Chromium binary this tool can drive.");
        }
        ChromeOptions o = new ChromeOptions();
        o.setBinary(binary);
        if (acceptAlerts) {
            o.setUnhandledPromptBehaviour(UnexpectedAlertBehaviour.ACCEPT);
        }
        return new ChromeDriver(o);
    }

    private static String findBinaryIn(String... appPaths) {
        for (String app : appPaths) {
            Path macos = Paths.get(app, "Contents", "MacOS");
            if (Files.isDirectory(macos)) {
                try (Stream<Path> s = Files.list(macos)) {
                    Optional<Path> exe = s.filter(Files::isRegularFile).filter(Files::isExecutable).findFirst();
                    if (exe.isPresent()) {
                        return exe.get().toString();
                    }
                } catch (IOException ignored) {
                    // try next candidate
                }
            }
        }
        return null;
    }
}
