package com.bni.tats.codegen;

import com.bni.tats.model.ActionType;
import com.bni.tats.model.Browser;
import com.bni.tats.model.Step;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlaywrightTypeScriptGeneratorTest {

    private final PlaywrightTypeScriptGenerator generator = new PlaywrightTypeScriptGenerator();

    @Test
    void emitsIdiomaticPlaywrightStepsWithoutUnusedBoilerplate() {
        String script = generator.generate(List.of(
                new Step(ActionType.OPEN, "", "https://example.test/", "Open"),
                new Step(ActionType.CLICK, "//*[@id='add']", "", "Add"),
                new Step(ActionType.SET_TEXT, "//*[@id='qty']", "2", "Quantity"),
                new Step(ActionType.SELECT, "//*[@id='size']", "M", "Size")), Browser.CHROME);

        assertTrue(script.contains("import { test } from '@playwright/test';"), script);
        assertTrue(script.contains("test('recorded test', async ({ page }) => {"), script);
        assertTrue(script.contains("await page.goto('https://example.test/');"), script);
        assertTrue(script.contains("await page.locator(\"xpath=//*[@id='add']\").click();"), script);
        assertTrue(script.contains("await page.locator(\"xpath=//*[@id='qty']\").fill('2');"), script);
        assertTrue(script.contains("await page.locator(\"xpath=//*[@id='size']\").selectOption('M');"), script);
        assertFalse(script.contains(".first()"), "must preserve Playwright strict mode");
        assertFalse(script.contains("dialogQueue"), "no dialog plumbing when no dialog steps exist");
        assertFalse(script.contains("firefox"), "must not import unused browser engines");
    }

    @Test
    void escapesMixedQuoteLiteralsAndOmitsPlaintextPasswords() {
        String script = generator.generate(List.of(
                new Step(ActionType.SET_TEXT, "//input[@id=\"a'b\"]", "line1\nline2\\path", "Type"),
                new Step(ActionType.SET_TEXT, "//input[@type='password' and @name='password']", "secret123", "Password")),
                Browser.CHROME);

        assertTrue(script.contains("await page.locator('xpath=//input[@id=\"a\\'b\"]').fill('line1\\nline2\\\\path');"), script);
        assertTrue(script.contains("await page.locator(\"xpath=//input[@type='password' and @name='password']\").fill(process.env.TATS_PASSWORD ?? '');"), script);
        assertFalse(script.contains("secret123"), "recorded password must not be written plaintext");
    }

    @Test
    void awaitsDialogsInOrderAndRespectsDismissEvenWithPromptText() {
        Step accept = dialog(ActionType.ALERT_ACCEPT, "Ditambahkan ke keranjang!", null);
        Step dismiss = dialog(ActionType.ALERT_DISMISS, "Masukkan kode kupon", "KUPON10");
        String script = generator.generate(List.of(accept, dismiss), Browser.CHROME);

        assertTrue(script.contains("{ expected: 'Ditambahkan ke keranjang!', typed: null, accept: true },"), script);
        assertTrue(script.contains("{ expected: 'Masukkan kode kupon', typed: 'KUPON10', accept: false },"), script);
        assertTrue(script.contains("await waitDialog(0);"), script);
        assertTrue(script.contains("await waitDialog(1);"), script);
        assertTrue(script.contains("if (slot.spec.accept) {\n      await dialog.accept(slot.spec.typed ?? undefined);\n    } else {\n      await dialog.dismiss();\n    }"), script);
        assertTrue(script.contains("if (unexpectedDialogs.length > 0) throw unexpectedDialogs[0];"), script);
        assertFalse(script.contains("page.on('dialog', dialog => dialog.accept());"), script);
    }

    @Test
    void autoAcceptsDialogsWhenNoStepInspectsOne() {
        String script = generator.generate(List.of(new Step(ActionType.CLICK, "//*[@id='x']", "", "x")), Browser.CHROME);

        assertTrue(script.contains("page.on('dialog', dialog => dialog.accept());"), script);
        assertFalse(script.contains("waitDialog"), script);
    }

    @Test
    void mapsSelectedBrowserWithCrossPlatformCustomPaths() {
        assertTrue(generator.generate(List.of(), Browser.CHROME).contains("browserName: 'chromium'"));
        assertTrue(generator.generate(List.of(), Browser.FIREFOX).contains("browserName: 'firefox'"));
        assertTrue(generator.generate(List.of(), Browser.EDGE).contains("channel: 'msedge'"));
        assertTrue(generator.generate(List.of(), Browser.SAFARI).contains("browserName: 'webkit'"));
        String opera = generator.generate(List.of(), Browser.OPERA);
        assertTrue(opera.contains("process.env.OPERA_PATH") && opera.contains("process.platform === 'win32'"), opera);
        String prisma = generator.generate(List.of(), Browser.PRISMA_ACCESS);
        assertTrue(prisma.contains("process.env.PRISMA_ACCESS_PATH") && prisma.contains("process.platform === 'win32'"), prisma);
    }

    private static Step dialog(ActionType action, String expected, String promptText) {
        Step s = new Step(action, "", expected, "Dialog: " + expected);
        s.setPromptText(promptText);
        return s;
    }
}
