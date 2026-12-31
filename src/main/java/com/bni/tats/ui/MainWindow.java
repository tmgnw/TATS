package com.bni.tats.ui;

import com.bni.tats.codegen.GroovyScriptGenerator;
import com.bni.tats.codegen.PlaywrightTypeScriptGenerator;
import com.bni.tats.data.ExcelDataReader;
import com.bni.tats.exec.TestRunner;
import com.bni.tats.model.Browser;
import com.bni.tats.model.Project;
import com.bni.tats.model.Step;
import com.bni.tats.model.TestCase;
import com.bni.tats.model.TestSuite;
import com.bni.tats.persistence.TestCaseStore;
import com.bni.tats.persistence.TestSuiteStore;
import com.bni.tats.recorder.BrowserRecorder;
import com.bni.tats.report.RunReport;
import com.bni.tats.report.SuiteReport;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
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
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.TableColumnModel;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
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
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Precision monochrome Web automation workspace: Test Cases, Suites, Recorder, Playback, Export, Reports. */
public class MainWindow extends JFrame {

    private static final DateTimeFormatter TS_FILE = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss");
    private static final DateTimeFormatter TS_HUMAN = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final String FORMAT_GROOVY = "Groovy (.groovy)";
    private static final String FORMAT_PLAYWRIGHT = "Playwright TS (.spec.ts)";

