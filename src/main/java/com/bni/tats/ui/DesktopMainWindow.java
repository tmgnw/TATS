package com.bni.tats.ui;

import com.bni.tats.codegen.DesktopScriptGenerator;
import com.bni.tats.exec.DesktopRunner;
import com.bni.tats.exec.MacApps;
import com.bni.tats.model.Project;
import com.bni.tats.model.Step;
import com.bni.tats.model.TestCase;
import com.bni.tats.persistence.TestCaseStore;
import com.bni.tats.recorder.DesktopRecorder;
import com.bni.tats.report.ReportGenerator;
import com.bni.tats.report.RunReport;
import com.bni.tats.report.SuiteReport;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.DefaultComboBoxModel;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.ListSelectionModel;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingUtilities;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.TableColumnModel;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Frame;
import java.awt.GridLayout;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Precision monochrome Desktop (macOS) automation workspace. */
public class DesktopMainWindow extends JFrame {

    private static final DateTimeFormatter TS_FILE = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss");
    private static final DateTimeFormatter TS_HUMAN = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final Project project;
    private final Runnable onClose;
    private final StepTableModel stepModel = new StepTableModel();
    private final DesktopScriptGenerator generator = new DesktopScriptGenerator();
    private final DesktopRunner engine = new DesktopRunner();
    private final ReportGenerator reportGenerator = new ReportGenerator();
    private final TestCaseStore testCaseStore;
    private final ExecutorService exec = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "desktop-worker");
        t.setDaemon(true);
        return t;
    });

    private volatile DesktopRecorder recorder;
    private boolean isRecording;
    private String currentTestCaseName;
    private SuiteReport lastReport;
    private final List<String> allTestCases = new ArrayList<>();
    private String currentStatusText = "Ready";
    private TatsTheme.Tone currentStatusTone = TatsTheme.Tone.NEUTRAL;

    // Sidebar
    private final JTextField searchField = TatsTheme.createSearchField("Search cases");
    private final JButton backBtn = new JButton("All projects");
    private final JButton themeBtn = TatsTheme.createThemeToggleButton();

    // Header
    private final JLabel breadcrumb = TatsTheme.breadcrumbLabel("TATS");
    private final JLabel statusPill = TatsTheme.statusPill("Ready", TatsTheme.Tone.NEUTRAL);
    private final JButton saveBtn = new JButton("Export .groovy");
    private final JButton reportBtn = new JButton("Report");

    // Scope bar
    private final JComboBox<String> appCombo = new JComboBox<>();
    private final JButton refreshAppsBtn = new JButton("Refresh");
    private final JCheckBox captureObjBox = new JCheckBox("Capture AX objects", true);
    private final JButton recordBtn = new JButton("Record");
    private final JButton stopBtn = new JButton("Stop");
    private final JButton runBtn = new JButton("Run");
    private final JSpinner retrySpinner = new JSpinner(new SpinnerNumberModel(1, 1, 20, 1));

    // Step & drawer controls
    private final JButton upBtn = new JButton("Up");
    private final JButton downBtn = new JButton("Down");
    private final JButton deleteBtn = new JButton("Delete");
    private final JButton clearBtn = new JButton("Clear");
    private final JButton genBtn = new JButton("Refresh");
    private final JButton copyScriptBtn = new JButton("Copy");
    private final JButton clearLogBtn = new JButton("Clear");

    // Test cases rail
    private final DefaultListModel<String> tcListModel = new DefaultListModel<>();
    private final JList<String> tcList = new JList<>(tcListModel);
    private final CardLayout tcCards = new CardLayout();
    private final JPanel tcCardPanel = new JPanel(tcCards);
    private final JButton newTcBtn = new JButton("New");
    private final JButton openTcBtn = new JButton("Open");
    private final JButton saveTcBtn = new JButton("Save");
    private final JButton renameTcBtn = new JButton("Rename");
    private final JButton deleteTcBtn = new JButton("Delete");

    private final CardLayout stepsCards = new CardLayout();
    private final JPanel stepsCardPanel = new JPanel(stepsCards);
    private final JTabbedPane bottomTabs = new JTabbedPane();
    private final JTextArea scriptArea = new JTextArea();
    private final JTextArea logArea = new JTextArea();
    private final JTable stepTable = new JTable(stepModel);

    private JPanel railPanel;
    private JPanel railBottom;
    private JPanel rightShell;
    private JPanel headerBar;
    private JPanel scopeBar;
    private JPanel stepsPane;
    private JPanel drawerPane;
    private JPanel stepsEmptyPanel;
    private JPanel tcEmptyPanel;
    private JScrollPane stepScroll;
    private JScrollPane scriptScroll;
    private JScrollPane logScroll;
    private JScrollPane tcScroll;
    private JSplitPane mainSplit;
    private final Runnable themeListener = this::applyThemeColors;

    public DesktopMainWindow(Project project, Runnable onClose) {
        super("TATS");
        this.project = project;
        this.onClose = onClose;
        this.testCaseStore = new TestCaseStore(project);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setSize(1300, 820);
        setMinimumSize(new Dimension(980, 620));
        setLocationRelativeTo(null);
        buildUi();
        wireActions();
        applyThemeColors();
        setRecordingUi(false);
        reportBtn.setEnabled(false);
        TatsTheme.installSlashSearch(getRootPane(), searchField);
        try {
            project.ensureDirs();
        } catch (IOException ex) {
            log("Could not create project folders: " + ex.getMessage());
        }
        refreshApps();
        refreshTestCases();
        updateTitle();
        syncStepsView();
        TatsTheme.onThemeChange(themeListener);
        log("Opened desktop project '" + project.getName() + "'.");
    }

    private void buildUi() {
        // Left Sidebar (230px, #F8F8FA)
        JPanel searchWrap = new JPanel(new BorderLayout());
        searchWrap.setOpaque(false);
        searchWrap.setBorder(BorderFactory.createEmptyBorder(10, 10, 6, 10));
        searchField.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { applyCaseFilter(); }
            @Override public void removeUpdate(DocumentEvent e) { applyCaseFilter(); }
            @Override public void changedUpdate(DocumentEvent e) { applyCaseFilter(); }
        });
        searchWrap.add(searchField, BorderLayout.CENTER);

        tcList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        tcList.setFixedCellHeight(30);
        tcList.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        tcList.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2) {
                    openTestCase(tcList.getSelectedValue());
                }
            }
        });
        tcList.getInputMap(JComponent.WHEN_FOCUSED)
                .put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), "openTc");
        tcList.getActionMap().put("openTc", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                openTestCase(tcList.getSelectedValue());
            }
        });

        tcScroll = new JScrollPane(tcList);
        tcEmptyPanel = TatsTheme.emptyState(
                TatsIcons.Kind.DESKTOP,
                "No saved cases",
                "Record steps, then click Save below.",
                null, null, 155);
        tcCardPanel.setOpaque(false);
        tcCardPanel.add(tcScroll, "list");
        tcCardPanel.add(tcEmptyPanel, "empty");

        JPanel tcBtns = new JPanel(new GridLayout(0, 2, 4, 4));
        tcBtns.setOpaque(false);
        tcBtns.add(saveTcBtn);
        tcBtns.add(newTcBtn);
        tcBtns.add(openTcBtn);
        tcBtns.add(renameTcBtn);
        tcBtns.add(deleteTcBtn);

        JPanel tcBody = new JPanel(new BorderLayout(0, 8));
        tcBody.setOpaque(false);
        tcBody.setBorder(BorderFactory.createEmptyBorder(4, 8, 8, 8));
        tcBody.add(TatsTheme.sidebarGroupHeader("Test Cases"), BorderLayout.NORTH);
        tcBody.add(tcCardPanel, BorderLayout.CENTER);
        tcBody.add(tcBtns, BorderLayout.SOUTH);

        railBottom = new JPanel();
        railBottom.setOpaque(false);
        railBottom.setLayout(new BoxLayout(railBottom, BoxLayout.Y_AXIS));
        backBtn.setAlignmentX(Component.LEFT_ALIGNMENT);
        backBtn.setMaximumSize(new Dimension(Integer.MAX_VALUE, 28));
        themeBtn.setAlignmentX(Component.LEFT_ALIGNMENT);
        themeBtn.setMaximumSize(new Dimension(Integer.MAX_VALUE, 28));
        railBottom.add(backBtn);
        railBottom.add(Box.createVerticalStrut(2));
        railBottom.add(themeBtn);

        railPanel = new JPanel(new BorderLayout());
        railPanel.setPreferredSize(new Dimension(232, 0));
        railPanel.add(searchWrap, BorderLayout.NORTH);
        railPanel.add(tcBody, BorderLayout.CENTER);
        railPanel.add(railBottom, BorderLayout.SOUTH);

        // Right Workspace (#FFFFFF)
        rightShell = new JPanel(new BorderLayout());

        // 44px Header Bar
        headerBar = new JPanel(new BorderLayout(10, 0));
        headerBar.setPreferredSize(new Dimension(0, 44));
        JPanel headerLeft = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 10));
        headerLeft.setOpaque(false);
        headerLeft.add(breadcrumb);
        headerLeft.add(statusPill);
        JPanel headerRight = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 7));
        headerRight.setOpaque(false);
        headerRight.add(saveBtn);
        headerRight.add(reportBtn);
        headerBar.add(headerLeft, BorderLayout.WEST);
        headerBar.add(headerRight, BorderLayout.EAST);

        // Scope Bar
        scopeBar = new JPanel(new BorderLayout(10, 0));
        JPanel appGroup = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        appGroup.setOpaque(false);
        JLabel appLbl = new JLabel("Target app");
        appLbl.setFont(TatsTheme.font(Font.PLAIN, 12));
        appCombo.setEditable(true);
        appCombo.setPreferredSize(new Dimension(210, 30));
        appCombo.setFont(TatsTheme.font(Font.PLAIN, 12));
        TatsTheme.styleCheckBox(captureObjBox);
        appGroup.add(appLbl);
        appGroup.add(appCombo);
        appGroup.add(refreshAppsBtn);
        appGroup.add(Box.createHorizontalStrut(4));
        appGroup.add(captureObjBox);

        JPanel actionGroup = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        actionGroup.setOpaque(false);
        retrySpinner.setPreferredSize(new Dimension(54, 30));
        actionGroup.add(recordBtn);
        actionGroup.add(stopBtn);
        actionGroup.add(Box.createHorizontalStrut(4));
        actionGroup.add(runBtn);
        actionGroup.add(Box.createHorizontalStrut(4));
        actionGroup.add(new JLabel("Retries"));
        actionGroup.add(retrySpinner);

        scopeBar.add(appGroup, BorderLayout.WEST);
        scopeBar.add(actionGroup, BorderLayout.EAST);

        JPanel topStack = new JPanel();
        topStack.setOpaque(false);
        topStack.setLayout(new BoxLayout(topStack, BoxLayout.Y_AXIS));
        topStack.add(headerBar);
        topStack.add(scopeBar);

        // Steps Table
        stepTable.setAutoResizeMode(JTable.AUTO_RESIZE_LAST_COLUMN);
        stepTable.setFillsViewportHeight(true);
        stepTable.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
        TableColumnModel cm = stepTable.getColumnModel();
        cm.getColumn(0).setPreferredWidth(38);
        cm.getColumn(0).setMaxWidth(46);
        cm.getColumn(1).setPreferredWidth(120);
        cm.getColumn(2).setPreferredWidth(210);
        cm.getColumn(3).setPreferredWidth(170);
        cm.getColumn(4).setPreferredWidth(240);

        stepTable.getInputMap(JComponent.WHEN_FOCUSED)
                .put(KeyStroke.getKeyStroke(KeyEvent.VK_DELETE, 0), "deleteStep");
        stepTable.getActionMap().put("deleteStep", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                deleteSelectedSteps();
            }
        });

        JPanel stepsHeader = new JPanel(new BorderLayout(8, 0));
        stepsHeader.setOpaque(false);
        stepsHeader.setBorder(BorderFactory.createEmptyBorder(10, 16, 8, 16));
        stepsHeader.add(TatsTheme.sectionHeader("Steps", "Double-click Label or Value to edit."), BorderLayout.WEST);

        JPanel editBar = new JPanel(new FlowLayout(FlowLayout.RIGHT, 2, 0));
        editBar.setOpaque(false);
        editBar.add(upBtn);
        editBar.add(downBtn);
        editBar.add(deleteBtn);
        editBar.add(clearBtn);
        stepsHeader.add(editBar, BorderLayout.EAST);

        stepScroll = new JScrollPane(stepTable);
        stepsEmptyPanel = buildEmptySteps();
        stepsCardPanel.setOpaque(false);
        stepsCardPanel.add(stepScroll, "table");
        stepsCardPanel.add(stepsEmptyPanel, "empty");

        stepsPane = new JPanel(new BorderLayout());
        stepsPane.add(stepsHeader, BorderLayout.NORTH);
        stepsPane.add(stepsCardPanel, BorderLayout.CENTER);

        // Drawer
        logArea.setEditable(false);
        logScroll = new JScrollPane(logArea);
        JPanel logBar = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 4));
        logBar.setOpaque(false);
        logBar.add(clearLogBtn);
        JPanel logTab = new JPanel(new BorderLayout());
        logTab.setOpaque(false);
        logTab.add(logBar, BorderLayout.NORTH);
        logTab.add(logScroll, BorderLayout.CENTER);

        scriptArea.setEditable(false);
        scriptScroll = new JScrollPane(scriptArea);
        JPanel scriptBar = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 4));
        scriptBar.setOpaque(false);
        scriptBar.add(genBtn);
        scriptBar.add(copyScriptBtn);
        JPanel scriptTab = new JPanel(new BorderLayout());
        scriptTab.setOpaque(false);
        scriptTab.add(scriptBar, BorderLayout.NORTH);
        scriptTab.add(scriptScroll, BorderLayout.CENTER);

        bottomTabs.addTab("Run Log", logTab);
        bottomTabs.addTab("Groovy Script", scriptTab);
        TatsTheme.styleTabs(bottomTabs);
        drawerPane = new JPanel(new BorderLayout());
        drawerPane.setBorder(BorderFactory.createEmptyBorder(4, 12, 8, 12));
        drawerPane.add(bottomTabs, BorderLayout.CENTER);
        drawerPane.setPreferredSize(new Dimension(960, 210));

        mainSplit = new JSplitPane(JSplitPane.VERTICAL_SPLIT, stepsPane, drawerPane);
        mainSplit.setResizeWeight(0.68);
        TatsTheme.styleSplitPane(mainSplit);

        rightShell.add(topStack, BorderLayout.NORTH);
        rightShell.add(mainSplit, BorderLayout.CENTER);

        setLayout(new BorderLayout());
        add(railPanel, BorderLayout.WEST);
        add(rightShell, BorderLayout.CENTER);
    }

    private JPanel buildEmptySteps() {
        return TatsTheme.emptyState(
                TatsIcons.Kind.DESKTOP,
                "No recorded steps",
                "Pick a target application above, click Record, interact with it, then click Stop.",
                "Record",
                this::startRecording);
    }

    private void applyThemeColors() {
        getContentPane().setBackground(TatsTheme.canvas());

        railPanel.setBackground(TatsTheme.rail());
        railPanel.setOpaque(true);
        railPanel.setBorder(BorderFactory.createMatteBorder(0, 0, 0, 1, TatsTheme.borderSubtle()));

        railBottom.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, TatsTheme.borderSubtle()),
                BorderFactory.createEmptyBorder(8, 8, 8, 8)));

        rightShell.setBackground(TatsTheme.canvas());
        rightShell.setOpaque(true);

        headerBar.setBackground(TatsTheme.surface());
        headerBar.setOpaque(true);
        headerBar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, TatsTheme.borderSubtle()),
                BorderFactory.createEmptyBorder(0, 16, 0, 16)));

        scopeBar.setBackground(TatsTheme.surface());
        scopeBar.setOpaque(true);
        scopeBar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, TatsTheme.borderSubtle()),
                BorderFactory.createEmptyBorder(8, 16, 8, 16)));

        stepsPane.setBackground(TatsTheme.surface());
        stepsPane.setOpaque(true);
        drawerPane.setBackground(TatsTheme.surface());
        drawerPane.setOpaque(true);

        TatsTheme.styleCheckBox(captureObjBox);
        updateBreadcrumb();
        TatsTheme.updateStatusPill(statusPill, currentStatusText, currentStatusTone);

        TatsTheme.styleSearchField(searchField, "Search cases");
        TatsTheme.styleSidebarNavButton(backBtn,
                TatsIcons.of(TatsIcons.Kind.ARROW_LEFT, 14, TatsTheme.iconDefault()), false);
        TatsTheme.updateThemeToggleButton(themeBtn);

        TatsTheme.styleSecondaryButton(saveBtn, TatsIcons.of(TatsIcons.Kind.EXPORT, 14, TatsTheme.iconDefault()));
        TatsTheme.styleSecondaryButton(reportBtn, TatsIcons.of(TatsIcons.Kind.REPORT, 14, TatsTheme.iconDefault()));
        TatsTheme.styleSecondaryButton(refreshAppsBtn, TatsIcons.of(TatsIcons.Kind.REFRESH, 13, TatsTheme.iconDefault()));
        TatsTheme.styleRecordButton(recordBtn, isRecording);
        TatsTheme.styleSecondaryButton(stopBtn, TatsIcons.of(TatsIcons.Kind.STOP, 13, TatsTheme.iconDefault()));
        TatsTheme.styleRunButton(runBtn, TatsIcons.of(TatsIcons.Kind.PLAY, 13, TatsTheme.primaryInk()));

        TatsTheme.styleGhostButton(upBtn, TatsIcons.of(TatsIcons.Kind.ARROW_UP, 13, TatsTheme.iconDefault()));
        TatsTheme.styleGhostButton(downBtn, TatsIcons.of(TatsIcons.Kind.ARROW_DOWN, 13, TatsTheme.iconDefault()));
        TatsTheme.styleDangerGhostButton(deleteBtn, TatsIcons.of(TatsIcons.Kind.TRASH, 13, TatsTheme.crimsonText()));
        TatsTheme.styleGhostButton(clearBtn, null);
        TatsTheme.styleGhostButton(genBtn, TatsIcons.of(TatsIcons.Kind.REFRESH, 13, TatsTheme.iconDefault()));
        TatsTheme.styleSecondaryButton(copyScriptBtn, TatsIcons.of(TatsIcons.Kind.COPY, 13, TatsTheme.iconDefault()));
        TatsTheme.styleGhostButton(clearLogBtn, null);

        TatsTheme.stylePrimaryButton(saveTcBtn, null);
        TatsTheme.styleSecondaryButton(newTcBtn, null);
        TatsTheme.styleSecondaryButton(openTcBtn, null);
        TatsTheme.styleSecondaryButton(renameTcBtn, null);
        TatsTheme.styleDangerGhostButton(deleteTcBtn, null);

        TatsTheme.styleTable(stepTable);
        TableColumnModel cm = stepTable.getColumnModel();
        cm.getColumn(0).setCellRenderer(TatsTheme.stepCellRenderer(false));
        cm.getColumn(1).setCellRenderer(TatsTheme.stepCellRenderer(false));
        cm.getColumn(2).setCellRenderer(TatsTheme.stepCellRenderer(false));
        cm.getColumn(3).setCellRenderer(TatsTheme.stepCellRenderer(false));
        cm.getColumn(4).setCellRenderer(TatsTheme.stepCellRenderer(true));

        TatsTheme.styleCodeArea(scriptArea);
        TatsTheme.styleCodeArea(logArea);
        TatsTheme.styleScrollPane(stepScroll);
        TatsTheme.styleScrollPane(scriptScroll);
        TatsTheme.styleScrollPane(logScroll);
        TatsTheme.styleScrollPane(tcScroll);
        TatsTheme.styleSplitPane(mainSplit);

        tcList.setBackground(TatsTheme.rail());
        tcScroll.getViewport().setBackground(TatsTheme.rail());

        stepsCardPanel.remove(stepsEmptyPanel);
        stepsEmptyPanel = buildEmptySteps();
        stepsCardPanel.add(stepsEmptyPanel, "empty");
        syncStepsView();

        tcCardPanel.remove(tcEmptyPanel);
        tcEmptyPanel = TatsTheme.emptyState(
                TatsIcons.Kind.DESKTOP,
                "No saved cases",
                "Record steps, then click Save below.",
                null, null, 155);
        tcEmptyPanel.setBackground(TatsTheme.rail());
        tcCardPanel.add(tcEmptyPanel, "empty");
        tcCards.show(tcCardPanel, tcListModel.isEmpty() ? "empty" : "list");
    }

    private void wireActions() {
        backBtn.addActionListener(e -> dispatchEvent(new WindowEvent(this, WindowEvent.WINDOW_CLOSING)));
        refreshAppsBtn.addActionListener(e -> refreshApps());
        recordBtn.addActionListener(e -> startRecording());
        stopBtn.addActionListener(e -> stopRecording());
        genBtn.addActionListener(e -> {
            generateScript();
            bottomTabs.setSelectedIndex(1);
        });
        copyScriptBtn.addActionListener(e -> {
            if (!scriptArea.getText().isBlank()) {
                Toolkit.getDefaultToolkit().getSystemClipboard()
                        .setContents(new StringSelection(scriptArea.getText()), null);
                log("Copied Groovy script.");
            }
        });
        clearLogBtn.addActionListener(e -> logArea.setText(""));
        runBtn.addActionListener(e -> runTestCase());
        reportBtn.addActionListener(e -> chooseAndSaveReport());
        saveBtn.addActionListener(e -> saveGroovy());
        clearBtn.addActionListener(e -> {
            stepModel.clear();
            scriptArea.setText("");
            syncStepsView();
        });
        deleteBtn.addActionListener(e -> deleteSelectedSteps());
        upBtn.addActionListener(e -> moveSelected(-1));
        downBtn.addActionListener(e -> moveSelected(1));
        stepModel.setOnChange(() -> {
            syncStepsView();
            generateScript();
        });

        newTcBtn.addActionListener(e -> newTestCase());
        openTcBtn.addActionListener(e -> openTestCase(tcList.getSelectedValue()));
        saveTcBtn.addActionListener(e -> saveTestCase());
        renameTcBtn.addActionListener(e -> renameTestCase());
        deleteTcBtn.addActionListener(e -> deleteTestCase());

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                TatsTheme.removeThemeListener(themeListener);
                try {
                    if (recorder != null) {
                        recorder.stop();
                    }
                } catch (Exception ignored) {
                    // best effort
                }
                exec.shutdownNow();
                if (onClose != null) {
                    onClose.run();
                }
            }
        });
    }

    private void syncStepsView() {
        boolean empty = stepModel.getRowCount() == 0;
        stepsCards.show(stepsCardPanel, empty ? "empty" : "table");
        clearBtn.setEnabled(!empty && !isRecording);
        deleteBtn.setEnabled(!empty && !isRecording);
        upBtn.setEnabled(!empty && !isRecording);
        downBtn.setEnabled(!empty && !isRecording);
    }

    private void setStatus(String text, TatsTheme.Tone tone) {
        currentStatusText = text;
        currentStatusTone = tone;
        SwingUtilities.invokeLater(() -> TatsTheme.updateStatusPill(statusPill, text, tone));
    }

    private void refreshApps() {
        exec.submit(() -> {
            List<String> apps = MacApps.running();
            SwingUtilities.invokeLater(() -> {
                Object current = appCombo.getEditor().getItem();
                appCombo.setModel(new DefaultComboBoxModel<>(apps.toArray(new String[0])));
                if (current != null && !current.toString().isBlank()) {
                    appCombo.getEditor().setItem(current);
                }
            });
        });
    }

    private String targetApp() {
        Object o = appCombo.getEditor().getItem();
        return o == null ? "" : o.toString().trim();
    }

    private void startRecording() {
        final String app = targetApp();
        if (app.isEmpty()) {
            log("Pick or type a target app first.");
            return;
        }
        setRecordingUi(true);
        setStatus("Recording", TatsTheme.Tone.RECORD);
        bottomTabs.setSelectedIndex(0);
        exec.submit(() -> {
            try {
                recorder = new DesktopRecorder(app, captureObjBox.isSelected(),
                        step -> SwingUtilities.invokeLater(() -> {
                            stepModel.addStep(step);
                            syncStepsView();
                        }),
                        this::log);
                recorder.start();
                log("Recording '" + app + "'. Click Stop when finished.");
            } catch (Throwable t) {
                log("Recorder error: " + t.getMessage());
                recorder = null;
                SwingUtilities.invokeLater(() -> {
                    setRecordingUi(false);
                    setStatus("Error", TatsTheme.Tone.DANGER);
                });
            }
        });
    }

    private void stopRecording() {
        stopBtn.setEnabled(false);
        exec.submit(() -> {
            try {
                if (recorder != null) {
                    recorder.stop();
                }
            } catch (Throwable t) {
                log("Error stopping: " + t.getMessage());
            } finally {
                recorder = null;
                SwingUtilities.invokeLater(() -> {
                    setRecordingUi(false);
                    setStatus("Ready", TatsTheme.Tone.NEUTRAL);
                    syncStepsView();
                    generateScript();
                    log("Stopped. " + stepModel.getRowCount() + " step(s) captured.");
                    promptSaveAsTestCase();
                });
            }
        });
    }

    private void generateScript() {
        scriptArea.setText(generator.generate(stepModel.getSteps()));
        scriptArea.setCaretPosition(0);
    }

    private void deleteSelectedSteps() {
        if (stepTable.isEditing()) {
            stepTable.getCellEditor().stopCellEditing();
        }
        int[] rows = stepTable.getSelectedRows();
        if (rows.length == 0) { return; }
        stepModel.removeRows(rows);
    }

    private void moveSelected(int dir) {
        if (stepTable.isEditing()) {
            stepTable.getCellEditor().stopCellEditing();
        }
        int[] rows = stepTable.getSelectedRows();
        if (rows.length == 0) { return; }
        int[] moved = dir < 0 ? stepModel.moveUp(rows) : stepModel.moveDown(rows);
        stepTable.clearSelection();
        for (int r : moved) {
            stepTable.addRowSelectionInterval(r, r);
        }
    }

    private void promptSaveAsTestCase() {
        if (stepModel.getRowCount() == 0) { return; }
        String msg = currentTestCaseName == null
                ? "Save this recording as a Test Case?"
                : "Update test case '" + currentTestCaseName + "' with this recording?";
        if (JOptionPane.showConfirmDialog(this, msg, "Save Test Case",
                JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE) == JOptionPane.YES_OPTION) {
            saveTestCase();
        }
    }

    private void saveTestCase() {
        String name = currentTestCaseName;
        if (name == null || name.isBlank()) {
            name = JOptionPane.showInputDialog(this, "Test case name:", "TC_" + LocalDateTime.now().format(TS_FILE));
            if (name == null || name.isBlank()) { return; }
            name = name.trim();
        }
        TestCase tc = new TestCase();
        tc.setName(name);
        tc.setSteps(stepModel.getSteps());
        try {
            testCaseStore.save(tc);
            currentTestCaseName = name;
            refreshTestCases();
            tcList.setSelectedValue(name, true);
            updateTitle();
            log("Saved '" + name + "'.");
        } catch (IOException ex) {
            log("Save error: " + ex.getMessage());
        }
    }

    private void openTestCase(String name) {
        if (name == null) { return; }
        try {
            TestCase tc = testCaseStore.load(name);
            stepModel.setSteps(tc.getSteps());
            currentTestCaseName = tc.getName() == null ? name : tc.getName();
            syncStepsView();
            generateScript();
            updateTitle();
            log("Opened '" + name + "'.");
        } catch (IOException ex) {
            log("Open error: " + ex.getMessage());
        }
    }

    private void renameTestCase() {
        String name = tcList.getSelectedValue();
        if (name == null) { return; }
        String newName = JOptionPane.showInputDialog(this, "New name for '" + name + "':", name);
        if (newName == null || newName.trim().isEmpty() || newName.trim().equals(name)) { return; }
        newName = newName.trim();
        try {
            if (testCaseStore.exists(newName)
                    && JOptionPane.showConfirmDialog(this, "'" + newName + "' exists. Replace it?", "Confirm",
                    JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) {
                return;
            }
            testCaseStore.rename(name, newName);
            if (name.equals(currentTestCaseName)) {
                currentTestCaseName = newName;
                updateTitle();
            }
            refreshTestCases();
            tcList.setSelectedValue(newName, true);
        } catch (IOException ex) {
            log("Rename error: " + ex.getMessage());
        }
    }

    private void deleteTestCase() {
        String name = tcList.getSelectedValue();
        if (name == null) { return; }
        if (JOptionPane.showConfirmDialog(this, "Delete test case '" + name + "'?", "Confirm Delete",
                JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) {
            return;
        }
        try {
            testCaseStore.delete(name);
            if (name.equals(currentTestCaseName)) {
                currentTestCaseName = null;
                updateTitle();
            }
            refreshTestCases();
        } catch (IOException ex) {
            log("Delete error: " + ex.getMessage());
        }
    }

    private void newTestCase() {
        stepModel.clear();
        scriptArea.setText("");
        currentTestCaseName = null;
        syncStepsView();
        updateTitle();
    }

    private void refreshTestCases() {
        try {
            allTestCases.clear();
            allTestCases.addAll(testCaseStore.list());
            applyCaseFilter();
        } catch (IOException ex) {
            log("List error: " + ex.getMessage());
        }
    }

    private void applyCaseFilter() {
        String q = searchField.getText() == null ? "" : searchField.getText().trim().toLowerCase();
        tcListModel.clear();
        for (String n : allTestCases) {
            if (q.isEmpty() || n.toLowerCase().contains(q)) {
                tcListModel.addElement(n);
            }
        }
        tcCards.show(tcCardPanel, tcListModel.isEmpty() ? "empty" : "list");
    }

    private void runTestCase() {
        final List<Step> steps = stepModel.getSteps();
        if (steps.isEmpty()) {
            log("No steps to run.");
            return;
        }
        final int retries = (Integer) retrySpinner.getValue();
        final String name = currentTestCaseName == null ? "unsaved" : currentTestCaseName;
        final String startedAt = LocalDateTime.now().format(TS_HUMAN);
        setRunning(true);
        setStatus("Running", TatsTheme.Tone.BRAND);
        bottomTabs.setSelectedIndex(0);
        setExtendedState(Frame.ICONIFIED);
        exec.submit(() -> {
            try {
                Thread.sleep(450);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
            try {
                Path shotDir = makeShotDir();
                RunReport rr = engine.runTestCase(name, steps, retries, shotDir, this::log);
                SuiteReport sr = new SuiteReport();
                sr.name = name;
                sr.startedAt = startedAt;
                sr.suite = false;
                sr.totalDurationMs = rr.totalDurationMs;
                sr.reports.add(rr);
                lastReport = sr;
                boolean allPassed = sr.passedTestCases() == sr.totalTestCases();
                SwingUtilities.invokeLater(() -> {
                    restoreWindow();
                    setRunning(false);
                    reportBtn.setEnabled(true);
                    setStatus(allPassed ? "Passed" : "Failed",
                            allPassed ? TatsTheme.Tone.SUCCESS : TatsTheme.Tone.DANGER);
                    promptSaveReport(sr.passedTestCases(), sr.totalTestCases());
                });
            } catch (Throwable t) {
                SwingUtilities.invokeLater(() -> {
                    restoreWindow();
                    setRunning(false);
                    setStatus("Failed", TatsTheme.Tone.DANGER);
                    log("Run error: " + t.getMessage());
                });
            }
        });
    }

    private void promptSaveReport(int passed, int total) {
        Object[] opts = {"Save HTML", "Save PDF", "Later"};
        int ch = JOptionPane.showOptionDialog(this, "Run finished: " + passed + "/" + total + " passed.\nSave report now?",
                "Run Complete", JOptionPane.DEFAULT_OPTION,
                passed == total ? JOptionPane.INFORMATION_MESSAGE : JOptionPane.WARNING_MESSAGE, null, opts, opts[0]);
        if (ch == 0) { saveReport("html"); }
        else if (ch == 1) { saveReport("pdf"); }
    }

    private void chooseAndSaveReport() {
        if (lastReport == null) { return; }
        Object[] opts = {"HTML", "PDF"};
        int ch = JOptionPane.showOptionDialog(this, "Choose report format:", "Save Report",
                JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE, null, opts, opts[0]);
        if (ch == 0) { saveReport("html"); }
        else if (ch == 1) { saveReport("pdf"); }
    }

    private void saveReport(String format) {
        if (lastReport == null) { return; }
        try {
            project.ensureDirs();
            String base = sanitize(lastReport.name) + "_" + LocalDateTime.now().format(TS_FILE) + "." + format;
            JFileChooser fc = new JFileChooser(project.reports().toFile());
            fc.setSelectedFile(new File(base));
            if (fc.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) { return; }
            Path out = fc.getSelectedFile().toPath();
            if ("pdf".equals(format)) {
                reportGenerator.writePdf(lastReport, out);
            } else {
                reportGenerator.writeHtml(lastReport, out);
            }
            log("Report saved: " + out.toAbsolutePath());
        } catch (Exception ex) {
            log("Report error: " + ex.getMessage());
        }
    }

    private void saveGroovy() {
        try {
            project.ensureDirs();
            String base = sanitize(currentTestCaseName == null ? "recorded" : currentTestCaseName)
                    + "_" + LocalDateTime.now().format(TS_FILE) + ".groovy";
            JFileChooser fc = new JFileChooser(project.scripts().toFile());
            fc.setSelectedFile(new File(base));
            if (fc.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
                Files.write(fc.getSelectedFile().toPath(), scriptArea.getText().getBytes(StandardCharsets.UTF_8));
                log("Exported: " + fc.getSelectedFile().getAbsolutePath());
            }
        } catch (IOException ex) {
            log("Export error: " + ex.getMessage());
        }
    }

    private void restoreWindow() {
        setExtendedState(Frame.NORMAL);
        toFront();
    }

    private Path makeShotDir() {
        Path dir = project.reports().resolve("screenshots").resolve("run_" + LocalDateTime.now().format(TS_FILE));
        try {
            Files.createDirectories(dir);
        } catch (IOException ignored) {
            // best effort
        }
        return dir;
    }

    private void setRecordingUi(boolean recording) {
        this.isRecording = recording;
        TatsTheme.styleRecordButton(recordBtn, recording);
        recordBtn.setEnabled(!recording);
        stopBtn.setEnabled(recording);
        appCombo.setEnabled(!recording);
        refreshAppsBtn.setEnabled(!recording);
        captureObjBox.setEnabled(!recording);
        runBtn.setEnabled(!recording);
        genBtn.setEnabled(!recording);
        boolean hasRows = stepModel.getRowCount() > 0;
        deleteBtn.setEnabled(!recording && hasRows);
        upBtn.setEnabled(!recording && hasRows);
        downBtn.setEnabled(!recording && hasRows);
        clearBtn.setEnabled(!recording && hasRows);
    }

    private void setRunning(boolean running) {
        runBtn.setEnabled(!running);
        recordBtn.setEnabled(!running);
        genBtn.setEnabled(!running);
    }

    private void updateBreadcrumb() {
        String caseName = currentTestCaseName == null ? "Unsaved case" : currentTestCaseName;
        TatsTheme.updateBreadcrumb(breadcrumb, "TATS", project.getName(), caseName);
    }

    private void updateTitle() {
        String caseName = currentTestCaseName == null ? "Unsaved case" : currentTestCaseName;
        setTitle("TATS - " + project.getName() + " / " + caseName);
        updateBreadcrumb();
    }

    private static String sanitize(String s) {
        return (s == null ? "report" : s).replaceAll("[^a-zA-Z0-9._-]", "_");
    }

    private void log(String msg) {
        SwingUtilities.invokeLater(() -> {
            logArea.append(msg + "\n");
            logArea.setCaretPosition(logArea.getDocument().getLength());
        });
    }

    private static class StepTableModel extends AbstractTableModel {
        private final String[] cols = {"#", "Action", "Label", "Value", "Target"};
        private final List<Step> steps = new ArrayList<>();
        private Runnable onChange;

        void setOnChange(Runnable r) { this.onChange = r; }

        private void notifyChange() {
            if (onChange != null) { onChange.run(); }
        }

        void addStep(Step s) {
            steps.add(s);
            int r = steps.size() - 1;
            fireTableRowsInserted(r, r);
        }

        void setSteps(List<Step> ns) {
            steps.clear();
            if (ns != null) { steps.addAll(ns); }
            fireTableDataChanged();
        }

        void clear() {
            int n = steps.size();
            steps.clear();
            if (n > 0) { fireTableRowsDeleted(0, n - 1); }
        }

        void removeRows(int[] rows) {
            int[] s = rows.clone();
            Arrays.sort(s);
            for (int i = s.length - 1; i >= 0; i--) {
                if (s[i] >= 0 && s[i] < steps.size()) { steps.remove(s[i]); }
            }
            fireTableDataChanged();
            notifyChange();
        }

        int[] moveUp(int[] rows) {
            int[] s = rows.clone();
            Arrays.sort(s);
            if (s.length == 0 || s[0] == 0) { return s; }
            for (int r : s) { Collections.swap(steps, r, r - 1); }
            int[] m = new int[s.length];
            for (int i = 0; i < s.length; i++) { m[i] = s[i] - 1; }
            fireTableDataChanged();
            notifyChange();
            return m;
        }

        int[] moveDown(int[] rows) {
            int[] s = rows.clone();
            Arrays.sort(s);
            if (s.length == 0 || s[s.length - 1] == steps.size() - 1) { return s; }
            for (int i = s.length - 1; i >= 0; i--) { Collections.swap(steps, s[i], s[i] + 1); }
            int[] m = new int[s.length];
            for (int i = 0; i < s.length; i++) { m[i] = s[i] + 1; }
            fireTableDataChanged();
            notifyChange();
            return m;
        }

        List<Step> getSteps() { return new ArrayList<>(steps); }
        @Override public int getRowCount() { return steps.size(); }
        @Override public int getColumnCount() { return cols.length; }
        @Override public String getColumnName(int c) { return cols[c]; }

        @Override
        public Object getValueAt(int r, int c) {
            Step s = steps.get(r);
            return switch (c) {
                case 0 -> r + 1;
                case 1 -> s.getAction();
                case 2 -> s.getLabel();
                case 3 -> s.getValue();
                case 4 -> target(s);
                default -> "";
            };
        }

        private String target(Step s) {
            return switch (s.getAction()) {
                case D_CLICK, D_DOUBLE_CLICK, D_RIGHT_CLICK -> {
                    if (!s.getAxId().isEmpty()) { yield "#" + s.getAxId(); }
                    if (!s.getAxRole().isEmpty()) {
                        yield s.getAxRole() + (s.getAxTitle().isEmpty() ? "" : " \"" + s.getAxTitle() + "\"");
                    }
                    yield "(" + s.getX() + ", " + s.getY() + ")";
                }
                case LAUNCH_APP -> "app";
                case D_KEY -> "key";
                default -> "";
            };
        }

        @Override public Class<?> getColumnClass(int c) { return c == 0 ? Integer.class : Object.class; }
        @Override public boolean isCellEditable(int r, int c) { return c == 2 || c == 3; }

        @Override
        public void setValueAt(Object v, int r, int c) {
            Step s = steps.get(r);
            String val = v == null ? "" : v.toString();
            if (c == 2) { s.setLabel(val); }
            else if (c == 3) { s.setValue(val); }
            else { return; }
            fireTableCellUpdated(r, c);
            notifyChange();
        }
    }
}
