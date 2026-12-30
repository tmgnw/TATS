package com.bni.tats.ui;

import com.bni.tats.model.ActionType;
import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLaf;
import com.formdev.flatlaf.FlatLightLaf;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.border.Border;
import javax.swing.table.DefaultTableCellRenderer;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.awt.Insets;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Precision macOS Native Developer Utility design system for TATS.
 * 95% monochrome Light Mode primary (#FFFFFF workspace, #F8F8FA sidebar, #EFEFF2 active)
 * with mirrored Dark Mode toggle, surgical #3B4CCA toggles and #DC2626 recording cue,
 * high-density 28-32px controls, and WCAG AA verified text contrast.
 */
public final class TatsTheme {

    public enum Mode { LIGHT, DARK }

    public enum Tone { NEUTRAL, BRAND, SUCCESS, RECORD, DANGER }

    private static final Path PREF_FILE = Paths.get(System.getProperty("user.home"), ".tats", "theme.txt");
    private static final List<Runnable> LISTENERS = new CopyOnWriteArrayList<>();

    private static Mode currentMode = Mode.LIGHT;
    private static String uiFontFamily = "SansSerif";
    private static String monoFontFamily = Font.MONOSPACED;

    // Light palette: Precision Monochrome Developer Utility
    private static final Color L_CANVAS         = new Color(0xFFFFFF);
    private static final Color L_SURFACE        = new Color(0xFFFFFF);
    private static final Color L_RAIL           = new Color(0xF8F8FA);
    private static final Color L_ACTIVE         = new Color(0xEFEFF2);
    private static final Color L_HOVER          = new Color(0xF3F3F6);
    private static final Color L_DIVIDER        = new Color(0xECECEF);
    private static final Color L_HAIRLINE       = new Color(0xF0F0F3);
    private static final Color L_INPUT_BORDER   = new Color(0xE2E2E6);
    private static final Color L_TEXT_PRIMARY   = new Color(0x141414);
    private static final Color L_TEXT_SECONDARY = new Color(0x6B6B70);
    private static final Color L_TEXT_HELPER    = new Color(0x6E6E73); // 5.07:1 on #FFF, 4.78:1 on #F8F8FA
    private static final Color L_ICON_DEFAULT   = new Color(0x7A7A82);
    private static final Color L_PRIMARY_FILL   = new Color(0x141414);
    private static final Color L_PRIMARY_HOVER  = new Color(0x2C2C30);
    private static final Color L_INDIGO         = new Color(0x3B4CCA);
    private static final Color L_CRIMSON        = new Color(0xDC2626);
    private static final Color L_CRIMSON_HOVER  = new Color(0xB91C1C);
    private static final Color L_CRIMSON_TEXT   = new Color(0xB91C1C);
    private static final Color L_CRIMSON_TINT   = new Color(0xFEF2F2);
    private static final Color L_EMERALD_DOT    = new Color(0x16A34A);
    private static final Color L_EMERALD_TEXT   = new Color(0x15803D);
    private static final Color L_EMERALD_TINT   = new Color(0xF0FDF4);

    // Dark palette: Mirrored Precision Monochrome
    private static final Color D_CANVAS         = new Color(0x141416);
    private static final Color D_SURFACE        = new Color(0x141416);
    private static final Color D_RAIL           = new Color(0x0F0F11);
    private static final Color D_ACTIVE         = new Color(0x222226);
    private static final Color D_HOVER          = new Color(0x1C1C20);
    private static final Color D_DIVIDER        = new Color(0x27272B);
    private static final Color D_HAIRLINE       = new Color(0x202024);
    private static final Color D_INPUT_BORDER   = new Color(0x34343A);
    private static final Color D_TEXT_PRIMARY   = new Color(0xEDEDEF);
    private static final Color D_TEXT_SECONDARY = new Color(0xA1A1AA);
    private static final Color D_TEXT_HELPER    = new Color(0x9A9AA3);
    private static final Color D_ICON_DEFAULT   = new Color(0x8E8E98);
    private static final Color D_PRIMARY_FILL   = new Color(0xEDEDEF);
    private static final Color D_PRIMARY_HOVER  = new Color(0xD4D4D8);
    private static final Color D_INDIGO         = new Color(0x5B6CE6);
    private static final Color D_CRIMSON        = new Color(0xDC2626);
    private static final Color D_CRIMSON_HOVER  = new Color(0xEF4444);
    private static final Color D_CRIMSON_TEXT   = new Color(0xF87171);
    private static final Color D_CRIMSON_TINT   = new Color(0x2E1517);
    private static final Color D_EMERALD_DOT    = new Color(0x22C55E);
    private static final Color D_EMERALD_TEXT   = new Color(0x4ADE80);
    private static final Color D_EMERALD_TINT   = new Color(0x13261B);

    private TatsTheme() {
    }

    public static void install() {
        detectFonts();
        currentMode = loadSavedMode();
        applyLaf(currentMode);
    }

    public static Mode mode() {
        return currentMode;
    }

    public static boolean isDark() {
        return currentMode == Mode.DARK;
    }

    public static void toggleTheme() {
        setMode(isDark() ? Mode.LIGHT : Mode.DARK);
    }

    public static void setMode(Mode mode) {
        if (mode == null || mode == currentMode) {
            return;
        }
        currentMode = mode;
        saveMode(mode);
        applyLaf(mode);
        SwingUtilities.invokeLater(() -> {
            FlatLaf.updateUI();
            for (Window w : Window.getWindows()) {
                SwingUtilities.updateComponentTreeUI(w);
            }
            for (Runnable r : LISTENERS) {
                try {
                    r.run();
                } catch (Exception ignored) {
                    // continue notifying remaining listeners
                }
            }
            for (Window w : Window.getWindows()) {
                w.repaint();
            }
        });
    }

    public static void onThemeChange(Runnable listener) {
        LISTENERS.add(listener);
    }

    public static void removeThemeListener(Runnable listener) {
        LISTENERS.remove(listener);
    }

    private static void applyLaf(Mode mode) {
        boolean dark = mode == Mode.DARK;
        try {
            if (dark) {
                FlatDarkLaf.setup();
            } else {
                FlatLightLaf.setup();
            }
        } catch (Exception ignored) {
            // fallback
        }

        Color canvas = dark ? D_CANVAS : L_CANVAS;
        Color active = dark ? D_ACTIVE : L_ACTIVE;
        Color divider = dark ? D_DIVIDER : L_DIVIDER;
        Color hairline = dark ? D_HAIRLINE : L_HAIRLINE;
        Color inputBorder = dark ? D_INPUT_BORDER : L_INPUT_BORDER;
        Color fg = dark ? D_TEXT_PRIMARY : L_TEXT_PRIMARY;
        Color muted = dark ? D_TEXT_SECONDARY : L_TEXT_SECONDARY;
        Color indigo = dark ? D_INDIGO : L_INDIGO;

        UIManager.put("defaultFont", font(Font.PLAIN, 13));
        UIManager.put("Component.arc", 6);
        UIManager.put("Button.arc", 6);
        UIManager.put("TextComponent.arc", 6);
        UIManager.put("Component.focusWidth", 1);
        UIManager.put("Component.focusColor", fg);
        UIManager.put("Component.borderColor", inputBorder);
        UIManager.put("Component.focusedBorderColor", fg);
        UIManager.put("CheckBox.icon.selectedBackground", indigo);
        UIManager.put("CheckBox.icon.selectedBorderColor", indigo);
        UIManager.put("CheckBox.icon.focusedBorderColor", fg);
        UIManager.put("RadioButton.icon.selectedBackground", indigo);
        UIManager.put("RadioButton.icon.selectedBorderColor", indigo);
        UIManager.put("Panel.background", canvas);
        UIManager.put("Label.foreground", fg);
        UIManager.put("TextField.background", canvas);
        UIManager.put("TextField.foreground", fg);
        UIManager.put("TextField.placeholderForeground", muted);
        UIManager.put("PasswordField.background", canvas);
        UIManager.put("PasswordField.foreground", fg);
        UIManager.put("TextArea.background", canvas);
        UIManager.put("TextArea.foreground", fg);
        UIManager.put("ComboBox.background", canvas);
        UIManager.put("ComboBox.foreground", fg);
        UIManager.put("ComboBox.buttonBackground", canvas);
        UIManager.put("Spinner.background", canvas);
        UIManager.put("List.background", canvas);
        UIManager.put("List.foreground", fg);
        UIManager.put("List.selectionBackground", active);
        UIManager.put("List.selectionForeground", fg);
        UIManager.put("Tree.background", canvas);
        UIManager.put("Tree.foreground", fg);
        UIManager.put("Tree.selectionBackground", active);
        UIManager.put("Tree.selectionForeground", fg);
        UIManager.put("Table.background", canvas);
        UIManager.put("Table.foreground", fg);
        UIManager.put("Table.selectionBackground", active);
        UIManager.put("Table.selectionForeground", fg);
        UIManager.put("Table.gridColor", hairline);
        UIManager.put("TableHeader.background", canvas);
        UIManager.put("TableHeader.foreground", muted);
        UIManager.put("TableHeader.separatorColor", hairline);
        UIManager.put("TableHeader.bottomSeparatorColor", divider);
        UIManager.put("TabbedPane.selectedBackground", canvas);
        UIManager.put("TabbedPane.underlineColor", fg);
        UIManager.put("TabbedPane.hoverColor", active);
        UIManager.put("TabbedPane.tabHeight", 30);
        UIManager.put("TabbedPane.showTabSeparators", false);
        UIManager.put("ScrollPane.border", BorderFactory.createEmptyBorder());
        UIManager.put("ScrollBar.width", 8);
        UIManager.put("ScrollBar.thumbArc", 999);
        UIManager.put("ScrollBar.thumbInsets", new Insets(2, 2, 2, 2));
        UIManager.put("SplitPane.dividerSize", 1);
        UIManager.put("SplitPaneDivider.gripColor", divider);
        UIManager.put("Button.margin", new Insets(4, 10, 4, 10));
    }

    // ---- Palette accessors -------------------------------------------------

    public static Color canvas()        { return isDark() ? D_CANVAS : L_CANVAS; }
    public static Color surface()       { return isDark() ? D_SURFACE : L_SURFACE; }
    public static Color rail()          { return isDark() ? D_RAIL : L_RAIL; }
    public static Color activeFill()    { return isDark() ? D_ACTIVE : L_ACTIVE; }
    public static Color hoverFill()     { return isDark() ? D_HOVER : L_HOVER; }
    public static Color borderSubtle()  { return isDark() ? D_DIVIDER : L_DIVIDER; }
    public static Color hairline()      { return isDark() ? D_HAIRLINE : L_HAIRLINE; }
    public static Color borderControl() { return isDark() ? D_INPUT_BORDER : L_INPUT_BORDER; }
    public static Color textPrimary()   { return isDark() ? D_TEXT_PRIMARY : L_TEXT_PRIMARY; }
    public static Color textSecondary() { return isDark() ? D_TEXT_SECONDARY : L_TEXT_SECONDARY; }
    public static Color textHelper()    { return isDark() ? D_TEXT_HELPER : L_TEXT_HELPER; }
    public static Color iconDefault()   { return isDark() ? D_ICON_DEFAULT : L_ICON_DEFAULT; }
    public static Color primaryFill()   { return isDark() ? D_PRIMARY_FILL : L_PRIMARY_FILL; }
    public static Color primaryInk()    { return isDark() ? L_TEXT_PRIMARY : Color.WHITE; }
    public static Color primaryHover()  { return isDark() ? D_PRIMARY_HOVER : L_PRIMARY_HOVER; }
    public static Color indigo()        { return isDark() ? D_INDIGO : L_INDIGO; }
    public static Color crimson()       { return isDark() ? D_CRIMSON : L_CRIMSON; }
    public static Color crimsonHover()  { return isDark() ? D_CRIMSON_HOVER : L_CRIMSON_HOVER; }
    public static Color crimsonText()   { return isDark() ? D_CRIMSON_TEXT : L_CRIMSON_TEXT; }
    public static Color crimsonTint()   { return isDark() ? D_CRIMSON_TINT : L_CRIMSON_TINT; }
    public static Color emeraldDot()    { return isDark() ? D_EMERALD_DOT : L_EMERALD_DOT; }
    public static Color emeraldText()   { return isDark() ? D_EMERALD_TEXT : L_EMERALD_TEXT; }
    public static Color emeraldTint()   { return isDark() ? D_EMERALD_TINT : L_EMERALD_TINT; }

    // Legacy aliases retained so existing tests/callers stay clean
    public static Color brandTeal()     { return primaryFill(); }
    public static Color brandText()     { return textPrimary(); }
    public static Color brandTint()     { return activeFill(); }
    public static Color accentCoral()   { return crimson(); }
    public static Color coralText()     { return crimsonText(); }
    public static Color coralTint()     { return crimsonTint(); }
    public static Color forestText()    { return emeraldText(); }
    public static Color rowStripe()     { return canvas(); }

    // ---- Typography --------------------------------------------------------

    public static Font font(int style, float size) {
        return new Font(uiFontFamily, style, Math.round(size));
    }

    public static Font monoFont(float size) {
        return new Font(monoFontFamily, Font.PLAIN, Math.round(size));
    }

    private static void detectFonts() {
        Set<String> available = new HashSet<>(Arrays.asList(
                GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames()));
        for (String candidate : new String[]{"Geist Sans", "Geist", "Inter", "SF Pro Text", "Segoe UI", "SansSerif"}) {
            if (available.contains(candidate)) {
                uiFontFamily = candidate;
                break;
            }
        }
        for (String candidate : new String[]{"Geist Mono", "JetBrains Mono", "Cascadia Mono", "Consolas", "Menlo", Font.MONOSPACED}) {
            if (available.contains(candidate)) {
                monoFontFamily = candidate;
                break;
            }
        }
    }

    // ---- High-density monochrome controls (28px-32px) ----------------------

    /** Primary monochrome CTA (#141414 fill, white ink in light; inverted in dark). */
    public static void stylePrimaryButton(JButton b, Icon icon) {
        styleFilledButton(b, icon, primaryFill(), primaryHover(), primaryInk());
    }

    /** Record button: calm white monochrome button with surgical 6px crimson dot (turns crimson only while active). */
    public static void styleRecordButton(JButton b, boolean active) {
        if (active) {
            styleFilledButton(b, TatsIcons.statusDot(Color.WHITE), crimson(), crimsonHover(), Color.WHITE);
        } else {
            styleSecondaryButton(b, TatsIcons.statusDot(crimson()));
        }
    }

    /** Run CTA uses the same restrained monochrome primary fill (no loud saturated green chrome). */
    public static void styleRunButton(JButton b, Icon icon) {
        styleFilledButton(b, icon, primaryFill(), primaryHover(), primaryInk());
    }

    public static void styleSecondaryButton(JButton b, Icon icon) {
        if (icon != null) {
            b.setIcon(icon);
            b.setIconTextGap(8);
        }
        b.setFont(font(Font.PLAIN, 12));
        b.setForeground(textPrimary());
        b.setBackground(surface());
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        b.putClientProperty(FlatClientProperties.STYLE,
                "arc: 6; borderWidth: 1; borderColor: " + hex(borderControl())
                        + "; background: " + hex(surface())
                        + "; hoverBackground: " + hex(hoverFill())
                        + "; pressedBackground: " + hex(activeFill())
                        + "; foreground: " + hex(textPrimary())
                        + "; margin: 5,10,5,10");
    }

    public static void styleGhostButton(JButton b, Icon icon) {
        if (icon != null) {
            b.setIcon(icon);
            b.setIconTextGap(8);
        }
        b.setFont(font(Font.PLAIN, 12));
        b.setForeground(textSecondary());
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        b.putClientProperty(FlatClientProperties.BUTTON_TYPE, FlatClientProperties.BUTTON_TYPE_BORDERLESS);
        b.putClientProperty(FlatClientProperties.STYLE,
                "arc: 6; hoverBackground: " + hex(activeFill())
                        + "; pressedBackground: " + hex(activeFill())
                        + "; foreground: " + hex(textSecondary())
                        + "; hoverForeground: " + hex(textPrimary())
                        + "; margin: 4,8,4,8");
    }

    public static void styleDangerGhostButton(JButton b, Icon icon) {
        if (icon != null) {
            b.setIcon(icon);
            b.setIconTextGap(8);
        }
        b.setFont(font(Font.PLAIN, 12));
        b.setForeground(crimsonText());
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        b.putClientProperty(FlatClientProperties.BUTTON_TYPE, FlatClientProperties.BUTTON_TYPE_BORDERLESS);
        b.putClientProperty(FlatClientProperties.STYLE,
                "arc: 6; hoverBackground: " + hex(crimsonTint())
                        + "; foreground: " + hex(crimsonText())
                        + "; margin: 4,8,4,8");
    }

    private static void styleFilledButton(JButton b, Icon icon, Color bg, Color hover, Color fg) {
        if (icon != null) {
            b.setIcon(icon);
            b.setIconTextGap(8);
        }
        b.setFont(font(Font.BOLD, 12));
        b.setForeground(fg);
        b.setBackground(bg);
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        b.putClientProperty(FlatClientProperties.STYLE,
                "arc: 6; borderWidth: 0; background: " + hex(bg)
                        + "; hoverBackground: " + hex(hover)
                        + "; pressedBackground: " + hex(hover)
                        + "; foreground: " + hex(fg)
                        + "; disabledBackground: " + hex(activeFill())
                        + "; disabledText: " + hex(textSecondary())
                        + "; margin: 5,12,5,12");
    }

    /** Compact sidebar navigation item (#EFEFF2 active pill, 8px radius, zero border/shadow). */
    public static void styleSidebarNavButton(JButton b, Icon icon, boolean active) {
        if (icon != null) {
            b.setIcon(icon);
            b.setIconTextGap(8);
        }
        b.setHorizontalAlignment(SwingConstants.LEFT);
        b.setFont(font(active ? Font.BOLD : Font.PLAIN, 13));
        b.setForeground(active ? textPrimary() : textSecondary());
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        b.putClientProperty(FlatClientProperties.BUTTON_TYPE, FlatClientProperties.BUTTON_TYPE_BORDERLESS);
        b.putClientProperty(FlatClientProperties.STYLE,
                "arc: 8; background: " + hex(active ? activeFill() : rail())
                        + "; hoverBackground: " + hex(activeFill())
                        + "; foreground: " + hex(active ? textPrimary() : textSecondary())
                        + "; margin: 5,10,5,10");
        b.setOpaque(active);
    }

    /** Sidebar group header (11px muted neutral). */
    public static JLabel sidebarGroupHeader(String text) {
        JLabel l = new JLabel(text);
        l.setFont(font(Font.BOLD, 11));
        l.setForeground(textHelper());
        l.setBorder(BorderFactory.createEmptyBorder(10, 10, 4, 10));
        l.setAlignmentX(Component.LEFT_ALIGNMENT);
        return l;
    }

    /** Compact 30px search field with left monoline search icon and right-aligned '/' keycap. */
    public static JTextField createSearchField(String placeholder) {
        JTextField f = new JTextField();
        styleSearchField(f, placeholder);
        return f;
    }

    public static void styleSearchField(JTextField f, String placeholder) {
        f.setFont(font(Font.PLAIN, 12));
        f.setPreferredSize(new Dimension(190, 30));
        f.setMaximumSize(new Dimension(Integer.MAX_VALUE, 30));
        f.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, placeholder);
        f.putClientProperty(FlatClientProperties.TEXT_FIELD_LEADING_ICON,
                TatsIcons.of(TatsIcons.Kind.SEARCH, 14, iconDefault()));
        f.putClientProperty(FlatClientProperties.TEXT_FIELD_TRAILING_COMPONENT, keycapLabel("/"));
        f.putClientProperty(FlatClientProperties.STYLE,
                "arc: 6; borderWidth: 1; borderColor: " + hex(borderControl())
                        + "; background: " + hex(surface())
                        + "; margin: 3,6,3,6");
    }

    /** Tiny monospace keycap badge (e.g. '/', 'Del', 'Enter'). */
    public static JLabel keycapLabel(String key) {
        JLabel k = new JLabel(key);
        k.setFont(monoFont(11));
        k.setForeground(textHelper());
        k.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createEmptyBorder(3, 2, 3, 4),
                BorderFactory.createCompoundBorder(
                        BorderFactory.createLineBorder(borderControl()),
                        BorderFactory.createEmptyBorder(0, 5, 0, 5))));
        return k;
    }

    /** Breadcrumb bar segment: muted parent / faint slash / bold active title. */
    public static JLabel breadcrumbLabel(String... segments) {
        JLabel l = new JLabel();
        updateBreadcrumb(l, segments);
        return l;
    }

    public static void updateBreadcrumb(JLabel l, String... segments) {
        StringBuilder html = new StringBuilder("<html>");
        String muted = hex(textSecondary());
        String slash = hex(borderControl());
        String ink = hex(textPrimary());
        for (int i = 0; i < segments.length; i++) {
            boolean last = (i == segments.length - 1);
            if (i > 0) {
                html.append(" <span style='color:").append(slash).append("'>/</span> ");
            }
            if (last) {
                html.append("<b><span style='color:").append(ink).append("'>")
                        .append(escapeHtml(segments[i])).append("</span></b>");
            } else {
                html.append("<span style='color:").append(muted).append("'>")
                        .append(escapeHtml(segments[i])).append("</span>");
            }
        }
        html.append("</html>");
        l.setFont(font(Font.PLAIN, 13.5f));
        l.setText(html.toString());
    }

    /** Clean two-column setting row (left label + helper caption, right aligned control, bottom 1px hairline). */
    public static JPanel settingRow(String label, String helper, JComponent control) {
        JPanel row = new JPanel(new BorderLayout(16, 0));
        row.setOpaque(false);
        row.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, hairline()),
                BorderFactory.createEmptyBorder(12, 0, 12, 0)));

        JPanel left = new JPanel();
        left.setOpaque(false);
        left.setLayout(new BoxLayout(left, BoxLayout.Y_AXIS));
        JLabel lbl = new JLabel(label);
        lbl.setFont(font(Font.BOLD, 13));
        lbl.setForeground(textPrimary());
        lbl.setLabelFor(control);
        left.add(lbl);
        if (helper != null && !helper.isBlank()) {
            JLabel cap = new JLabel(helper);
            cap.setFont(font(Font.PLAIN, 12));
            cap.setForeground(textHelper());
            left.add(Box.createVerticalStrut(2));
            left.add(cap);
        }

        JPanel right = new JPanel(new BorderLayout());
        right.setOpaque(false);
        right.setPreferredSize(new Dimension(280, Math.max(30, control.getPreferredSize().height)));
        right.add(control, BorderLayout.CENTER);

        row.add(left, BorderLayout.CENTER);
        row.add(right, BorderLayout.EAST);
        return row;
    }

    public static void styleCheckBox(JCheckBox box) {
        box.setOpaque(false);
        box.setFont(font(Font.PLAIN, 12.5f));
        box.setForeground(textPrimary());
        box.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
    }

    public static JButton createThemeToggleButton() {
        JButton btn = new JButton();
        updateThemeToggleButton(btn);
        btn.addActionListener(e -> toggleTheme());
        btn.setToolTipText("Toggle Light / Dark appearance");
        return btn;
    }

    public static void updateThemeToggleButton(JButton btn) {
        boolean dark = isDark();
        btn.setText(dark ? "Light" : "Dark");
        btn.setIcon(TatsIcons.of(dark ? TatsIcons.Kind.SUN : TatsIcons.Kind.MOON, 14, iconDefault()));
        styleSidebarNavButton(btn, btn.getIcon(), false);
        makeAccessible(btn, dark ? "Switch to Light Mode" : "Switch to Dark Mode",
                "Switches between Light and Dark monochrome appearance");
    }

    public static void styleTextField(JTextField field, String placeholder) {
        field.setFont(font(Font.PLAIN, 12));
        field.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, placeholder);
        field.putClientProperty(FlatClientProperties.STYLE,
                "arc: 6; borderWidth: 1; borderColor: " + hex(borderControl())
                        + "; background: " + hex(surface())
                        + "; margin: 4,8,4,8");
    }

    public static void styleMonoField(JTextField field, String placeholder) {
        styleTextField(field, placeholder);
        field.setFont(monoFont(12));
    }

    public static void styleCodeArea(JTextArea area) {
        area.setFont(monoFont(12));
        area.setBackground(surface());
        area.setForeground(textPrimary());
        area.setMargin(new Insets(10, 12, 10, 12));
        area.setLineWrap(false);
    }

    public static void styleTable(JTable table) {
        table.setRowHeight(30);
        table.setShowHorizontalLines(true);
        table.setShowVerticalLines(false);
        table.setIntercellSpacing(new Dimension(0, 1));
        table.setGridColor(hairline());
        table.setBackground(surface());
        table.setForeground(textPrimary());
        table.setSelectionBackground(activeFill());
        table.setSelectionForeground(textPrimary());
        table.setFont(font(Font.PLAIN, 12.5f));
        table.putClientProperty("terminateEditOnFocusLost", Boolean.TRUE);
        if (table.getTableHeader() != null) {
            table.getTableHeader().setFont(font(Font.BOLD, 11.5f));
            table.getTableHeader().setForeground(textHelper());
            table.getTableHeader().setBackground(surface());
            table.getTableHeader().setPreferredSize(new Dimension(0, 30));
            table.getTableHeader().setReorderingAllowed(false);
        }
    }

    public static void styleSplitPane(JSplitPane split) {
        split.setBorder(BorderFactory.createEmptyBorder());
        split.setBackground(borderSubtle());
        split.setContinuousLayout(true);
    }

    public static void styleScrollPane(JScrollPane sp) {
        sp.setBorder(BorderFactory.createEmptyBorder());
        sp.getViewport().setBackground(surface());
    }

    public static void styleBorderedScrollPane(JScrollPane sp) {
        sp.setBorder(BorderFactory.createLineBorder(borderControl()));
        sp.getViewport().setBackground(surface());
    }

    public static void styleTabs(JTabbedPane tabs) {
        tabs.setFont(font(Font.BOLD, 12));
        tabs.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
    }

    public static JPanel sectionHeader(String title, String subtitle) {
        JPanel p = new JPanel();
        p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
        p.setOpaque(false);
        JLabel t = new JLabel(title);
        t.setFont(font(Font.BOLD, 13.5f));
        t.setForeground(textPrimary());
        t.setAlignmentX(Component.LEFT_ALIGNMENT);
        p.add(t);
        if (subtitle != null && !subtitle.isBlank()) {
            JLabel s = new JLabel(subtitle);
            s.setFont(font(Font.PLAIN, 12));
            s.setForeground(textHelper());
            s.setAlignmentX(Component.LEFT_ALIGNMENT);
            p.add(Box.createVerticalStrut(2));
            p.add(s);
        }
        return p;
    }

    /** Restrained neutral status chip with optional surgical 6px dot (crimson=recording/error, emerald=passed). */
    public static JLabel statusPill(String text, Tone tone) {
        JLabel lbl = new JLabel(text);
        lbl.setOpaque(true);
        lbl.setFont(font(Font.PLAIN, 11.5f));
        lbl.setIconTextGap(6);
        updateStatusPill(lbl, text, tone);
        return lbl;
    }

    public static void updateStatusPill(JLabel lbl, String text, Tone tone) {
        lbl.setText(text);
        Color bg;
        Color fg;
        Icon icon;
        switch (tone) {
            case RECORD -> {
                bg = crimsonTint();
                fg = crimsonText();
                icon = TatsIcons.statusDot(crimson());
            }
            case DANGER -> {
                bg = crimsonTint();
                fg = crimsonText();
                icon = TatsIcons.of(TatsIcons.Kind.ALERT, 12, crimsonText());
            }
            case SUCCESS -> {
                bg = emeraldTint();
                fg = emeraldText();
                icon = TatsIcons.statusDot(emeraldDot());
            }
            case BRAND -> {
                bg = activeFill();
                fg = textPrimary();
                icon = TatsIcons.statusDot(indigo());
            }
            default -> {
                bg = activeFill();
                fg = textSecondary();
                icon = null;
            }
        }
        lbl.setBackground(bg);
        lbl.setForeground(fg);
        lbl.setIcon(icon);
        lbl.setBorder(BorderFactory.createEmptyBorder(3, 8, 3, 9));
    }

    public static JPanel emptyState(TatsIcons.Kind icon, String title, String explanation,
                                    String actionLabel, Runnable onAction) {
        return emptyState(icon, title, explanation, actionLabel, onAction, 320);
    }

    public static JPanel emptyState(TatsIcons.Kind icon, String title, String explanation,
                                    String actionLabel, Runnable onAction, int textWidthPx) {
        JPanel outer = new JPanel(new BorderLayout());
        outer.setBackground(surface());
        outer.setOpaque(true);

        boolean compact = textWidthPx <= 200;
        JPanel box = new JPanel();
        box.setLayout(new BoxLayout(box, BoxLayout.Y_AXIS));
        box.setOpaque(false);
        box.setBorder(BorderFactory.createEmptyBorder(compact ? 20 : 32, compact ? 14 : 28,
                compact ? 20 : 32, compact ? 14 : 28));

        JLabel ic = new JLabel(TatsIcons.of(icon, compact ? 22 : 28, iconDefault()));
        ic.setAlignmentX(Component.CENTER_ALIGNMENT);
        box.add(ic);
        box.add(Box.createVerticalStrut(10));

        JLabel h = new JLabel(title);
        h.setFont(font(Font.BOLD, compact ? 13 : 14));
        h.setForeground(textPrimary());
        h.setAlignmentX(Component.CENTER_ALIGNMENT);
        box.add(h);
        box.add(Box.createVerticalStrut(4));

        JLabel body = new JLabel("<html><div style='text-align:center;width:" + textWidthPx + "px'>"
                + explanation + "</div></html>");
        body.setFont(font(Font.PLAIN, 12));
        body.setForeground(textHelper());
        body.setHorizontalAlignment(SwingConstants.CENTER);
        body.setAlignmentX(Component.CENTER_ALIGNMENT);
        box.add(body);

        if (actionLabel != null && onAction != null) {
            box.add(Box.createVerticalStrut(12));
            JButton btn = new JButton(actionLabel);
            styleSecondaryButton(btn, null);
            btn.setAlignmentX(Component.CENTER_ALIGNMENT);
            btn.addActionListener(e -> onAction.run());
            box.add(btn);
        }

        JPanel centerWrap = new JPanel();
        centerWrap.setOpaque(false);
        centerWrap.setLayout(new BoxLayout(centerWrap, BoxLayout.Y_AXIS));
        centerWrap.add(Box.createVerticalGlue());
        centerWrap.add(box);
        centerWrap.add(Box.createVerticalGlue());
        outer.add(centerWrap, BorderLayout.CENTER);
        return outer;
    }

    public static String friendlyAction(ActionType action) {
        if (action == null) {
            return "";
        }
        return switch (action) {
            case OPEN -> "Open Page";
            case CLICK -> "Click";
            case SET_TEXT -> "Type Text";
            case SELECT -> "Choose Option";
            case ALERT_ACCEPT -> "Accept Popup";
            case ALERT_DISMISS -> "Dismiss Popup";
            case LAUNCH_APP -> "Open App";
            case D_CLICK -> "Click";
            case D_DOUBLE_CLICK -> "Double Click";
            case D_RIGHT_CLICK -> "Right Click";
            case D_TYPE -> "Type Text";
            case D_KEY -> "Press Key";
        };
    }

    /** Crisp monochrome table renderer: tabular mono step index, restrained action text, mono XPath. */
    public static DefaultTableCellRenderer stepCellRenderer(boolean mono) {
        return new DefaultTableCellRenderer() {
            private final Border cellPad = BorderFactory.createEmptyBorder(0, 10, 0, 10);

            @Override
            public Component getTableCellRendererComponent(JTable table, Object value,
                                                           boolean isSelected, boolean hasFocus,
                                                           int row, int column) {
                super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
                setBorder(cellPad);
                setFont(mono ? monoFont(11.5f) : font(Font.PLAIN, 12.5f));
                setBackground(isSelected ? activeFill() : surface());
                setForeground(mono ? textSecondary() : textPrimary());

                if (value instanceof ActionType at) {
                    setText(friendlyAction(at));
                    setFont(font(Font.BOLD, 12));
                    setForeground(at == ActionType.ALERT_ACCEPT || at == ActionType.ALERT_DISMISS
                            ? crimsonText() : textPrimary());
                }
                if (column == 0) {
                    setHorizontalAlignment(SwingConstants.RIGHT);
                    setFont(monoFont(11));
                    setForeground(textHelper());
                } else {
                    setHorizontalAlignment(SwingConstants.LEFT);
                }
                return this;
            }
        };
    }

    public static void installEscapeToClose(JDialog dialog) {
        dialog.getRootPane().registerKeyboardAction(
                new AbstractAction() {
                    @Override
                    public void actionPerformed(ActionEvent e) {
                        dialog.dispose();
                    }
                },
                KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0),
                JComponent.WHEN_IN_FOCUSED_WINDOW);
    }

    /** Register '/' shortcut on a window root pane to focus a search field (ignoring when typing in a text component). */
    public static void installSlashSearch(JComponent rootPane, JTextField searchField) {
        rootPane.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
                .put(KeyStroke.getKeyStroke('/'), "focusSearch");
        rootPane.getActionMap().put("focusSearch", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                Component focusOwner = java.awt.KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner();
                if (focusOwner instanceof javax.swing.text.JTextComponent) {
                    return;
                }
                searchField.requestFocusInWindow();
                searchField.selectAll();
            }
        });
    }

    public static void makeAccessible(JComponent c, String name, String description) {
        c.getAccessibleContext().setAccessibleName(name);
        if (description != null) {
            c.getAccessibleContext().setAccessibleDescription(description);
        }
    }

    public static String hex(Color c) {
        return String.format("#%02x%02x%02x", c.getRed(), c.getGreen(), c.getBlue());
    }

    public static String escapeHtml(String s) {
        if (s == null) {
            return "";
        }
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private static Mode loadSavedMode() {
        try {
            if (Files.exists(PREF_FILE)) {
                String raw = Files.readString(PREF_FILE, StandardCharsets.UTF_8).trim().toUpperCase();
                if ("DARK".equals(raw)) {
                    return Mode.DARK;
                }
            }
        } catch (Exception ignored) {
            // default to light
        }
        return Mode.LIGHT;
    }

    private static void saveMode(Mode mode) {
        try {
            Files.createDirectories(PREF_FILE.getParent());
            Files.writeString(PREF_FILE, mode.name(), StandardCharsets.UTF_8);
        } catch (Exception ignored) {
            // best effort
        }
    }
}
