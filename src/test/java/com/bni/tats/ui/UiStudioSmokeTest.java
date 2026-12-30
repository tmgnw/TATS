package com.bni.tats.ui;

import com.bni.tats.model.ActionType;
import com.bni.tats.model.Project;
import com.bni.tats.model.ProjectType;
import com.bni.tats.model.Step;
import com.bni.tats.model.TestCase;
import com.bni.tats.persistence.ProjectStore;
import com.bni.tats.persistence.TestCaseStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JScrollBar;
import javax.swing.JSpinner;
import javax.swing.RootPaneContainer;
import javax.swing.SwingUtilities;
import java.awt.Component;
import java.awt.Container;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.Window;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

/** Verifies every redesigned studio window constructs cleanly and switches Light/Dark themes without errors. */
class UiStudioSmokeTest {

    @TempDir
    Path tempDir;

    @Test
    void buildsAllWindowsAndSwitchesThemesCleanly() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless(), "Swing UI smoke test requires a display");

        ProjectStore ps = new ProjectStore();
        Project web = ps.create(tempDir, "Demo Web", ProjectType.WEB, "Web smoke");
        TestCase tc = new TestCase();
        tc.setName("DemoBlaze Signup");
        tc.setSteps(List.of(
                new Step(ActionType.OPEN, "", "https://www.demoblaze.com", "Open DemoBlaze"),
                new Step(ActionType.CLICK, "//*[@id='signin2']", "", "Sign up"),
                new Step(ActionType.SET_TEXT, "//*[@id='sign-username']", "user00978", "Username"),
                new Step(ActionType.SET_TEXT, "//*[@id='sign-password']", "user1234", "Password"),
                new Step(ActionType.CLICK, "//button[@type='button' and normalize-space()='Sign up']", "", "Sign up"),
                new Step(ActionType.ALERT_ACCEPT, "", "Sign up successful.", "Dialog: Sign up successful.")));
        new TestCaseStore(web).save(tc);

        Project api = ps.create(tempDir, "Demo API", ProjectType.API, "API smoke");
        Project desktop = ps.create(tempDir, "Demo Desktop", ProjectType.DESKTOP, "Desktop smoke");

        String shotDirProp = System.getProperty("tats.ui.screenshots", System.getenv("TATS_UI_SHOTS"));
        Path shotDir = (shotDirProp == null || shotDirProp.isBlank()) ? null : Path.of(shotDirProp);

        AtomicReference<Throwable> failure = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> {
            TatsTheme.Mode original = TatsTheme.mode();
            try {
                TatsTheme.install();
                TatsTheme.setMode(TatsTheme.Mode.LIGHT);

                LauncherWindow launcher = new LauncherWindow();
                NewProjectDialog dialog = new NewProjectDialog(launcher);
                MainWindow webWin = new MainWindow(web, null);
                ApiMainWindow apiWin = new ApiMainWindow(api, null);
                DesktopMainWindow deskWin = new DesktopMainWindow(desktop, null);

                // Verify plain-language action labels and no decorative em-dash in titles
                assertFalse(launcher.getTitle().contains("—"));
                assertFalse(webWin.getTitle().contains("—"));
                assertFalse(apiWin.getTitle().contains("—"));
                assertFalse(deskWin.getTitle().contains("—"));
                assertEquals("Open Page", TatsTheme.friendlyAction(ActionType.OPEN));
                assertEquals("Type Text", TatsTheme.friendlyAction(ActionType.SET_TEXT));
                assertEquals("Accept Popup", TatsTheme.friendlyAction(ActionType.ALERT_ACCEPT));

                // Verify every app button has an action listener (no dead controls)
                for (Container c : List.of(launcher, dialog, webWin, apiWin, deskWin)) {
                    List<JButton> buttons = findAppButtons(c);
                    assertFalse(buttons.isEmpty(), "window must have interactive controls");
                    for (JButton b : buttons) {
                        assertTrue(b.getActionListeners().length > 0,
                                "Dead button found without action listener: '" + b.getText() + "'");
                    }
                }

                if (shotDir != null) {
                    Files.createDirectories(shotDir);
                    capture(launcher, shotDir.resolve("01-launcher-light.png"));
                    capture(dialog, shotDir.resolve("02-new-project-light.png"));
                    capture(webWin, shotDir.resolve("03-web-empty-light.png"));
                    capture(apiWin, shotDir.resolve("04-api-light.png"));
                }

                // Exercise live Light -> Dark -> Light theme toggle
                TatsTheme.setMode(TatsTheme.Mode.DARK);
                assertTrue(TatsTheme.isDark());
                assertNotNull(TatsTheme.canvas());

                dialog.dispose();
                webWin.dispose();
                apiWin.dispose();
                deskWin.dispose();
                launcher.dispose();

                if (shotDir != null) {
                    LauncherWindow darkLauncher = new LauncherWindow();
                    MainWindow darkWeb = new MainWindow(web, null);
                    capture(darkLauncher, shotDir.resolve("05-launcher-dark.png"));
                    capture(darkWeb, shotDir.resolve("06-web-dark.png"));
                    darkWeb.dispose();
                    darkLauncher.dispose();
                }
            } catch (Throwable t) {
                failure.set(t);
            } finally {
                TatsTheme.setMode(original);
            }
        });
        if (failure.get() != null) {
            throw new AssertionError("UI smoke test failed", failure.get());
        }
    }

    private static void capture(Window w, Path file) throws Exception {
        w.addNotify();
        int width = Math.max(w.getWidth(), 640);
        int height = Math.max(w.getHeight(), 480);
        w.setSize(width, height);
        w.validate();
        Container pane = (w instanceof RootPaneContainer rpc) ? rpc.getContentPane() : w;
        pane.setBounds(0, 0, width, height);
        layoutTree(pane);
        BufferedImage img = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g2 = img.createGraphics();
        try {
            g2.setColor(TatsTheme.canvas());
            g2.fillRect(0, 0, width, height);
            pane.paint(g2);
        } finally {
            g2.dispose();
        }
        ImageIO.write(img, "png", file.toFile());
    }

    private static void layoutTree(Container c) {
        c.doLayout();
        for (Component child : c.getComponents()) {
            if (child instanceof Container sub) {
                layoutTree(sub);
            }
        }
    }

    private static List<JButton> findAppButtons(Container root) {
        List<JButton> out = new ArrayList<>();
        for (Component c : root.getComponents()) {
            if (c instanceof JComboBox || c instanceof JSpinner || c instanceof JScrollBar) {
                continue; // skip Swing internal arrow buttons
            }
            if (c instanceof JButton b) {
                out.add(b);
            } else if (c instanceof Container child) {
                out.addAll(findAppButtons(child));
            }
        }
        return out;
    }
}
