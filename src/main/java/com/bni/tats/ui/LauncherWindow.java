package com.bni.tats.ui;

import com.bni.tats.model.Project;
import com.bni.tats.model.ProjectType;
import com.bni.tats.persistence.ProjectStore;
import com.bni.tats.persistence.RecentProjects;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.ListSelectionModel;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Precision monochrome start screen: search/filter recent projects, open a folder, or create a new project. */
public class LauncherWindow extends JFrame {

    private final ProjectStore projectStore = new ProjectStore();
    private final RecentProjects recent = new RecentProjects();
    private final List<RecentItem> allRecent = new ArrayList<>();
    private final DefaultListModel<RecentItem> recentModel = new DefaultListModel<>();
    private final JList<RecentItem> recentList = new JList<>(recentModel);

    private String activeFilter = "ALL";

    private final JTextField searchField = TatsTheme.createSearchField("Search");
    private final Map<String, JButton> navButtons = new LinkedHashMap<>();
    private final JButton openFolderBtn = new JButton("Open folder");
    private final JButton themeBtn = TatsTheme.createThemeToggleButton();

    private final JLabel breadcrumb = TatsTheme.breadcrumbLabel("TATS", "Projects");
    private final JButton createBtn = new JButton("New project");
    private final JButton openSelectedBtn = new JButton("Open");
    private final JLabel countMeta = new JLabel();

    private final CardLayout listCards = new CardLayout();
    private final JPanel listCardPanel = new JPanel(listCards);

    private JPanel sidebar;
    private JPanel rightPane;
    private JPanel topBar;
    private JPanel scopeBar;
    private JPanel bottomUtils;
    private JScrollPane listScroll;
    private JPanel emptyPanel;
    private JLabel groupProjectsLbl;
    private final Runnable themeListener = this::applyThemeColors;

