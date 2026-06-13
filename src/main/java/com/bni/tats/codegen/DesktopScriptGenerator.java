package com.bni.tats.codegen;

import com.bni.tats.model.Step;

import java.util.List;

/**
 * Generates a standalone Groovy script that replays desktop steps with
 * {@code java.awt.Robot} (macOS): activate the app, click coordinates, paste text,
 * press keys. Coordinate-based, à la SikuliX.
 */
public class DesktopScriptGenerator {

    public String generate(List<Step> steps) {
        StringBuilder sb = new StringBuilder();
        sb.append(header());
        int i = 0;
        for (Step s : steps) {
            i++;
            sb.append("\n    // STEP ").append(i).append(": ").append(s.getAction())
              .append(" — ").append(oneLine(s.getLabel())).append('\n');
            switch (s.getAction()) {
                case LAUNCH_APP -> sb.append("    activate(").append(q(s.getValue())).append(")\n");
                case D_CLICK -> sb.append(objComment(s)).append("    clickAt(").append(s.getX()).append(", ").append(s.getY()).append(", 1, false)\n");
                case D_DOUBLE_CLICK -> sb.append(objComment(s)).append("    clickAt(").append(s.getX()).append(", ").append(s.getY()).append(", 2, false)\n");
                case D_RIGHT_CLICK -> sb.append(objComment(s)).append("    clickAt(").append(s.getX()).append(", ").append(s.getY()).append(", 1, true)\n");
                case D_TYPE -> sb.append("    typeText(").append(q(s.getValue())).append(")\n");
                case D_KEY -> sb.append("    pressKey(").append(q(s.getValue())).append(")\n");
                default -> sb.append("    // (skipped non-desktop action ").append(s.getAction()).append(")\n");
            }
        }
        sb.append(footer());
        return sb.toString();
    }

    private String header() {
        return ""
            + "import java.awt.Robot\n"
            + "import java.awt.Toolkit\n"
            + "import java.awt.datatransfer.StringSelection\n"
            + "import java.awt.event.InputEvent\n"
            + "import java.awt.event.KeyEvent\n"
            + "\n"
            + "Robot robot = new Robot()\n"
            + "robot.setAutoDelay(80)\n"
            + "\n"
            + "def activate = { String app ->\n"
            + "    ['osascript', '-e', 'tell application \"' + app + '\" to activate'].execute().waitFor()\n"
            + "    Thread.sleep(800)\n"
            + "}\n"
            + "def clickAt = { int x, int y, int times, boolean right ->\n"
            + "    int mask = right ? InputEvent.BUTTON3_DOWN_MASK : InputEvent.BUTTON1_DOWN_MASK\n"
            + "    robot.mouseMove(x, y); Thread.sleep(120)\n"
            + "    times.times { robot.mousePress(mask); robot.mouseRelease(mask); Thread.sleep(40) }\n"
            + "}\n"
            + "def typeText = { String t ->\n"
            + "    def sel = new StringSelection(t)\n"
            + "    Toolkit.getDefaultToolkit().getSystemClipboard().setContents(sel, sel)\n"
            + "    robot.keyPress(KeyEvent.VK_META); robot.keyPress(KeyEvent.VK_V)\n"
            + "    robot.keyRelease(KeyEvent.VK_V); robot.keyRelease(KeyEvent.VK_META)\n"
            + "}\n"
            + "def pressKey = { String k ->\n"
            + "    int code = (k?.toUpperCase()) == 'ENTER' ? KeyEvent.VK_ENTER :\n"
            + "               (k?.toUpperCase()) == 'TAB' ? KeyEvent.VK_TAB :\n"
            + "               (k?.toUpperCase()) == 'ESCAPE' ? KeyEvent.VK_ESCAPE : -1\n"
            + "    if (code > 0) { robot.keyPress(code); robot.keyRelease(code) }\n"
            + "}\n"
            + "\n"
            + "try {\n";
    }

    private String footer() {
        return ""
            + "\n    println 'RESULT: PASSED'\n"
            + "} catch (Throwable _t) {\n"
            + "    println 'RESULT: FAILED - ' + _t.getMessage()\n"
            + "    throw _t\n"
            + "}\n";
    }

    /** A comment noting the captured Accessibility object (playback is coordinate-based). */
    private String objComment(Step s) {
        String obj;
        if (!s.getAxId().isEmpty()) {
            obj = "#" + s.getAxId();
        } else if (!s.getAxRole().isEmpty()) {
            obj = s.getAxRole() + (s.getAxTitle().isEmpty() ? "" : " \"" + s.getAxTitle() + "\"");
        } else {
            return "";
        }
        return "    // object: " + oneLine(obj) + "\n";
    }

    private String q(String s) {
        if (s == null) {
            s = "";
        }
        String esc = s.replace("\\", "\\\\").replace("'", "\\'").replace("\n", "\\n").replace("\r", "\\r");
        return "'" + esc + "'";
    }

    private String oneLine(String s) {
        return s == null ? "" : s.replaceAll("\\s+", " ").trim();
    }
}
