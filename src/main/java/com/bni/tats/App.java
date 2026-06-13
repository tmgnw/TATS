package com.bni.tats;

import com.bni.tats.ui.LauncherWindow;

import javax.swing.SwingUtilities;
import javax.swing.UIManager;

/** Application entry point. Shows the project launcher on the event-dispatch thread. */
public class App {
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (Exception ignored) {
                // fall back to default look and feel
            }
            new LauncherWindow().setVisible(true);
        });
    }
}
