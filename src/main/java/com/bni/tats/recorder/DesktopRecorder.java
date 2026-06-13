package com.bni.tats.recorder;

import com.bni.tats.exec.MacApps;
import com.bni.tats.exec.MacAX;
import com.bni.tats.model.ActionType;
import com.bni.tats.model.Step;
import com.github.kwhat.jnativehook.GlobalScreen;
import com.github.kwhat.jnativehook.keyboard.NativeKeyEvent;
import com.github.kwhat.jnativehook.keyboard.NativeKeyListener;
import com.github.kwhat.jnativehook.mouse.NativeMouseEvent;
import com.github.kwhat.jnativehook.mouse.NativeMouseListener;

import java.awt.GraphicsEnvironment;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.function.Consumer;

/**
 * Desktop recorder (macOS, SikuliX-style): activates the target app, then captures
 * global mouse clicks (screen coordinates) and typed text via JNativeHook, emitting
 * them as {@link Step}s. Requires macOS Accessibility permission for the global hook.
 */
public class DesktopRecorder {

    private final String targetApp;
    private final Consumer<Step> onStep;
    private final Consumer<String> log;
    private final boolean captureObjects;
    private final StringBuilder typeBuffer = new StringBuilder();

    private NativeMouseListener mouseListener;
    private NativeKeyListener keyListener;
    private volatile boolean recording;
    private int targetPid = -1;

    public DesktopRecorder(String targetApp, boolean captureObjects, Consumer<Step> onStep, Consumer<String> log) {
        this.targetApp = targetApp;
        this.captureObjects = captureObjects;
        this.onStep = onStep;
        this.log = log;
    }

    private void diag(String msg) {
        if (log != null) {
            log.accept(msg);
        }
    }

    public void start() throws Exception {
        // Quiet JNativeHook's verbose java.util.logging output.
        Logger logger = Logger.getLogger(GlobalScreen.class.getPackage().getName());
        logger.setLevel(Level.OFF);
        logger.setUseParentHandlers(false);

        if (targetApp != null && !targetApp.isBlank()) {
            MacApps.activate(targetApp);
            targetPid = MacApps.pidOf(targetApp);
            onStep.accept(new Step(ActionType.LAUNCH_APP, "", targetApp, "Activate " + targetApp));
        }

        GlobalScreen.registerNativeHook(); // throws if Accessibility permission is missing

        try {
            double scale = GraphicsEnvironment.getLocalGraphicsEnvironment().getDefaultScreenDevice()
                    .getDefaultConfiguration().getDefaultTransform().getScaleX();
            diag("  [diag] AX available=" + MacAX.available() + " trusted=" + MacAX.trusted()
                    + " screenScale=" + scale + " captureObjects=" + captureObjects + " targetPid=" + targetPid);
        } catch (Throwable ignored) {
            // diagnostics only
        }

        mouseListener = new NativeMouseListener() {
            @Override
            public void nativeMousePressed(NativeMouseEvent e) {
                int x = e.getX();
                int y = e.getY();
                boolean right = e.getButton() == NativeMouseEvent.BUTTON2;
                ActionType action = right ? ActionType.D_RIGHT_CLICK : ActionType.D_CLICK;

                if (captureObjects && targetPid > 0) {
                    // App-scoped hit-test: only records clicks that land in the target app
                    // (clicks on TATS/other apps return null and are ignored). No crash.
                    MacAX.Element el = MacAX.elementInApp(targetPid, x, y);
                    if (el == null) {
                        diag("  [diag] click (" + x + "," + y + ") not in target app — ignored");
                        return;
                    }
                    flushTyping();
                    Step step = Step.desktop(action, x, y, "", "");
                    String desc = "(" + x + ", " + y + ")";
                    if (el.describe() != null) {
                        step.setAxRole(el.role);
                        step.setAxTitle(el.title);
                        step.setAxId(el.identifier);
                        desc = el.describe();
                    }
                    diag("  [diag] click (" + x + "," + y + ") -> role='" + el.role + "' title='"
                            + el.title + "' id='" + el.identifier + "'");
                    step.setLabel((right ? "Right-click " : "Click ") + desc);
                    onStep.accept(step);
                } else {
                    // Coordinate-only mode (object capture off, or app pid unknown): record all clicks.
                    flushTyping();
                    Step step = Step.desktop(action, x, y, "",
                            (right ? "Right-click " : "Click ") + "(" + x + ", " + y + ")");
                    onStep.accept(step);
                }
            }

            @Override
            public void nativeMouseClicked(NativeMouseEvent e) {
            }

            @Override
            public void nativeMouseReleased(NativeMouseEvent e) {
            }
        };

        keyListener = new NativeKeyListener() {
            @Override
            public void nativeKeyTyped(NativeKeyEvent e) {
                char c = e.getKeyChar();
                if (c != NativeKeyEvent.CHAR_UNDEFINED && c >= 32) {
                    typeBuffer.append(c);
                }
            }

            @Override
            public void nativeKeyPressed(NativeKeyEvent e) {
                String key = specialKey(e.getKeyCode());
                if (key != null) {
                    flushTyping();
                    onStep.accept(new Step(ActionType.D_KEY, "", key, "Press " + key));
                }
            }

            @Override
            public void nativeKeyReleased(NativeKeyEvent e) {
            }
        };

        GlobalScreen.addNativeMouseListener(mouseListener);
        GlobalScreen.addNativeKeyListener(keyListener);
        recording = true;
    }

    public boolean isRecording() {
        return recording;
    }

    public synchronized void stop() {
        recording = false;
        flushTyping();
        try {
            if (mouseListener != null) {
                GlobalScreen.removeNativeMouseListener(mouseListener);
            }
            if (keyListener != null) {
                GlobalScreen.removeNativeKeyListener(keyListener);
            }
            GlobalScreen.unregisterNativeHook();
        } catch (Exception ignored) {
            // best effort
        }
    }

    private void flushTyping() {
        if (typeBuffer.length() > 0) {
            String text = typeBuffer.toString();
            typeBuffer.setLength(0);
            onStep.accept(new Step(ActionType.D_TYPE, "", text, "Type \"" + text + "\""));
        }
    }

    private static String specialKey(int code) {
        if (code == NativeKeyEvent.VC_ENTER) {
            return "ENTER";
        }
        if (code == NativeKeyEvent.VC_TAB) {
            return "TAB";
        }
        if (code == NativeKeyEvent.VC_ESCAPE) {
            return "ESCAPE";
        }
        return null; // other keys handled as typed text
    }
}