    public LauncherWindow() {
        super("TATS");
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setSize(860, 520);
        setMinimumSize(new Dimension(700, 420));
        setLocationRelativeTo(null);
        buildUi();
        applyThemeColors();
        refreshRecent();
        TatsTheme.installSlashSearch(getRootPane(), searchField);
        TatsTheme.onThemeChange(themeListener);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosed(WindowEvent e) {
                TatsTheme.removeThemeListener(themeListener);
            }
        });
    }

    private void buildUi() {
        // Left Sidebar (220px, #F8F8FA)
        sidebar = new JPanel(new BorderLayout());
        sidebar.setPreferredSize(new Dimension(220, 0));

        JPanel searchWrap = new JPanel(new BorderLayout());
        searchWrap.setOpaque(false);
        searchWrap.setBorder(BorderFactory.createEmptyBorder(10, 10, 6, 10));
        searchField.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { applyFilter(); }
            @Override public void removeUpdate(DocumentEvent e) { applyFilter(); }
            @Override public void changedUpdate(DocumentEvent e) { applyFilter(); }
        });
        searchWrap.add(searchField, BorderLayout.CENTER);

        JPanel navList = new JPanel();
        navList.setOpaque(false);
        navList.setLayout(new BoxLayout(navList, BoxLayout.Y_AXIS));
        navList.setBorder(BorderFactory.createEmptyBorder(4, 8, 8, 8));

        groupProjectsLbl = TatsTheme.sidebarGroupHeader("Projects");
        navList.add(groupProjectsLbl);
        addNavItem(navList, "ALL", "All projects", TatsIcons.Kind.LAYERS);
        addNavItem(navList, "WEB", "Web", TatsIcons.Kind.WEB);
        addNavItem(navList, "API", "API", TatsIcons.Kind.API);
        addNavItem(navList, "DESKTOP", "Desktop", TatsIcons.Kind.DESKTOP);
        navList.add(Box.createVerticalGlue());

        bottomUtils = new JPanel();
        bottomUtils.setOpaque(false);
        bottomUtils.setLayout(new BoxLayout(bottomUtils, BoxLayout.Y_AXIS));
        bottomUtils.setBorder(BorderFactory.createEmptyBorder(8, 8, 10, 8));
        openFolderBtn.setAlignmentX(Component.LEFT_ALIGNMENT);
        openFolderBtn.setMaximumSize(new Dimension(Integer.MAX_VALUE, 30));
        openFolderBtn.addActionListener(e -> openExisting());
        themeBtn.setAlignmentX(Component.LEFT_ALIGNMENT);
        themeBtn.setMaximumSize(new Dimension(Integer.MAX_VALUE, 30));
        bottomUtils.add(openFolderBtn);
        bottomUtils.add(Box.createVerticalStrut(2));
        bottomUtils.add(themeBtn);

        sidebar.add(searchWrap, BorderLayout.NORTH);
        sidebar.add(navList, BorderLayout.CENTER);
        sidebar.add(bottomUtils, BorderLayout.SOUTH);

        // Right Workspace (#FFFFFF)
        rightPane = new JPanel(new BorderLayout());

        // Top Bar (44px, 1px bottom divider)
        topBar = new JPanel(new BorderLayout(12, 0));
        topBar.setPreferredSize(new Dimension(0, 44));
        topBar.setBorder(BorderFactory.createEmptyBorder(0, 16, 0, 16));

        JPanel topLeft = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 10));
        topLeft.setOpaque(false);
        topLeft.add(new JLabel(TatsIcons.of(TatsIcons.Kind.BRAND_MARK, 16)));
        topLeft.add(breadcrumb);

        JPanel topRight = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 7));
        topRight.setOpaque(false);
        openSelectedBtn.setEnabled(false);
        openSelectedBtn.addActionListener(e -> openSelectedRecent());
        createBtn.addActionListener(e -> createNew());
        topRight.add(openSelectedBtn);
        topRight.add(createBtn);

        topBar.add(topLeft, BorderLayout.WEST);
        topBar.add(topRight, BorderLayout.EAST);

        // Inline subtle metadata / scope bar
        scopeBar = new JPanel(new BorderLayout());
        scopeBar.setBorder(BorderFactory.createEmptyBorder(8, 16, 8, 16));
        countMeta.setFont(TatsTheme.monoFont(11));
        JLabel hint = new JLabel("Double-click or press Enter to open");
        hint.setFont(TatsTheme.font(Font.PLAIN, 11.5f));
        scopeBar.add(countMeta, BorderLayout.WEST);
        scopeBar.add(hint, BorderLayout.EAST);

        JPanel headerStack = new JPanel();
        headerStack.setLayout(new BoxLayout(headerStack, BoxLayout.Y_AXIS));
        headerStack.setOpaque(false);
        headerStack.add(topBar);
        headerStack.add(scopeBar);

        // Project list
        recentList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        recentList.setCellRenderer(new RecentRenderer());
        recentList.setFixedCellHeight(54);
        recentList.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        recentList.addListSelectionListener(e -> openSelectedBtn.setEnabled(recentList.getSelectedValue() != null));
        recentList.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2 && recentList.getSelectedValue() != null) {
                    openSelectedRecent();
                }
            }
        });
        recentList.getInputMap(JComponent.WHEN_FOCUSED)
                .put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), "openRecent");
        recentList.getActionMap().put("openRecent", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                openSelectedRecent();
            }
        });
        TatsTheme.makeAccessible(recentList, "Recent Projects", "Select a project and press Enter to open");

        listScroll = new JScrollPane(recentList);
        listScroll.setBorder(BorderFactory.createEmptyBorder(8, 12, 12, 12));
        emptyPanel = buildEmptyPanel();

        listCardPanel.setOpaque(false);
        listCardPanel.add(listScroll, "list");
        listCardPanel.add(emptyPanel, "empty");

        rightPane.add(headerStack, BorderLayout.NORTH);
        rightPane.add(listCardPanel, BorderLayout.CENTER);

        setLayout(new BorderLayout());
        add(sidebar, BorderLayout.WEST);
        add(rightPane, BorderLayout.CENTER);
    }

    private void addNavItem(JPanel parent, String key, String label, TatsIcons.Kind icon) {
        JButton btn = new JButton(label);
        btn.setAlignmentX(Component.LEFT_ALIGNMENT);
        btn.setMaximumSize(new Dimension(Integer.MAX_VALUE, 30));
        btn.putClientProperty("tats.icon", icon);
        btn.addActionListener(e -> {
            activeFilter = key;
            updateNavStyles();
            applyFilter();
        });
        navButtons.put(key, btn);
        parent.add(btn);
        parent.add(Box.createVerticalStrut(2));
    }

    private JPanel buildEmptyPanel() {
        String title = allRecent.isEmpty() ? "No projects yet" : "No matching projects";
        String body = allRecent.isEmpty()
                ? "Create a project to record web, API, or desktop test flows."
                : "Try clearing the search query or switching category in the sidebar.";
        return TatsTheme.emptyState(
                TatsIcons.Kind.FOLDER,
                title,
                body,
                allRecent.isEmpty() ? "New project" : null,
                allRecent.isEmpty() ? this::createNew : null);
    }

    private void updateNavStyles() {
        for (Map.Entry<String, JButton> e : navButtons.entrySet()) {
            boolean active = e.getKey().equals(activeFilter);
            TatsIcons.Kind kind = (TatsIcons.Kind) e.getValue().getClientProperty("tats.icon");
            TatsTheme.styleSidebarNavButton(
                    e.getValue(),
                    TatsIcons.of(kind, 15, active ? TatsTheme.textPrimary() : TatsTheme.iconDefault()),
                    active);
        }
        String section = switch (activeFilter) {
            case "WEB" -> "Web";
            case "API" -> "API";
            case "DESKTOP" -> "Desktop";
            default -> "Projects";
        };
        TatsTheme.updateBreadcrumb(breadcrumb, "TATS", section);
    }

    private void applyThemeColors() {
        sidebar.setBackground(TatsTheme.rail());
        sidebar.setOpaque(true);
        sidebar.setBorder(BorderFactory.createMatteBorder(0, 0, 0, 1, TatsTheme.borderSubtle()));

        bottomUtils.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, TatsTheme.borderSubtle()),
                BorderFactory.createEmptyBorder(8, 8, 10, 8)));

        rightPane.setBackground(TatsTheme.canvas());
        rightPane.setOpaque(true);

        topBar.setBackground(TatsTheme.surface());
        topBar.setOpaque(true);
        topBar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, TatsTheme.borderSubtle()),
                BorderFactory.createEmptyBorder(0, 16, 0, 16)));

        scopeBar.setBackground(TatsTheme.surface());
        scopeBar.setOpaque(true);
        scopeBar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, TatsTheme.hairline()),
                BorderFactory.createEmptyBorder(8, 16, 8, 16)));

        groupProjectsLbl.setForeground(TatsTheme.textHelper());
        countMeta.setForeground(TatsTheme.textHelper());

        TatsTheme.styleSearchField(searchField, "Search");
        updateNavStyles();
        TatsTheme.styleSidebarNavButton(openFolderBtn,
                TatsIcons.of(TatsIcons.Kind.FOLDER, 14, TatsTheme.iconDefault()), false);
        TatsTheme.updateThemeToggleButton(themeBtn);
        TatsTheme.stylePrimaryButton(createBtn, TatsIcons.of(TatsIcons.Kind.PLUS, 14, TatsTheme.primaryInk()));
        TatsTheme.styleSecondaryButton(openSelectedBtn, TatsIcons.of(TatsIcons.Kind.PLAY, 13, TatsTheme.iconDefault()));

        TatsTheme.styleScrollPane(listScroll);
        listScroll.setBorder(BorderFactory.createEmptyBorder(8, 12, 12, 12));
        recentList.setBackground(TatsTheme.surface());
        recentList.setSelectionBackground(TatsTheme.activeFill());
        recentList.setSelectionForeground(TatsTheme.textPrimary());

        rebuildEmptyState();
        recentList.repaint();
    }

    private void rebuildEmptyState() {
        listCardPanel.remove(emptyPanel);
        emptyPanel = buildEmptyPanel();
        listCardPanel.add(emptyPanel, "empty");
        listCards.show(listCardPanel, recentModel.isEmpty() ? "empty" : "list");
    }

    private void refreshRecent() {
        allRecent.clear();
        for (String p : recent.list()) {
            allRecent.add(inspectRecent(p));
        }
        applyFilter();
    }

    private void applyFilter() {
        String q = searchField.getText() == null ? "" : searchField.getText().trim().toLowerCase();
        recentModel.clear();
        for (RecentItem item : allRecent) {
            boolean typeMatch = "ALL".equals(activeFilter) || activeFilter.equals(item.typeKey);
            boolean textMatch = q.isEmpty()
                    || item.name.toLowerCase().contains(q)
                    || item.path.toLowerCase().contains(q)
                    || item.typeLabel.toLowerCase().contains(q);
            if (typeMatch && textMatch) {
                recentModel.addElement(item);
            }
        }
        int n = recentModel.size();
        countMeta.setText(n + (n == 1 ? " project" : " projects"));
        openSelectedBtn.setVisible(n > 0);
        if (n > 0) {
            recentList.setSelectedIndex(0);
        }
        rebuildEmptyState();
    }

    private RecentItem inspectRecent(String rawPath) {
        String name = rawPath;
        String typeLabel = "PROJECT";
        String typeKey = "OTHER";
        try {
            Path dir = Paths.get(rawPath);
            if (dir.getFileName() != null) {
                name = dir.getFileName().toString();
            }
            if (projectStore.isProjectDir(dir)) {
                Project p = projectStore.open(dir);
                if (p.getName() != null && !p.getName().isBlank()) {
                    name = p.getName();
                }
                if (p.getType() != null) {
                    typeLabel = p.getType().name();
                    typeKey = p.getType().name();
                }
            }
        } catch (Exception ignored) {
            // fallback to path basename
        }
        return new RecentItem(rawPath, name, typeLabel, typeKey);
    }

    private void openSelectedRecent() {
        RecentItem item = recentList.getSelectedValue();
        if (item == null) {
            return;
        }
        try {
            openProjectDir(Paths.get(item.path));
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Invalid project path:\n" + item.path,
                    "Cannot open", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void createNew() {
        Project p = new NewProjectDialog(this).showDialog();
        if (p != null) {
            recent.add(p.getRoot().toString());
            refreshRecent();
            launchProject(p);
        }
    }

    private void openExisting() {
        JFileChooser fc = new JFileChooser();
        fc.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        fc.setDialogTitle("Open TATS Project Folder");
        if (fc.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            openProjectDir(fc.getSelectedFile().toPath());
        }
    }

    private void openProjectDir(Path dir) {
        if (!projectStore.isProjectDir(dir)) {
            JOptionPane.showMessageDialog(this,
                    "Not a TATS project folder (missing " + ProjectStore.DESCRIPTOR + "):\n" + dir,
                    "Cannot open project", JOptionPane.ERROR_MESSAGE);
            return;
        }
        try {
            Project p = projectStore.open(dir);
            recent.add(dir.toString());
            refreshRecent();
            launchProject(p);
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Could not open project:\n" + ex.getMessage(),
                    "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void launchProject(Project p) {
        Runnable backToLauncher = () -> {
            refreshRecent();
            applyThemeColors();
            setVisible(true);
            toFront();
        };
        try {
            JFrame target = switch (p.getType()) {
                case WEB -> new MainWindow(p, backToLauncher);
                case DESKTOP -> new DesktopMainWindow(p, backToLauncher);
                case API -> new ApiMainWindow(p, backToLauncher);
                default -> null;
            };
            if (target == null) {
                JOptionPane.showMessageDialog(this,
                        "The " + p.getType().label() + " module is coming soon.\nProject folder: " + p.getRoot(),
                        "Coming soon", JOptionPane.INFORMATION_MESSAGE);
                return;
            }
            setVisible(false);
            target.setVisible(true);
        } catch (Exception ex) {
            setVisible(true);
            JOptionPane.showMessageDialog(this, "Could not open workspace:\n" + ex.getMessage(),
                    "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private record RecentItem(String path, String name, String typeLabel, String typeKey) {}

    /** Borderless monochrome project row (#EFEFF2 active fill, inline monospace type & path). */
    private static class RecentRenderer extends DefaultListCellRenderer {
        @Override
        public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                                                      boolean selected, boolean focus) {
            super.getListCellRendererComponent(list, value, index, selected, focus);
            RecentItem item = (RecentItem) value;
            String ink = TatsTheme.hex(TatsTheme.textPrimary());
            String muted = TatsTheme.hex(TatsTheme.textSecondary());
            String helper = TatsTheme.hex(TatsTheme.textHelper());
            setText("<html><div style='padding:1px 0'>"
                    + "<span style='color:" + ink + ";font-size:12.5pt'><b>" + TatsTheme.escapeHtml(item.name) + "</b></span>"
                    + " &nbsp;<span style='color:" + helper + ";font-family:monospace;font-size:10pt'>"
                    + TatsTheme.escapeHtml(item.typeLabel) + "</span>"
                    + "<br/><span style='color:" + muted + ";font-family:monospace;font-size:10pt'>"
                    + TatsTheme.escapeHtml(item.path) + "</span>"
                    + "</div></html>");
            setOpaque(true);
            setBackground(selected ? TatsTheme.activeFill() : TatsTheme.surface());
            setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createMatteBorder(0, 0, 1, 0, TatsTheme.hairline()),
                    BorderFactory.createEmptyBorder(6, 12, 6, 12)));
            return this;
        }
    }
}
