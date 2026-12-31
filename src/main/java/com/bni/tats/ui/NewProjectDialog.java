package com.bni.tats.ui;

import com.bni.tats.model.Project;
import com.bni.tats.model.ProjectType;
import com.bni.tats.persistence.ProjectStore;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.JToggleButton;
import javax.swing.SwingConstants;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Frame;
import java.awt.GridLayout;
import java.nio.file.Paths;
import java.util.LinkedHashMap;
import java.util.Map;

/** Precision monochrome two-column "New Project" dialog with compact platform selectors and hairline dividers. */
public class NewProjectDialog extends JDialog {

    private final JTextField nameField = new JTextField(24);
    private final JTextField locationField = new JTextField(20);
    private final JTextArea descArea = new JTextArea(3, 24);
    private final JLabel errorLabel = new JLabel(" ");
    private final ButtonGroup typeGroup = new ButtonGroup();
    private final Map<ProjectType, JToggleButton> typeCards = new LinkedHashMap<>();
    private ProjectType selectedType = ProjectType.WEB;

    private Project result;

    public NewProjectDialog(Frame owner) {
        super(owner, "New Project", true);
        locationField.setText(Paths.get(System.getProperty("user.home"), "Documents", "TATS").toString());
        buildUi();
        TatsTheme.installEscapeToClose(this);
        pack();
        setMinimumSize(new Dimension(620, 460));
        setLocationRelativeTo(owner);
    }

    public Project showDialog() {
        nameField.requestFocusInWindow();
        setVisible(true);
        return result;
    }

