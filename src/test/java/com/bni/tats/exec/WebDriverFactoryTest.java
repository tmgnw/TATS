package com.bni.tats.exec;

import org.junit.jupiter.api.Test;
import org.openqa.selenium.chrome.ChromeOptions;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The factory's job for dialogs is wiring: turn a {@link PromptBehaviour} into the
 * capability Chrome acts on. What Chrome then does with each setting is pinned by
 * {@link PromptBehaviourTest}.
 */
class WebDriverFactoryTest {

    @Test
    void ignoreMapsToIgnoreCapability() {
        ChromeOptions o = WebDriverFactory.chromeOptions(PromptBehaviour.IGNORE);

        assertEquals("ignore", String.valueOf(o.getCapability("unhandledPromptBehavior")));
    }

    @Test
    void acceptMapsToAcceptCapability() {
        ChromeOptions o = WebDriverFactory.chromeOptions(PromptBehaviour.ACCEPT);

        assertEquals("accept", String.valueOf(o.getCapability("unhandledPromptBehavior")));
    }
}
