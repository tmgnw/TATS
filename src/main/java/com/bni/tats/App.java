package com.bni.tats;

import com.bni.tats.ui.LauncherWindow;
import com.bni.tats.ui.TatsTheme;

import javax.swing.SwingUtilities;

/** Application entry point. Installs the TATS studio theme and shows the project launcher. */
public class App {
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            TatsTheme.install();
            new LauncherWindow().setVisible(true);
        });
    }
}
