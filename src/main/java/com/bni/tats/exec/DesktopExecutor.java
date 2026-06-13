package com.bni.tats.exec;

import com.bni.tats.model.Step;
import com.bni.tats.report.IterationResult;
import com.bni.tats.report.StepResult;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Robot;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.List;
import java.util.function.Consumer;

/**
 * Replays desktop steps with {@link java.awt.Robot} (macOS): activate app, move +
 * click at recorded screen coordinates, type via clipboard paste, press keys. Takes
 * a screenshot per step for the report. Needs macOS Accessibility + Screen Recording
 * permission. Coordinates are AWT points (Retina scaling may need tuning on-device).
 */
public class DesktopExecutor {

    private static final int SHOT_WIDTH = 900;

    public IterationResult runOnce(List<Step> steps, String shotPrefix, Path shotDir, Consumer<String> log) {
        IterationResult iter = new IterationResult();
        long t0 = System.nanoTime();
        boolean failed = false;
        Robot robot;
        try {
            robot = new Robot();
            robot.setAutoDelay(80);
        } catch (Exception e) {
            iter.error = "Cannot create Robot: " + rootMessage(e);
            iter.passed = false;
            log.accept("  ENGINE ERROR: " + iter.error);
            return iter;
        }

        int i = 0;
        for (Step step : steps) {
            i++;
            StepResult sr = new StepResult();
            sr.index = i;
            sr.action = step.getAction().name();
            sr.label = step.getLabel();
            sr.target = (step.getX() != 0 || step.getY() != 0) ? "(" + step.getX() + ", " + step.getY() + ")" : "";
            sr.value = step.getValue();

            if (failed) {
                sr.status = "SKIP";
                iter.steps.add(sr);
                continue;
            }

            long s0 = System.nanoTime();
            String shot = shotPrefix + "_step" + i;
            try {
                switch (step.getAction()) {
                    case LAUNCH_APP -> {
                        MacApps.activate(step.getValue());
                        sr.imageBase64 = screenshot(robot, shotDir, shot);
                    }
                    case D_CLICK -> {
                        sr.imageBase64 = screenshot(robot, shotDir, shot); // before the click
                        click(robot, step.getX(), step.getY(), InputEvent.BUTTON1_DOWN_MASK, 1);
                    }
                    case D_DOUBLE_CLICK -> {
                        sr.imageBase64 = screenshot(robot, shotDir, shot);
                        click(robot, step.getX(), step.getY(), InputEvent.BUTTON1_DOWN_MASK, 2);
                    }
                    case D_RIGHT_CLICK -> {
                        sr.imageBase64 = screenshot(robot, shotDir, shot);
                        click(robot, step.getX(), step.getY(), InputEvent.BUTTON3_DOWN_MASK, 1);
                    }
                    case D_TYPE -> {
                        paste(robot, step.getValue());
                        sr.imageBase64 = screenshot(robot, shotDir, shot);
                    }
                    case D_KEY -> {
                        pressKey(robot, step.getValue());
                        sr.imageBase64 = screenshot(robot, shotDir, shot);
                    }
                    default -> throw new IllegalStateException("Not a desktop action: " + step.getAction());
                }
                sr.status = "PASS";
            } catch (Throwable th) {
                sr.status = "FAIL";
                sr.error = rootMessage(th);
                failed = true;
                if (iter.error == null) {
                    iter.error = "Step " + i + " (" + sr.action + "): " + sr.error;
                }
                if (sr.imageBase64 == null) {
                    sr.imageBase64 = screenshot(robot, shotDir, shot + "_fail");
                }
            }
            sr.durationMs = (System.nanoTime() - s0) / 1_000_000;
            iter.steps.add(sr);
            log.accept("  STEP " + i + " [" + sr.status + "] " + sr.action + " " + oneLine(sr.label)
                    + (sr.error != null ? " — " + sr.error : ""));
        }

        iter.passed = !failed;
        iter.durationMs = (System.nanoTime() - t0) / 1_000_000;
        return iter;
    }

    private void click(Robot robot, int x, int y, int buttonMask, int times) throws InterruptedException {
        robot.mouseMove(x, y);
        Thread.sleep(120);
        for (int n = 0; n < times; n++) {
            robot.mousePress(buttonMask);
            robot.mouseRelease(buttonMask);
            if (times > 1) {
                Thread.sleep(40);
            }
        }
    }

    private void paste(Robot robot, String text) {
        StringSelection sel = new StringSelection(text == null ? "" : text);
        Toolkit.getDefaultToolkit().getSystemClipboard().setContents(sel, sel);
        robot.keyPress(KeyEvent.VK_META);
        robot.keyPress(KeyEvent.VK_V);
        robot.keyRelease(KeyEvent.VK_V);
        robot.keyRelease(KeyEvent.VK_META);
    }

    private void pressKey(Robot robot, String key) {
        int code = switch (key == null ? "" : key.toUpperCase()) {
            case "ENTER" -> KeyEvent.VK_ENTER;
            case "TAB" -> KeyEvent.VK_TAB;
            case "ESCAPE", "ESC" -> KeyEvent.VK_ESCAPE;
            default -> -1;
        };
        if (code > 0) {
            robot.keyPress(code);
            robot.keyRelease(code);
        }
    }

    private String screenshot(Robot robot, Path shotDir, String name) {
        try {
            Rectangle screen = new Rectangle(Toolkit.getDefaultToolkit().getScreenSize());
            BufferedImage img = robot.createScreenCapture(screen);
            byte[] png = toPng(scale(img, SHOT_WIDTH));
            try {
                Files.createDirectories(shotDir);
                Files.write(shotDir.resolve(sanitize(name) + ".png"), png);
            } catch (Exception ignored) {
                // disk save best-effort
            }
            return Base64.getEncoder().encodeToString(png);
        } catch (Exception e) {
            return null;
        }
    }

    private static BufferedImage scale(BufferedImage img, int maxWidth) {
        if (img.getWidth() <= maxWidth) {
            return img;
        }
        int w = maxWidth;
        int h = (int) ((long) img.getHeight() * maxWidth / img.getWidth());
        BufferedImage scaled = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = scaled.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(img, 0, 0, w, h, null);
        g.dispose();
        return scaled;
    }

    private static byte[] toPng(BufferedImage img) throws Exception {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        ImageIO.write(img, "png", bos);
        return bos.toByteArray();
    }

    private static String oneLine(String s) {
        return s == null ? "" : s.replaceAll("\\s+", " ").trim();
    }

    private static String sanitize(String s) {
        return (s == null ? "shot" : s).replaceAll("[^a-zA-Z0-9._-]", "_");
    }

    private static String rootMessage(Throwable t) {
        Throwable r = t;
        while (r.getCause() != null && r.getCause() != r) {
            r = r.getCause();
        }
        String m = r.getMessage();
        return (m == null || m.isBlank()) ? r.getClass().getSimpleName() : m.split("\n", 2)[0];
    }
}