    private final Project project;
    private final Runnable onClose;
    private final StepTableModel stepModel = new StepTableModel();
    private final GroovyScriptGenerator generator = new GroovyScriptGenerator();
    private final PlaywrightTypeScriptGenerator playwrightGenerator = new PlaywrightTypeScriptGenerator();
    private final TestRunner engine = new TestRunner();
    private final TestCaseStore testCaseStore;
    private final TestSuiteStore suiteStore;
    private final ExcelDataReader excelReader = new ExcelDataReader();
    private final com.bni.tats.report.ReportGenerator reportGenerator = new com.bni.tats.report.ReportGenerator();
    private final ExecutorService exec = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "worker");
        t.setDaemon(true);
        return t;
    });

    private volatile BrowserRecorder recorder;
    private boolean isRecording;
    private String currentTestCaseName;
    private String currentSuiteName;
    private String dataFilePath;
    private String dataSheet;
    private SuiteReport lastReport;
    private boolean suppressSuiteEvents;
    private final List<String> allTestCases = new ArrayList<>();
    private TatsTheme.Tone currentStatusTone = TatsTheme.Tone.NEUTRAL;
    private String currentStatusText = "Ready";

    // Sidebar controls
    private final JTextField searchField = TatsTheme.createSearchField("Search cases");
    private final JButton backBtn = new JButton("All projects");
    private final JButton themeBtn = TatsTheme.createThemeToggleButton();

    // Top 44px Breadcrumb Header
    private final JLabel breadcrumb = TatsTheme.breadcrumbLabel("TATS");
    private final JLabel statusPill = TatsTheme.statusPill("Ready", TatsTheme.Tone.NEUTRAL);
    private final JComboBox<String> formatCombo = new JComboBox<>(new String[]{FORMAT_GROOVY, FORMAT_PLAYWRIGHT});
    private final JButton saveBtn = new JButton("Export .groovy");
    private final JButton reportBtn = new JButton("Report");

    // Inline Scope & Action Bar
    private final JTextField urlField = new JTextField("https://", 28);
    private final JComboBox<Browser> browserCombo = new JComboBox<>(Browser.values());
    private final JButton recordBtn = new JButton("Record");
    private final JButton stopBtn = new JButton("Stop");
    private final JButton runBtn = new JButton("Run");
    private final JSpinner retrySpinner = new JSpinner(new SpinnerNumberModel(3, 1, 20, 1));

    // Inline Excel Data Strip
    private final JButton attachDataBtn = new JButton("Attach Excel");
    private final JButton sheetBtn = new JButton("Sheet");
    private final JButton detachDataBtn = new JButton("Detach");
    private final JLabel dataLabel = new JLabel("No Excel file");

    // Step editing
    private final JButton upBtn = new JButton("Up");
    private final JButton downBtn = new JButton("Down");
    private final JButton deleteBtn = new JButton("Delete");
    private final JButton clearBtn = new JButton("Clear");

    // Drawer controls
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
    private final JButton addToSuiteBtn = new JButton("Add to suite");

    // Test suites rail
    private final JComboBox<String> suiteCombo = new JComboBox<>();
    private final JButton newSuiteBtn = new JButton("New");
    private final JButton saveSuiteBtn = new JButton("Save");
    private final JButton deleteSuiteBtn = new JButton("Delete");
    private final JButton runSuiteBtn = new JButton("Run suite");
    private final DefaultListModel<String> memberModel = new DefaultListModel<>();
    private final JList<String> memberList = new JList<>(memberModel);
    private final JButton removeMemberBtn = new JButton("Remove");
    private final JButton memberUpBtn = new JButton("Up");
    private final JButton memberDownBtn = new JButton("Down");
    private final JTabbedPane westTabs = new JTabbedPane();

    // Workspace views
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
    private JPanel dataBar;
    private JPanel stepsPane;
    private JPanel drawerPane;
    private JPanel stepsEmptyPanel;
    private JPanel tcEmptyPanel;
    private JScrollPane stepScroll;
    private JScrollPane scriptScroll;
    private JScrollPane logScroll;
    private JScrollPane tcScroll;
    private JScrollPane memberScroll;
    private JSplitPane mainSplit;
    private final Runnable themeListener = this::applyThemeColors;

    public MainWindow(Project project, Runnable onClose) {
        super("TATS");
        this.project = project;
        this.onClose = onClose;
        this.testCaseStore = new TestCaseStore(project);
        this.suiteStore = new TestSuiteStore(project);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setSize(1340, 840);
        setMinimumSize(new Dimension(1020, 640));
        setLocationRelativeTo(null);
        buildUi();
        wireActions();
        applyThemeColors();
        setRecordingUi(false);
        reportBtn.setEnabled(false);
        updateDataControls();
        TatsTheme.installSlashSearch(getRootPane(), searchField);
        try {
            project.ensureDirs();
        } catch (IOException ex) {
            log("Could not create project folders: " + ex.getMessage());
        }
        refreshTestCases();
        refreshSuites();
        updateTitle();
        syncStepsView();
        TatsTheme.onThemeChange(themeListener);
        log("Opened project '" + project.getName() + "' (" + project.getRoot() + ")");
    }

    private void buildUi() {
        // Left Sidebar (236px, #F8F8FA)
        buildWest();

        // Right Workspace Shell (#FFFFFF)
        rightShell = new JPanel(new BorderLayout());

        // 1. 44px Breadcrumb Top Bar
        headerBar = new JPanel(new BorderLayout(10, 0));
        headerBar.setPreferredSize(new Dimension(0, 44));

        JPanel headerLeft = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 10));
        headerLeft.setOpaque(false);
        headerLeft.add(breadcrumb);
        headerLeft.add(statusPill);

        JPanel headerRight = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 7));
        headerRight.setOpaque(false);
        formatCombo.setPreferredSize(new Dimension(168, 28));
        formatCombo.setFont(TatsTheme.font(Font.PLAIN, 12));
        formatCombo.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        headerRight.add(formatCombo);
        headerRight.add(saveBtn);
        headerRight.add(reportBtn);

        headerBar.add(headerLeft, BorderLayout.WEST);
        headerBar.add(headerRight, BorderLayout.EAST);

        // 2. Inline Scope & Execution Bar (compact 30px controls)
        scopeBar = new JPanel(new BorderLayout(10, 0));

        JPanel urlGroup = new JPanel(new BorderLayout(6, 0));
        urlGroup.setOpaque(false);
        JLabel urlLbl = new JLabel("Target");
        urlLbl.setFont(TatsTheme.font(Font.PLAIN, 12));
        urlLbl.setLabelFor(urlField);
        TatsTheme.styleMonoField(urlField, "https://example.com");
        urlField.setPreferredSize(new Dimension(320, 30));
        browserCombo.setPreferredSize(new Dimension(136, 30));
        browserCombo.setFont(TatsTheme.font(Font.PLAIN, 12));
        browserCombo.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        urlGroup.add(urlLbl, BorderLayout.WEST);
        urlGroup.add(urlField, BorderLayout.CENTER);
        urlGroup.add(browserCombo, BorderLayout.EAST);

        JPanel actionGroup = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        actionGroup.setOpaque(false);
        JLabel retryLbl = new JLabel("Retries");
        retryLbl.setFont(TatsTheme.font(Font.PLAIN, 12));
        retrySpinner.setPreferredSize(new Dimension(54, 30));
        actionGroup.add(recordBtn);
        actionGroup.add(stopBtn);
        actionGroup.add(Box.createHorizontalStrut(4));
        actionGroup.add(runBtn);
        actionGroup.add(Box.createHorizontalStrut(4));
        actionGroup.add(retryLbl);
        actionGroup.add(retrySpinner);

        scopeBar.add(urlGroup, BorderLayout.CENTER);
        scopeBar.add(actionGroup, BorderLayout.EAST);

        // 3. Inline Excel Data Bar
        dataBar = new JPanel(new BorderLayout());
        JPanel dataLeft = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 5));
        dataLeft.setOpaque(false);
        dataLabel.setFont(TatsTheme.monoFont(11.5f));
        dataLeft.add(new JLabel(TatsIcons.of(TatsIcons.Kind.EXCEL, 14, TatsTheme.iconDefault())));
        dataLeft.add(dataLabel);
        JPanel dataRight = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 4));
        dataRight.setOpaque(false);
        dataRight.add(attachDataBtn);
        dataRight.add(sheetBtn);
        dataRight.add(detachDataBtn);
        dataBar.add(dataLeft, BorderLayout.WEST);
        dataBar.add(dataRight, BorderLayout.EAST);

        JPanel topStack = new JPanel();
        topStack.setOpaque(false);
        topStack.setLayout(new BoxLayout(topStack, BoxLayout.Y_AXIS));
        topStack.add(headerBar);
        topStack.add(scopeBar);
        topStack.add(dataBar);

        // 4. Primary Steps Table + Empty State
        stepTable.setAutoResizeMode(JTable.AUTO_RESIZE_LAST_COLUMN);
        stepTable.setFillsViewportHeight(true);
        stepTable.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
        TableColumnModel cm = stepTable.getColumnModel();
        cm.getColumn(0).setPreferredWidth(38);
        cm.getColumn(0).setMaxWidth(46);
        cm.getColumn(1).setPreferredWidth(110);
        cm.getColumn(1).setMaxWidth(140);
        cm.getColumn(2).setPreferredWidth(210);
        cm.getColumn(3).setPreferredWidth(170);
        cm.getColumn(4).setPreferredWidth(320);

        stepTable.getInputMap(JComponent.WHEN_FOCUSED)
                .put(KeyStroke.getKeyStroke(KeyEvent.VK_DELETE, 0), "deleteStep");
        stepTable.getInputMap(JComponent.WHEN_FOCUSED)
                .put(KeyStroke.getKeyStroke(KeyEvent.VK_BACK_SPACE, 0), "deleteStep");
        stepTable.getActionMap().put("deleteStep", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                deleteSelectedSteps();
            }
        });

        JPanel stepsHeader = new JPanel(new BorderLayout(8, 0));
        stepsHeader.setOpaque(false);
        stepsHeader.setBorder(BorderFactory.createEmptyBorder(10, 16, 8, 16));
        stepsHeader.add(TatsTheme.sectionHeader(
                "Steps",
                "Double-click to edit. Use ${column} for attached Excel rows."),
                BorderLayout.WEST);

        JPanel editBar = new JPanel(new FlowLayout(FlowLayout.RIGHT, 2, 0));
        editBar.setOpaque(false);
        editBar.add(upBtn);
        editBar.add(downBtn);
        editBar.add(deleteBtn);
        editBar.add(clearBtn);
        stepsHeader.add(editBar, BorderLayout.EAST);

        stepScroll = new JScrollPane(stepTable);
        stepsEmptyPanel = buildStepsEmptyPanel();
        stepsCardPanel.setOpaque(false);
        stepsCardPanel.add(stepScroll, "table");
        stepsCardPanel.add(stepsEmptyPanel, "empty");

        stepsPane = new JPanel(new BorderLayout());
        stepsPane.add(stepsHeader, BorderLayout.NORTH);
        stepsPane.add(stepsCardPanel, BorderLayout.CENTER);

        // 5. Bottom Tabbed Drawer (Run Log | Script Preview)
        logArea.setEditable(false);
        logScroll = new JScrollPane(logArea);
        JPanel logToolbar = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 4));
        logToolbar.setOpaque(false);
        logToolbar.add(clearLogBtn);
        JPanel logTab = new JPanel(new BorderLayout());
        logTab.setOpaque(false);
        logTab.add(logToolbar, BorderLayout.NORTH);
        logTab.add(logScroll, BorderLayout.CENTER);

        scriptArea.setEditable(false);
        scriptScroll = new JScrollPane(scriptArea);
        JPanel scriptToolbar = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 4));
        scriptToolbar.setOpaque(false);
        scriptToolbar.add(genBtn);
        scriptToolbar.add(copyScriptBtn);
        JPanel scriptTab = new JPanel(new BorderLayout());
        scriptTab.setOpaque(false);
        scriptTab.add(scriptToolbar, BorderLayout.NORTH);
        scriptTab.add(scriptScroll, BorderLayout.CENTER);

        bottomTabs.addTab("Run Log", logTab);
        bottomTabs.addTab("Script Preview", scriptTab);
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

        addTooltips();

        setLayout(new BorderLayout());
        add(railPanel, BorderLayout.WEST);
        add(rightShell, BorderLayout.CENTER);
    }

    private JPanel buildStepsEmptyPanel() {
        return TatsTheme.emptyState(
                TatsIcons.Kind.WEB,
                "No recorded steps",
                "Enter a target URL above, click Record, interact with the browser, then click Stop.",
                "Record",
                this::startRecording);
    }

    private void buildWest() {
        // Search box at top of sidebar
        JPanel searchWrap = new JPanel(new BorderLayout());
        searchWrap.setOpaque(false);
        searchWrap.setBorder(BorderFactory.createEmptyBorder(10, 10, 6, 10));
        searchField.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { applyCaseFilter(); }
            @Override public void removeUpdate(DocumentEvent e) { applyCaseFilter(); }
            @Override public void changedUpdate(DocumentEvent e) { applyCaseFilter(); }
        });
        searchWrap.add(searchField, BorderLayout.CENTER);

        // Tab 1: Test Cases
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
                TatsIcons.Kind.REPORT,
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
        tcBtns.add(addToSuiteBtn);

        JPanel tcTab = new JPanel(new BorderLayout(0, 8));
        tcTab.setOpaque(false);
        tcTab.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        tcTab.add(tcCardPanel, BorderLayout.CENTER);
        tcTab.add(tcBtns, BorderLayout.SOUTH);

        // Tab 2: Test Suites
        memberList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        memberList.setFixedCellHeight(28);

        JPanel suiteSel = new JPanel(new BorderLayout(6, 0));
        suiteSel.setOpaque(false);
        JLabel sLbl = new JLabel("Suite");
        sLbl.setFont(TatsTheme.font(Font.PLAIN, 12));
        suiteSel.add(sLbl, BorderLayout.WEST);
        suiteSel.add(suiteCombo, BorderLayout.CENTER);

        JPanel suiteBtns = new JPanel(new GridLayout(1, 3, 4, 4));
        suiteBtns.setOpaque(false);
        suiteBtns.add(newSuiteBtn);
        suiteBtns.add(saveSuiteBtn);
        suiteBtns.add(deleteSuiteBtn);

        JPanel suiteNorth = new JPanel(new GridLayout(0, 1, 6, 6));
        suiteNorth.setOpaque(false);
        suiteNorth.add(suiteSel);
        suiteNorth.add(suiteBtns);
        suiteNorth.add(runSuiteBtn);

        memberScroll = new JScrollPane(memberList);
        JPanel sCenter = new JPanel(new BorderLayout(0, 4));
        sCenter.setOpaque(false);
        JLabel orderHint = new JLabel("Run order");
        orderHint.setFont(TatsTheme.font(Font.BOLD, 11));
        orderHint.setForeground(TatsTheme.textHelper());
        sCenter.add(orderHint, BorderLayout.NORTH);
        sCenter.add(memberScroll, BorderLayout.CENTER);

        JPanel sSouth = new JPanel(new GridLayout(1, 3, 4, 4));
        sSouth.setOpaque(false);
        sSouth.add(memberUpBtn);
        sSouth.add(memberDownBtn);
        sSouth.add(removeMemberBtn);

        JPanel suiteTab = new JPanel(new BorderLayout(0, 8));
        suiteTab.setOpaque(false);
        suiteTab.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        suiteTab.add(suiteNorth, BorderLayout.NORTH);
        suiteTab.add(sCenter, BorderLayout.CENTER);
        suiteTab.add(sSouth, BorderLayout.SOUTH);

        westTabs.addTab("Cases", tcTab);
        westTabs.addTab("Suites", suiteTab);
        TatsTheme.styleTabs(westTabs);

        // Pinned bottom utilities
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
        railPanel.setPreferredSize(new Dimension(236, 0));
        railPanel.add(searchWrap, BorderLayout.NORTH);
        railPanel.add(westTabs, BorderLayout.CENTER);
        railPanel.add(railBottom, BorderLayout.SOUTH);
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
                BorderFactory.createMatteBorder(0, 0, 1, 0, TatsTheme.hairline()),
                BorderFactory.createEmptyBorder(8, 16, 8, 16)));

        dataBar.setBackground(TatsTheme.surface());
        dataBar.setOpaque(true);
        dataBar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, TatsTheme.borderSubtle()),
                BorderFactory.createEmptyBorder(2, 16, 2, 16)));

        stepsPane.setBackground(TatsTheme.surface());
        stepsPane.setOpaque(true);
        drawerPane.setBackground(TatsTheme.surface());
        drawerPane.setOpaque(true);

        dataLabel.setForeground(TatsTheme.textSecondary());
        updateBreadcrumb();
        TatsTheme.updateStatusPill(statusPill, currentStatusText, currentStatusTone);

        TatsTheme.styleSearchField(searchField, "Search cases");
        TatsTheme.styleSidebarNavButton(backBtn,
                TatsIcons.of(TatsIcons.Kind.ARROW_LEFT, 14, TatsTheme.iconDefault()), false);
        TatsTheme.updateThemeToggleButton(themeBtn);

        TatsTheme.styleSecondaryButton(saveBtn, TatsIcons.of(TatsIcons.Kind.EXPORT, 14, TatsTheme.iconDefault()));
        TatsTheme.styleSecondaryButton(reportBtn, TatsIcons.of(TatsIcons.Kind.REPORT, 14, TatsTheme.iconDefault()));

        TatsTheme.styleRecordButton(recordBtn, isRecording);
        TatsTheme.styleSecondaryButton(stopBtn, TatsIcons.of(TatsIcons.Kind.STOP, 13, TatsTheme.iconDefault()));
        TatsTheme.styleRunButton(runBtn, TatsIcons.of(TatsIcons.Kind.PLAY, 13, TatsTheme.primaryInk()));

        TatsTheme.styleSecondaryButton(attachDataBtn, null);
        TatsTheme.styleGhostButton(sheetBtn, null);
        TatsTheme.styleDangerGhostButton(detachDataBtn, null);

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
        TatsTheme.styleSecondaryButton(addToSuiteBtn, null);

        TatsTheme.styleSecondaryButton(newSuiteBtn, null);
        TatsTheme.stylePrimaryButton(saveSuiteBtn, null);
        TatsTheme.styleDangerGhostButton(deleteSuiteBtn, null);
        TatsTheme.styleRunButton(runSuiteBtn, TatsIcons.of(TatsIcons.Kind.PLAY, 13, TatsTheme.primaryInk()));
        TatsTheme.styleGhostButton(memberUpBtn, TatsIcons.of(TatsIcons.Kind.ARROW_UP, 12, TatsTheme.iconDefault()));
        TatsTheme.styleGhostButton(memberDownBtn, TatsIcons.of(TatsIcons.Kind.ARROW_DOWN, 12, TatsTheme.iconDefault()));
        TatsTheme.styleDangerGhostButton(removeMemberBtn, null);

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
        TatsTheme.styleScrollPane(memberScroll);
        TatsTheme.styleSplitPane(mainSplit);

        tcList.setBackground(TatsTheme.rail());
        tcScroll.getViewport().setBackground(TatsTheme.rail());
        memberList.setBackground(TatsTheme.rail());
        memberScroll.getViewport().setBackground(TatsTheme.rail());

        stepsCardPanel.remove(stepsEmptyPanel);
        stepsEmptyPanel = buildStepsEmptyPanel();
        stepsCardPanel.add(stepsEmptyPanel, "empty");
        syncStepsView();

        tcCardPanel.remove(tcEmptyPanel);
        tcEmptyPanel = TatsTheme.emptyState(
                TatsIcons.Kind.REPORT,
                "No saved cases",
                "Record steps, then click Save below.",
                null, null, 155);
        tcEmptyPanel.setBackground(TatsTheme.rail());
        tcCardPanel.add(tcEmptyPanel, "empty");
        tcCards.show(tcCardPanel, tcListModel.isEmpty() ? "empty" : "list");
    }

    private void addTooltips() {
        backBtn.setToolTipText("Return to Projects");
        recordBtn.setToolTipText("Open the browser and capture actions as steps");
        stopBtn.setToolTipText("Stop recording and close the browser");
        genBtn.setToolTipText("Rebuild script preview from current steps");
        copyScriptBtn.setToolTipText("Copy generated script to clipboard");
        runBtn.setToolTipText("Run the open test case");
        reportBtn.setToolTipText("Save the last run result as HTML or PDF");
        formatCombo.setToolTipText("Script language for preview and export");
        saveBtn.setToolTipText("Export generated script to disk");
        clearBtn.setToolTipText("Clear all recorded steps");
        deleteBtn.setToolTipText("Delete selected step(s)");
        upBtn.setToolTipText("Move selected step(s) up");
        downBtn.setToolTipText("Move selected step(s) down");
    }

    private void wireActions() {
        backBtn.addActionListener(e -> dispatchEvent(new WindowEvent(this, WindowEvent.WINDOW_CLOSING)));
        recordBtn.addActionListener(e -> startRecording());
        stopBtn.addActionListener(e -> stopRecording());
        genBtn.addActionListener(e -> {
            generateScript();
            bottomTabs.setSelectedIndex(1);
        });
        copyScriptBtn.addActionListener(e -> copyScriptToClipboard());
        clearLogBtn.addActionListener(e -> logArea.setText(""));
        runBtn.addActionListener(e -> runScript());
        reportBtn.addActionListener(e -> chooseAndSaveReport());
        saveBtn.addActionListener(e -> saveGroovy());
        formatCombo.addActionListener(e -> {
            generateScript();
            if (!scriptArea.getText().isEmpty()) {
                bottomTabs.setSelectedIndex(1);
            }
        });
        clearBtn.addActionListener(e -> {
            stepModel.clear();
            scriptArea.setText("");
            syncStepsView();
            log("Cleared steps and script preview.");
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
        addToSuiteBtn.addActionListener(e -> addSelectedTcToSuite());

        newSuiteBtn.addActionListener(e -> newSuite());
        saveSuiteBtn.addActionListener(e -> saveSuite());
        deleteSuiteBtn.addActionListener(e -> deleteSuite());
        runSuiteBtn.addActionListener(e -> runSuite());
        removeMemberBtn.addActionListener(e -> removeMember());
        memberUpBtn.addActionListener(e -> moveMember(-1));
        memberDownBtn.addActionListener(e -> moveMember(1));
        suiteCombo.addActionListener(e -> {
            if (suppressSuiteEvents) {
                return;
            }
            Object sel = suiteCombo.getSelectedItem();
            if (sel != null && !sel.toString().isEmpty()) {
                loadSuite(sel.toString());
            }
        });

        browserCombo.addActionListener(e -> generateScript());

        attachDataBtn.addActionListener(e -> attachDataFile());
        sheetBtn.addActionListener(e -> chooseSheet());
        detachDataBtn.addActionListener(e -> {
            dataFilePath = null;
            dataSheet = null;
            updateDataControls();
            log("Detached Excel file.");
        });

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

    private void copyScriptToClipboard() {
        if (scriptArea.getText().isBlank()) {
            log("No script to copy yet.");
            return;
        }
        Toolkit.getDefaultToolkit().getSystemClipboard()
                .setContents(new StringSelection(scriptArea.getText()), null);
        log("Copied script to clipboard.");
    }

    // ---- Recording ---------------------------------------------------------

    private void startRecording() {
        final String url = urlField.getText().trim();
        final Browser browser = selectedBrowser();
        setRecordingUi(true);
        setStatus("Recording", TatsTheme.Tone.RECORD);
        bottomTabs.setSelectedIndex(0);
        log("Launching " + browser.label() + " and starting recorder...");
        exec.submit(() -> {
            try {
                recorder = new BrowserRecorder(browser, step -> SwingUtilities.invokeLater(() -> {
                    stepModel.addStep(step);
                    syncStepsView();
                }));
                recorder.start(url);
                log("Recording active. Interact with the browser, then click Stop.");
            } catch (Throwable t) {
                log("Could not start recorder: " + t.getMessage());
                recorder = null;
                SwingUtilities.invokeLater(() -> {
                    setRecordingUi(false);
                    setStatus("Error", TatsTheme.Tone.DANGER);
                });
            }
        });
    }

    private void stopRecording() {
        log("Stopping recorder...");
        stopBtn.setEnabled(false);
        exec.submit(() -> {
            try {
                if (recorder != null) {
                    recorder.stop();
                }
            } catch (Throwable t) {
                log("Error stopping recorder: " + t.getMessage());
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

    // ---- Script generation / step editing ----------------------------------

    private void generateScript() {
        boolean playwright = FORMAT_PLAYWRIGHT.equals(formatCombo.getSelectedItem());
        saveBtn.setText(playwright ? "Export .spec.ts" : "Export .groovy");
        String code = playwright
                ? playwrightGenerator.generate(stepModel.getSteps(), selectedBrowser())
                : generator.generate(stepModel.getSteps(), selectedBrowser());
        scriptArea.setText(code);
        scriptArea.setCaretPosition(0);
    }

    private Browser selectedBrowser() {
        Object b = browserCombo.getSelectedItem();
        return b instanceof Browser ? (Browser) b : Browser.CHROME;
    }

    private void deleteSelectedSteps() {
        if (stepTable.isEditing()) {
            stepTable.getCellEditor().stopCellEditing();
        }
        int[] rows = stepTable.getSelectedRows();
        if (rows.length == 0) {
            log("Select one or more steps first.");
            return;
        }
        stepModel.removeRows(rows);
        log("Deleted " + rows.length + " step(s).");
    }

    private void moveSelected(int direction) {
        if (stepTable.isEditing()) {
            stepTable.getCellEditor().stopCellEditing();
        }
        int[] rows = stepTable.getSelectedRows();
        if (rows.length == 0) {
            return;
        }
        int[] moved = direction < 0 ? stepModel.moveUp(rows) : stepModel.moveDown(rows);
        stepTable.clearSelection();
        for (int r : moved) {
            stepTable.addRowSelectionInterval(r, r);
        }
    }

    // ---- Test cases --------------------------------------------------------

    private void promptSaveAsTestCase() {
        if (stepModel.getRowCount() == 0) {
            return;
        }
        String msg = currentTestCaseName == null
                ? "Save this recording as a Test Case?"
                : "Update test case '" + currentTestCaseName + "' with this recording?";
        int ch = JOptionPane.showConfirmDialog(this, msg, "Save Test Case",
                JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE);
        if (ch == JOptionPane.YES_OPTION) {
            saveTestCase();
        }
    }

    private void saveTestCase() {
        String name = currentTestCaseName;
        if (name == null || name.isBlank()) {
            name = JOptionPane.showInputDialog(this, "Test case name:", "TC_" + LocalDateTime.now().format(TS_FILE));
            if (name == null || name.isBlank()) {
                return;
            }
            name = name.trim();
        }
        TestCase tc = new TestCase();
        tc.setName(name);
        tc.setSteps(stepModel.getSteps());
        tc.setDataFilePath(dataFilePath);
        tc.setDataSheet(dataSheet);
        try {
            testCaseStore.save(tc);
            currentTestCaseName = name;
            refreshTestCases();
            tcList.setSelectedValue(name, true);
            updateTitle();
            log("Saved test case '" + name + "' (" + tc.getSteps().size() + " steps).");
        } catch (IOException ex) {
            log("Save error: " + ex.getMessage());
        }
    }

    private void openTestCase(String name) {
        if (name == null) {
            log("Select a test case in the sidebar first.");
            return;
        }
        try {
            TestCase tc = testCaseStore.load(name);
            stepModel.setSteps(tc.getSteps());
            currentTestCaseName = tc.getName() == null ? name : tc.getName();
            dataFilePath = tc.getDataFilePath();
            dataSheet = tc.getDataSheet();
            updateDataControls();
            syncStepsView();
            generateScript();
            updateTitle();
            log("Opened '" + name + "' (" + tc.getSteps().size() + " steps).");
        } catch (IOException ex) {
            log("Open error: " + ex.getMessage());
        }
    }

    private void deleteTestCase() {
        String name = tcList.getSelectedValue();
        if (name == null) {
            log("Select a test case to delete.");
            return;
        }
        int c = JOptionPane.showConfirmDialog(this, "Delete test case '" + name + "'?",
                "Confirm Delete", JOptionPane.YES_NO_OPTION);
        if (c != JOptionPane.YES_OPTION) {
            return;
        }
        try {
            testCaseStore.delete(name);
            if (name.equals(currentTestCaseName)) {
                currentTestCaseName = null;
                updateTitle();
            }
            refreshTestCases();
            log("Deleted '" + name + "'.");
        } catch (IOException ex) {
            log("Delete error: " + ex.getMessage());
        }
    }

    private void renameTestCase() {
        String name = tcList.getSelectedValue();
        if (name == null) {
            log("Select a test case to rename.");
            return;
        }
        String newName = JOptionPane.showInputDialog(this, "New name for '" + name + "':", name);
        if (newName == null) {
            return;
        }
        newName = newName.trim();
        if (newName.isEmpty() || newName.equals(name)) {
            return;
        }
        try {
            if (testCaseStore.exists(newName)) {
                int c = JOptionPane.showConfirmDialog(this, "'" + newName + "' exists. Replace it?",
                        "Confirm Rename", JOptionPane.YES_NO_OPTION);
                if (c != JOptionPane.YES_OPTION) {
                    return;
                }
            }
            testCaseStore.rename(name, newName);
            int updatedSuites = updateSuiteReferences(name, newName);
            if (name.equals(currentTestCaseName)) {
                currentTestCaseName = newName;
                updateTitle();
            }
            refreshTestCases();
            tcList.setSelectedValue(newName, true);
            log("Renamed '" + name + "' to '" + newName + "'"
                    + (updatedSuites > 0 ? " (updated " + updatedSuites + " suite(s))" : "") + ".");
        } catch (IOException ex) {
            log("Rename error: " + ex.getMessage());
        }
    }

    private int updateSuiteReferences(String oldName, String newName) {
        int updatedSuites = 0;
        try {
            for (String suiteName : suiteStore.list()) {
                TestSuite ts = suiteStore.load(suiteName);
                boolean changed = false;
                List<String> tcNames = ts.getTestCaseNames();
                for (int i = 0; i < tcNames.size(); i++) {
                    if (tcNames.get(i).equals(oldName)) {
                        tcNames.set(i, newName);
                        changed = true;
                    }
                }
                if (changed) {
                    suiteStore.save(ts);
                    updatedSuites++;
                }
            }
        } catch (IOException ignored) {
            // best effort
        }
        for (int i = 0; i < memberModel.size(); i++) {
            if (memberModel.get(i).equals(oldName)) {
                memberModel.set(i, newName);
            }
        }
        return updatedSuites;
    }

    private void newTestCase() {
        stepModel.clear();
        scriptArea.setText("");
        currentTestCaseName = null;
        dataFilePath = null;
        dataSheet = null;
        updateDataControls();
        syncStepsView();
        updateTitle();
        log("Started a new test case.");
    }

    private void refreshTestCases() {
        try {
            allTestCases.clear();
            allTestCases.addAll(testCaseStore.list());
            applyCaseFilter();
        } catch (IOException ex) {
            log("List test cases error: " + ex.getMessage());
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

    // ---- Test suites -------------------------------------------------------

    private void newSuite() {
        memberModel.clear();
        currentSuiteName = null;
        suppressSuiteEvents = true;
        suiteCombo.setSelectedItem("");
        suppressSuiteEvents = false;
        log("Started a new suite.");
    }

    private void addSelectedTcToSuite() {
        String name = tcList.getSelectedValue();
        if (name == null) {
            log("Select a test case in Cases first.");
            return;
        }
        memberModel.addElement(name);
        westTabs.setSelectedIndex(1);
        log("Added '" + name + "' to suite.");
    }

    private void removeMember() {
        int i = memberList.getSelectedIndex();
        if (i < 0) {
            return;
        }
        memberModel.remove(i);
    }

    private void moveMember(int dir) {
        int i = memberList.getSelectedIndex();
        if (i < 0) {
            return;
        }
        int j = i + dir;
        if (j < 0 || j >= memberModel.size()) {
            return;
        }
        String v = memberModel.remove(i);
        memberModel.add(j, v);
        memberList.setSelectedIndex(j);
    }

    private void saveSuite() {
        if (memberModel.isEmpty()) {
            log("Add test cases to the suite before saving.");
            return;
        }
        String name = currentSuiteName;
        if (name == null || name.isBlank()) {
            name = JOptionPane.showInputDialog(this, "Test suite name:", "TS_" + LocalDateTime.now().format(TS_FILE));
            if (name == null || name.isBlank()) {
                return;
            }
            name = name.trim();
        }
        TestSuite ts = new TestSuite();
        ts.setName(name);
        List<String> names = new ArrayList<>();
        for (int i = 0; i < memberModel.size(); i++) {
            names.add(memberModel.get(i));
        }
        ts.setTestCaseNames(names);
        try {
            suiteStore.save(ts);
            currentSuiteName = name;
            refreshSuites();
            log("Saved suite '" + name + "' (" + names.size() + " case(s)).");
        } catch (IOException ex) {
            log("Save suite error: " + ex.getMessage());
        }
    }

    private void deleteSuite() {
        String name = currentSuiteName;
        if (name == null) {
            Object sel = suiteCombo.getSelectedItem();
            name = sel == null ? null : sel.toString();
        }
        if (name == null || name.isBlank()) {
            return;
        }
        int c = JOptionPane.showConfirmDialog(this, "Delete suite '" + name + "'?",
                "Confirm Delete", JOptionPane.YES_NO_OPTION);
        if (c != JOptionPane.YES_OPTION) {
            return;
        }
        try {
            suiteStore.delete(name);
            if (name.equals(currentSuiteName)) {
                currentSuiteName = null;
                memberModel.clear();
            }
            refreshSuites();
            log("Deleted suite '" + name + "'.");
        } catch (IOException ex) {
            log("Delete suite error: " + ex.getMessage());
        }
    }

    private void loadSuite(String name) {
        try {
            TestSuite ts = suiteStore.load(name);
            memberModel.clear();
            for (String n : ts.getTestCaseNames()) {
                memberModel.addElement(n);
            }
            currentSuiteName = ts.getName() == null ? name : ts.getName();
            log("Opened suite '" + name + "' (" + memberModel.size() + " case(s)).");
        } catch (IOException ex) {
            log("Open suite error: " + ex.getMessage());
        }
    }

    private void refreshSuites() {
        try {
            List<String> names = suiteStore.list();
            suppressSuiteEvents = true;
            suiteCombo.removeAllItems();
            suiteCombo.addItem("");
            for (String n : names) {
                suiteCombo.addItem(n);
            }
            suiteCombo.setSelectedItem(currentSuiteName == null ? "" : currentSuiteName);
            suppressSuiteEvents = false;
        } catch (IOException ex) {
            suppressSuiteEvents = false;
            log("List suites error: " + ex.getMessage());
        }
    }

    // ---- Data files --------------------------------------------------------

    private void attachDataFile() {
        JFileChooser fc = new JFileChooser(project.dataFiles().toFile());
        fc.setFileFilter(new FileNameExtensionFilter("Excel (*.xlsx, *.xls)", "xlsx", "xls"));
        if (fc.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        Path f = fc.getSelectedFile().toPath();
        try {
            List<String> sheets = excelReader.sheetNames(f);
            String sheet = sheets.isEmpty() ? null : sheets.get(0);
            if (sheets.size() > 1) {
                Object chosen = JOptionPane.showInputDialog(this, "Select sheet:", "Excel Sheet",
                        JOptionPane.QUESTION_MESSAGE, null, sheets.toArray(), sheets.get(0));
                if (chosen == null) {
                    return;
                }
                sheet = chosen.toString();
            }
            dataFilePath = f.toAbsolutePath().toString();
            dataSheet = sheet;
            updateDataControls();
            ExcelDataReader.Data d = excelReader.read(f, sheet);
            log("Attached Excel: " + f.getFileName() + " [" + sheet + "] (" + d.rows.size() + " rows)");
        } catch (Exception ex) {
            log("Excel error: " + ex.getMessage());
            dataFilePath = null;
            dataSheet = null;
            updateDataControls();
        }
    }

    private void chooseSheet() {
        if (dataFilePath == null) {
            return;
        }
        try {
            List<String> sheets = excelReader.sheetNames(Paths.get(dataFilePath));
            if (sheets.isEmpty()) {
                return;
            }
            Object chosen = JOptionPane.showInputDialog(this, "Select sheet:", "Excel Sheet",
                    JOptionPane.QUESTION_MESSAGE, null, sheets.toArray(),
                    dataSheet != null ? dataSheet : sheets.get(0));
            if (chosen == null) {
                return;
            }
            dataSheet = chosen.toString();
            updateDataControls();
            ExcelDataReader.Data d = excelReader.read(Paths.get(dataFilePath), dataSheet);
            log("Sheet '" + dataSheet + "' (" + d.rows.size() + " rows).");
        } catch (Exception ex) {
            log("Sheet error: " + ex.getMessage());
        }
    }

    private void updateDataControls() {
        boolean hasFile = dataFilePath != null;
        dataLabel.setText(hasFile
                ? Paths.get(dataFilePath).getFileName() + (dataSheet != null ? " [" + dataSheet + "]" : "")
                : "No Excel file attached");
        sheetBtn.setEnabled(hasFile);
        detachDataBtn.setEnabled(hasFile);
    }

    // ---- Running -----------------------------------------------------------

    private void runScript() {
        final List<Step> steps = stepModel.getSteps();
        if (steps.isEmpty()) {
            log("No steps to run.");
            return;
        }
        final int retries = (Integer) retrySpinner.getValue();
        final Browser browser = selectedBrowser();
        final String name = currentTestCaseName == null ? "unsaved" : currentTestCaseName;
        final String dfPath = dataFilePath;
        final String dfSheet = dataSheet;
        final String startedAt = LocalDateTime.now().format(TS_HUMAN);
        setRunning(true);
        setStatus("Running", TatsTheme.Tone.BRAND);
        bottomTabs.setSelectedIndex(0);
        log("=== Run '" + name + "' on " + browser.label() + " ===");
        exec.submit(() -> {
            try {
                Path shotDir = makeShotDir();
                RunReport rr = engine.runTestCase(name, steps, dfPath, dfSheet, browser, retries, shotDir, this::log);
                SuiteReport sr = new SuiteReport();
                sr.name = name;
                sr.startedAt = startedAt;
                sr.browser = browser.label();
                sr.suite = false;
                sr.totalDurationMs = rr.totalDurationMs;
                sr.reports.add(rr);
                finishRun(sr);
            } catch (Throwable t) {
                log("Run error: " + t.getMessage());
                SwingUtilities.invokeLater(() -> {
                    setRunning(false);
                    setStatus("Failed", TatsTheme.Tone.DANGER);
                });
            }
        });
    }

    private void runSuite() {
        final List<String> names = new ArrayList<>();
        for (int i = 0; i < memberModel.size(); i++) {
            names.add(memberModel.get(i));
        }
        if (names.isEmpty()) {
            log("Suite is empty.");
            return;
        }
        final int retries = (Integer) retrySpinner.getValue();
        final Browser browser = selectedBrowser();
        final String sName = currentSuiteName == null ? "unsaved suite" : currentSuiteName;
        final String startedAt = LocalDateTime.now().format(TS_HUMAN);
        setRunning(true);
        setStatus("Running suite", TatsTheme.Tone.BRAND);
        bottomTabs.setSelectedIndex(0);
        log("=== Run suite '" + sName + "' (" + names.size() + " case(s)) ===");
        exec.submit(() -> {
            try {
                List<TestCase> tcs = new ArrayList<>();
                for (String n : names) {
                    try {
                        tcs.add(testCaseStore.load(n));
                    } catch (Exception ex) {
                        log("Skipped '" + n + "': " + ex.getMessage());
                    }
                }
                if (tcs.isEmpty()) {
                    SwingUtilities.invokeLater(() -> {
                        setRunning(false);
                        setStatus("Ready", TatsTheme.Tone.NEUTRAL);
                    });
                    return;
                }
                Path shotDir = makeShotDir();
                SuiteReport sr = engine.runSuite(sName, tcs, browser, retries, shotDir, startedAt, this::log);
                sr.browser = browser.label();
                finishRun(sr);
            } catch (Throwable t) {
                log("Suite error: " + t.getMessage());
                SwingUtilities.invokeLater(() -> {
                    setRunning(false);
                    setStatus("Failed", TatsTheme.Tone.DANGER);
                });
            }
        });
    }

    private void finishRun(SuiteReport sr) {
        lastReport = sr;
        int passed = sr.passedTestCases();
        int total = sr.totalTestCases();
        boolean allPassed = passed == total;
        SwingUtilities.invokeLater(() -> {
            setRunning(false);
            reportBtn.setEnabled(true);
            setStatus(allPassed ? "Passed " + passed + "/" + total : "Failed " + passed + "/" + total,
                    allPassed ? TatsTheme.Tone.SUCCESS : TatsTheme.Tone.DANGER);
            log("=== Done: " + passed + "/" + total + " passed ===");
            promptSaveReport(passed, total);
        });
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

    // ---- Reports & export --------------------------------------------------

    private void promptSaveReport(int passed, int total) {
        Object[] opts = {"Save HTML", "Save PDF", "Later"};
        int ch = JOptionPane.showOptionDialog(this,
                "Run finished: " + passed + "/" + total + " passed.\nSave report now?",
                "Run Complete", JOptionPane.DEFAULT_OPTION,
                passed == total ? JOptionPane.INFORMATION_MESSAGE : JOptionPane.WARNING_MESSAGE,
                null, opts, opts[0]);
        if (ch == 0) {
            saveReport("html");
        } else if (ch == 1) {
            saveReport("pdf");
        }
    }

    private void chooseAndSaveReport() {
        if (lastReport == null) {
            log("Run a test first.");
            return;
        }
        Object[] opts = {"HTML", "PDF"};
        int ch = JOptionPane.showOptionDialog(this, "Choose report format:", "Save Report",
                JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE, null, opts, opts[0]);
        if (ch == 0) {
            saveReport("html");
        } else if (ch == 1) {
            saveReport("pdf");
        }
    }

    private void saveReport(String format) {
        if (lastReport == null) {
            return;
        }
        try {
            project.ensureDirs();
            String base = sanitize(lastReport.name) + "_" + LocalDateTime.now().format(TS_FILE) + "." + format;
            JFileChooser fc = new JFileChooser(project.reports().toFile());
            fc.setSelectedFile(new File(base));
            if (fc.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) {
                return;
            }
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
            String ts = LocalDateTime.now().format(TS_FILE);
            String ext = FORMAT_PLAYWRIGHT.equals(formatCombo.getSelectedItem()) ? ".spec.ts" : ".groovy";
            String base = sanitize(currentTestCaseName == null ? "recorded" : currentTestCaseName) + "_" + ts + ext;
            JFileChooser fc = new JFileChooser(project.scripts().toFile());
            fc.setSelectedFile(new File(base));
            if (fc.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
                Path p = fc.getSelectedFile().toPath();
                Files.write(p, scriptArea.getText().getBytes(StandardCharsets.UTF_8));
                log("Exported: " + p.toAbsolutePath());
            }
        } catch (IOException ex) {
            log("Export error: " + ex.getMessage());
        }
    }

    private void setRecordingUi(boolean recording) {
        this.isRecording = recording;
        TatsTheme.styleRecordButton(recordBtn, recording);
        recordBtn.setEnabled(!recording);
        stopBtn.setEnabled(recording);
        urlField.setEnabled(!recording);
        browserCombo.setEnabled(!recording);
        runBtn.setEnabled(!recording);
        runSuiteBtn.setEnabled(!recording);
        genBtn.setEnabled(!recording);
        boolean hasRows = stepModel.getRowCount() > 0;
        deleteBtn.setEnabled(!recording && hasRows);
        upBtn.setEnabled(!recording && hasRows);
        downBtn.setEnabled(!recording && hasRows);
        clearBtn.setEnabled(!recording && hasRows);
    }

    private void setRunning(boolean running) {
        runBtn.setEnabled(!running);
        runSuiteBtn.setEnabled(!running);
        recordBtn.setEnabled(!running);
        genBtn.setEnabled(!running);
        newTcBtn.setEnabled(!running);
        openTcBtn.setEnabled(!running);
        saveTcBtn.setEnabled(!running);
        boolean hasRows = stepModel.getRowCount() > 0;
        deleteBtn.setEnabled(!running && hasRows);
        upBtn.setEnabled(!running && hasRows);
        downBtn.setEnabled(!running && hasRows);
        clearBtn.setEnabled(!running && hasRows);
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
        private final String[] cols = {"#", "Action", "Label", "Value", "Target (XPath)"};
        private final List<Step> steps = new ArrayList<>();
        private Runnable onChange;

        void setOnChange(Runnable r) { this.onChange = r; }

        private void notifyChange() {
            if (onChange != null) {
                onChange.run();
            }
        }

        void addStep(Step s) {
            steps.add(s);
            int r = steps.size() - 1;
            fireTableRowsInserted(r, r);
        }

        void setSteps(List<Step> newSteps) {
            steps.clear();
            if (newSteps != null) {
                steps.addAll(newSteps);
            }
            fireTableDataChanged();
        }

        void clear() {
            int n = steps.size();
            steps.clear();
            if (n > 0) {
                fireTableRowsDeleted(0, n - 1);
            }
        }

        void removeRows(int[] rows) {
            if (rows.length == 0) {
                return;
            }
            int[] sorted = rows.clone();
            Arrays.sort(sorted);
            for (int i = sorted.length - 1; i >= 0; i--) {
                if (sorted[i] >= 0 && sorted[i] < steps.size()) {
                    steps.remove(sorted[i]);
                }
            }
            fireTableDataChanged();
            notifyChange();
        }

        int[] moveUp(int[] rows) {
            int[] sorted = rows.clone();
            Arrays.sort(sorted);
            if (sorted.length == 0 || sorted[0] == 0) {
                return sorted;
            }
            for (int r : sorted) {
                Collections.swap(steps, r, r - 1);
            }
            int[] moved = new int[sorted.length];
            for (int i = 0; i < sorted.length; i++) {
                moved[i] = sorted[i] - 1;
            }
            fireTableDataChanged();
            notifyChange();
            return moved;
        }

        int[] moveDown(int[] rows) {
            int[] sorted = rows.clone();
            Arrays.sort(sorted);
            if (sorted.length == 0 || sorted[sorted.length - 1] == steps.size() - 1) {
                return sorted;
            }
            for (int i = sorted.length - 1; i >= 0; i--) {
                Collections.swap(steps, sorted[i], sorted[i] + 1);
            }
            int[] moved = new int[sorted.length];
            for (int i = 0; i < sorted.length; i++) {
                moved[i] = sorted[i] + 1;
            }
            fireTableDataChanged();
            notifyChange();
            return moved;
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
                case 4 -> s.getXpath();
                default -> "";
            };
        }

        @Override public Class<?> getColumnClass(int c) { return c == 0 ? Integer.class : Object.class; }
        @Override public boolean isCellEditable(int r, int c) { return c == 2 || c == 3 || c == 4; }

        @Override
        public void setValueAt(Object value, int r, int c) {
            Step s = steps.get(r);
            String v = value == null ? "" : value.toString();
            switch (c) {
                case 2 -> s.setLabel(v);
                case 3 -> s.setValue(v);
                case 4 -> s.setXpath(v);
                default -> { return; }
            }
            fireTableCellUpdated(r, c);
            notifyChange();
        }
    }
}
