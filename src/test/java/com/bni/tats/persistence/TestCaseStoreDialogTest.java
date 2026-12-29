package com.bni.tats.persistence;

import com.bni.tats.model.ActionType;
import com.bni.tats.model.Project;
import com.bni.tats.model.Step;
import com.bni.tats.model.TestCase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Dialog steps must survive a save/load round trip, and recordings written before
 *  dialog support existed must still load unchanged. */
class TestCaseStoreDialogTest {

    @TempDir
    Path tmp;

    private TestCaseStore store;
    private Project project;

    @BeforeEach
    void setUp() throws Exception {
        project = new Project();
        project.setName("dialogs");
        project.setRoot(tmp);
        project.ensureDirs();
        store = new TestCaseStore(project);
    }

    @Test
    void savesAndLoadsDialogStep() throws Exception {
        Step dialog = new Step(ActionType.ALERT_ACCEPT, "", "Ditambahkan ke keranjang!",
                "Dialog: Ditambahkan ke keranjang!");
        dialog.setPromptText("KUPON10");
        TestCase tc = new TestCase();
        tc.setName("TC_dialog");
        tc.setSteps(new ArrayList<>(List.of(dialog)));

        store.save(tc);
        Step loaded = store.load("TC_dialog").getSteps().get(0);

        assertEquals(ActionType.ALERT_ACCEPT, loaded.getAction());
        assertEquals("Ditambahkan ke keranjang!", loaded.getValue());
        assertEquals("KUPON10", loaded.getPromptText());
    }

    @Test
    void loadsOldJsonWithoutPromptText() throws Exception {
        String legacy = """
                {
                  "name": "TC_legacy",
                  "steps": [
                    {
                      "action": "CLICK",
                      "xpath": "//*[@id=\\"detail-btn-add-cart\\"]",
                      "value": "",
                      "label": "Add to Cart",
                      "x": 0,
                      "y": 0,
                      "axRole": "",
                      "axTitle": "",
                      "axId": ""
                    }
                  ]
                }
                """;
        Files.writeString(project.testCases().resolve("TC_legacy.json"), legacy, StandardCharsets.UTF_8);

        Step loaded = store.load("TC_legacy").getSteps().get(0);

        assertEquals(ActionType.CLICK, loaded.getAction());
        assertEquals("//*[@id=\"detail-btn-add-cart\"]", loaded.getXpath());
        assertEquals("Add to Cart", loaded.getLabel());
        assertNull(loaded.getPromptText(), "a recording made before dialog support has no prompt text");
    }
}
