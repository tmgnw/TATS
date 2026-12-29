package com.bni.tats.codegen;

import com.bni.tats.model.ActionType;
import com.bni.tats.model.Browser;
import com.bni.tats.model.Step;
import groovy.lang.GroovyShell;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** An exported script must check a dialog the same way playback does, and must not
 *  ask the driver to swallow dialogs it is meant to inspect. */
class GroovyScriptGeneratorDialogTest {

    private final GroovyScriptGenerator generator = new GroovyScriptGenerator();

    @Test
    void emitsAcceptBlockForAlertStep() {
        String script = generate(dialog(ActionType.ALERT_ACCEPT, "Ditambahkan ke keranjang!", null));

        assertTrue(script.contains("dialog('Ditambahkan ke keranjang!', null, true)"), script);
    }

    @Test
    void emitsDismissBlockForDismissStep() {
        String script = generate(dialog(ActionType.ALERT_DISMISS, "Hapus item ini?", null));

        assertTrue(script.contains("dialog('Hapus item ini?', null, false)"), script);
    }

    @Test
    void emitsSendKeysWhenPromptTextSet() {
        String script = generate(dialog(ActionType.ALERT_ACCEPT, "Masukkan kode kupon", "KUPON10"));

        assertTrue(script.contains("dialog('Masukkan kode kupon', 'KUPON10', true)"), script);
    }

    @Test
    void leavesDialogsAloneWhenTheScriptInspectsOne() {
        String script = generate(dialog(ActionType.ALERT_ACCEPT, "Ditambahkan ke keranjang!", null));

        assertTrue(script.contains("UnexpectedAlertBehaviour.IGNORE"), script);
        assertFalse(script.contains("UnexpectedAlertBehaviour.ACCEPT"), script);
    }

    @Test
    void keepsAcceptingDialogsWhenNoStepInspectsOne() {
        String script = generate(new Step(ActionType.CLICK, "//*[@id='x']", "", "x"));

        assertTrue(script.contains("UnexpectedAlertBehaviour.ACCEPT"), script);
        assertFalse(script.contains("UnexpectedAlertBehaviour.IGNORE"), script);
    }

    @Test
    void generatedScriptStillCompiles() {
        String script = generate(
                new Step(ActionType.OPEN, "", "https://example.test/", "Open"),
                new Step(ActionType.CLICK, "//*[@id='add']", "", "Add"),
                dialog(ActionType.ALERT_ACCEPT, "Ditambahkan ke keranjang!", "KUPON10"),
                dialog(ActionType.ALERT_DISMISS, "Hapus item ini?", null));

        assertDoesNotThrow(() -> new GroovyShell().parse(script),
                "the exported script must still parse as Groovy");
    }

    private String generate(Step... steps) {
        return generator.generate(List.of(steps), Browser.CHROME);
    }

    private static Step dialog(ActionType action, String expected, String promptText) {
        Step s = new Step(action, "", expected, "Dialog: " + expected);
        s.setPromptText(promptText);
        return s;
    }
}