    private void buildUi() {
        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(TatsTheme.surface());

        // 44px Top Header
        JPanel topBar = new JPanel(new BorderLayout());
        topBar.setBackground(TatsTheme.surface());
        topBar.setPreferredSize(new Dimension(0, 44));
        topBar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, TatsTheme.borderSubtle()),
                BorderFactory.createEmptyBorder(0, 18, 0, 12)));
        topBar.add(TatsTheme.breadcrumbLabel("TATS", "New Project"), BorderLayout.WEST);

        JButton closeBtn = new JButton(TatsIcons.of(TatsIcons.Kind.CLOSE, 14, TatsTheme.iconDefault()));
        TatsTheme.styleGhostButton(closeBtn, closeBtn.getIcon());
        closeBtn.setToolTipText("Close (Esc)");
        TatsTheme.makeAccessible(closeBtn, "Close dialog", "Cancel creating a new project");
        closeBtn.addActionListener(e -> dispose());
        JPanel closeWrap = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 6));
        closeWrap.setOpaque(false);
        closeWrap.add(closeBtn);
        topBar.add(closeWrap, BorderLayout.EAST);

        // Content: platform tiles + two-column setting rows
        JPanel body = new JPanel();
        body.setOpaque(false);
        body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));
        body.setBorder(BorderFactory.createEmptyBorder(14, 18, 12, 18));

        JLabel typeHeader = new JLabel("Target platform");
        typeHeader.setFont(TatsTheme.font(Font.BOLD, 12));
        typeHeader.setForeground(TatsTheme.textHelper());
        typeHeader.setAlignmentX(Component.LEFT_ALIGNMENT);
        body.add(typeHeader);
        body.add(Box.createVerticalStrut(8));

        JPanel cardsGrid = new JPanel(new GridLayout(2, 2, 8, 8));
        cardsGrid.setOpaque(false);
        cardsGrid.setAlignmentX(Component.LEFT_ALIGNMENT);
        cardsGrid.setMaximumSize(new Dimension(Integer.MAX_VALUE, 120));
        for (ProjectType t : ProjectType.values()) {
            JToggleButton card = createTypeCard(t);
            typeGroup.add(card);
            typeCards.put(t, card);
            cardsGrid.add(card);
        }
        body.add(cardsGrid);
        body.add(Box.createVerticalStrut(10));

        // Two-column setting rows
        TatsTheme.styleTextField(nameField, "e.g. Login Flow");
        nameField.setPreferredSize(new Dimension(280, 30));
        JPanel nameRow = TatsTheme.settingRow(
                "Project name",
                "Display name and folder for this workspace.",
                nameField);
        nameRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        nameRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 58));

        TatsTheme.styleMonoField(locationField, "~/Documents/TATS");
        locationField.setPreferredSize(new Dimension(205, 30));
        JButton browse = new JButton("Browse");
        TatsTheme.styleSecondaryButton(browse, null);
        browse.addActionListener(e -> browseLocation());
        JPanel locCtrl = new JPanel(new BorderLayout(6, 0));
        locCtrl.setOpaque(false);
        locCtrl.setPreferredSize(new Dimension(280, 30));
        locCtrl.add(locationField, BorderLayout.CENTER);
        locCtrl.add(browse, BorderLayout.EAST);
        JPanel locRow = TatsTheme.settingRow(
                "Output directory",
                "Parent folder where TATS stores project files.",
                locCtrl);
        locRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        locRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 58));

        descArea.setFont(TatsTheme.font(Font.PLAIN, 12));
        descArea.setLineWrap(true);
        descArea.setWrapStyleWord(true);
        descArea.setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));
        JScrollPane descScroll = new JScrollPane(descArea);
        TatsTheme.styleBorderedScrollPane(descScroll);
        descScroll.setPreferredSize(new Dimension(280, 56));
        JPanel descRow = TatsTheme.settingRow(
                "Notes",
                "Optional description shown in project metadata.",
                descScroll);
        descRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        descRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 82));

        body.add(nameRow);
        body.add(locRow);
        body.add(descRow);
        body.add(Box.createVerticalStrut(8));

        errorLabel.setFont(TatsTheme.font(Font.PLAIN, 12));
        errorLabel.setForeground(TatsTheme.crimsonText());
        errorLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        errorLabel.setVisible(false);
        body.add(errorLabel);

        // Footer
        JButton cancel = new JButton("Cancel");
        TatsTheme.styleGhostButton(cancel, null);
        cancel.addActionListener(e -> dispose());

        JButton ok = new JButton("Create project");
        TatsTheme.stylePrimaryButton(ok, null);
        ok.addActionListener(e -> onOk());
        getRootPane().setDefaultButton(ok);

        JPanel footer = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 10));
        footer.setBackground(TatsTheme.surface());
        footer.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, TatsTheme.borderSubtle()),
                BorderFactory.createEmptyBorder(0, 14, 0, 14)));
        footer.add(cancel);
        footer.add(ok);

        root.add(topBar, BorderLayout.NORTH);
        root.add(body, BorderLayout.CENTER);
        root.add(footer, BorderLayout.SOUTH);
        setContentPane(root);
        refreshCardStyles();
    }

    private JToggleButton createTypeCard(ProjectType type) {
        TatsIcons.Kind iconKind = switch (type) {
            case WEB -> TatsIcons.Kind.WEB;
            case API -> TatsIcons.Kind.API;
            case DESKTOP -> TatsIcons.Kind.DESKTOP;
            case MOBILE -> TatsIcons.Kind.MOBILE;
        };
        String desc = switch (type) {
            case WEB -> "Browser record & replay";
            case API -> "Postman import & HTTP checks";
            case DESKTOP -> "macOS desktop capture";
            case MOBILE -> "Coming soon";
        };
        String ink = TatsTheme.hex(type.isAvailable() ? TatsTheme.textPrimary() : TatsTheme.textHelper());
        String sub = TatsTheme.hex(TatsTheme.textHelper());

        JToggleButton btn = new JToggleButton(
                "<html><b><span style='color:" + ink + ";font-size:12pt'>" + type.label() + "</span></b>"
                        + "<br/><span style='color:" + sub + ";font-size:10.5pt'>" + desc + "</span></html>",
                TatsIcons.of(iconKind, 16, type.isAvailable() ? TatsTheme.textPrimary() : TatsTheme.iconDefault()),
                type == ProjectType.WEB);
        btn.setHorizontalAlignment(SwingConstants.LEFT);
        btn.setIconTextGap(10);
        btn.setEnabled(type.isAvailable());
        btn.setCursor(Cursor.getPredefinedCursor(
                type.isAvailable() ? Cursor.HAND_CURSOR : Cursor.DEFAULT_CURSOR));
        btn.setPreferredSize(new Dimension(265, 54));
        btn.addActionListener(e -> {
            if (type.isAvailable()) {
                selectedType = type;
                refreshCardStyles();
            }
        });
        TatsTheme.makeAccessible(btn, type.label(), desc);
        return btn;
    }

    private void refreshCardStyles() {
        for (Map.Entry<ProjectType, JToggleButton> entry : typeCards.entrySet()) {
            JToggleButton b = entry.getValue();
            boolean selected = entry.getKey() == selectedType;
            b.setBackground(selected ? TatsTheme.activeFill() : TatsTheme.surface());
            b.setOpaque(true);
            b.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(
                            selected ? TatsTheme.indigo() : TatsTheme.borderControl(),
                            selected ? 2 : 1),
                    BorderFactory.createEmptyBorder(selected ? 7 : 8, selected ? 10 : 11,
                            selected ? 7 : 8, selected ? 10 : 11)));
        }
    }

    private void showError(String message) {
        errorLabel.setText(message);
        errorLabel.setIcon(TatsIcons.of(TatsIcons.Kind.ALERT, 13, TatsTheme.crimsonText()));
        errorLabel.setVisible(true);
    }

    private void browseLocation() {
        JFileChooser fc = new JFileChooser(locationField.getText());
        fc.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        if (fc.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            locationField.setText(fc.getSelectedFile().getAbsolutePath());
        }
    }

    private void onOk() {
        String name = nameField.getText().trim();
        String loc = locationField.getText().trim();
        if (name.isEmpty()) {
            showError("Enter a project name before continuing.");
            nameField.requestFocusInWindow();
            return;
        }
        if (loc.isEmpty()) {
            showError("Choose an output directory for this project.");
            locationField.requestFocusInWindow();
            return;
        }
        try {
            result = new ProjectStore().create(Paths.get(loc), name, selectedType, descArea.getText().trim());
            dispose();
        } catch (Exception ex) {
            showError("Could not create project: " + ex.getMessage());
        }
    }
}
