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

    public static WebDriver create(Browser browser, PromptBehaviour prompts) {
        switch (browser) {
            case CHROME -> {
                return new ChromeDriver(chromeOptions(prompts));
            }
            case EDGE -> {
                EdgeOptions o = new EdgeOptions();
                o.setUnhandledPromptBehaviour(capabilityFor(prompts));
                return new EdgeDriver(o);
            }
            case FIREFOX -> {
                FirefoxOptions o = new FirefoxOptions();
                o.setUnhandledPromptBehaviour(capabilityFor(prompts));
                return new FirefoxDriver(o);
            }
            case SAFARI -> {
                SafariOptions o = new SafariOptions();
                o.setUnhandledPromptBehaviour(capabilityFor(prompts));
                return new SafariDriver(o);
            }
            case OPERA -> {
                return chromiumWithBinary(browser.label(), prompts,
                        findBinaryIn("/Applications/Opera.app"));
            }
            case PRISMA_ACCESS -> {
                return chromiumWithBinary(browser.label(), prompts,
                        findBinaryIn("/Applications/Prisma Access Browser.app", "/Applications/Prisma Access.app"));
            }
            default -> throw new IllegalArgumentException("Unsupported browser: " + browser);
        }
    }

    /** Chrome's options for {@code prompts}. Exposed so the wiring can be asserted. */
    static ChromeOptions chromeOptions(PromptBehaviour prompts) {
        ChromeOptions o = new ChromeOptions();
        o.setUnhandledPromptBehaviour(capabilityFor(prompts));
        return o;
    }

    private static UnexpectedAlertBehaviour capabilityFor(PromptBehaviour prompts) {
        return prompts == PromptBehaviour.IGNORE
                ? UnexpectedAlertBehaviour.IGNORE
                : UnexpectedAlertBehaviour.ACCEPT;
    }

    private static WebDriver chromiumWithBinary(String name, PromptBehaviour prompts, String binary) {
        if (binary == null) {
            throw new IllegalStateException(name + " was not found under /Applications. "
                    + "Install it, or it may not expose a Chromium binary this tool can drive.");
        }
        ChromeOptions o = chromeOptions(prompts);
        o.setBinary(binary);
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
