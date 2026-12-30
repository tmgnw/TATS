package com.bni.tats.ui;

import com.bni.tats.data.PostmanImporter;
import com.bni.tats.exec.ApiExecutor;
import com.bni.tats.exec.ApiRunner;
import com.bni.tats.model.ApiItem;
import com.bni.tats.model.ApiRequest;
import com.bni.tats.model.ApiTestCase;
import com.bni.tats.model.Project;
import com.bni.tats.model.TestSuite;
import com.bni.tats.persistence.ApiTestCaseStore;
import com.bni.tats.persistence.ProjectStore;
import com.bni.tats.persistence.TestSuiteStore;
import com.bni.tats.report.ReportGenerator;
import com.bni.tats.report.SuiteReport;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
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
import javax.swing.JPasswordField;
import javax.swing.JRadioButton;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.JTree;
import javax.swing.KeyStroke;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.DefaultTableModel;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeModel;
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
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Precision monochrome API testing workspace: Postman collections, HTTP requests, cases, suites, reports. */
public class ApiMainWindow extends JFrame {

    private static final DateTimeFormatter TS_FILE = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss");
    private static final DateTimeFormatter TS_HUMAN = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final Project project;
    private final Runnable onClose;
    private final PostmanImporter importer = new PostmanImporter();
    private final ApiExecutor executor = new ApiExecutor();
    private final ApiRunner runner = new ApiRunner();
    private final ProjectStore projectStore = new ProjectStore();
    private final ReportGenerator reportGenerator = new ReportGenerator();
    private final ExecutorService exec = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "api-worker");
        t.setDaemon(true);
        return t;
    });

    private PostmanImporter.Collection collection;
    private final Map<String, String> envVars = new LinkedHashMap<>();
    private final List<String> allTestCases = new ArrayList<>();
    private SuiteReport lastReport;
    private String respStatusText = "Idle";
    private TatsTheme.Tone respStatusTone = TatsTheme.Tone.NEUTRAL;

    // Sidebar utilities
    private final JTextField searchField = TatsTheme.createSearchField("Search cases");
    private final JButton backBtn = new JButton("All projects");
    private final JButton themeBtn = TatsTheme.createThemeToggleButton();

    // Top 44px Header
    private final JLabel breadcrumb = TatsTheme.breadcrumbLabel("TATS");
    private final JLabel infoLabel = new JLabel("no collection");
    private final JButton importColBtn = new JButton("Import collection");
    private final JButton importEnvBtn = new JButton("Import env");
    private final JButton runBtn = new JButton("Run collection");
    private final JButton reportBtn = new JButton("Report");

    // Collection tree
    private final DefaultMutableTreeNode rootNode = new DefaultMutableTreeNode("Collection");
    private final DefaultTreeModel treeModel = new DefaultTreeModel(rootNode);
    private final JTree tree = new JTree(treeModel);
    private final CardLayout colCards = new CardLayout();
    private final JPanel colCardPanel = new JPanel(colCards);

    // Request editor
    private final JComboBox<String> methodCombo =
            new JComboBox<>(new String[]{"GET", "POST", "PUT", "PATCH", "DELETE", "HEAD", "OPTIONS"});
    private final JTextField urlField = new JTextField();
    private final JButton sendBtn = new JButton("Send");

    private final KeyValueTable paramsTable = new KeyValueTable();
    private final KeyValueTable headersTable = new KeyValueTable();

    // Authorization
    private final String[] authTypes = {"Inherit auth from parent", "No Auth", "Basic Auth", "Bearer Token",
            "JWT Bearer", "Digest Auth", "OAuth 1.0", "OAuth 2.0", "Hawk Authentication", "AWS Signature",
            "NTLM Authentication", "API Key", "Akamai EdgeGrid", "ASAP (Atlassian)"};
    private final JComboBox<String> authCombo = new JComboBox<>(authTypes);
    private final CardLayout authCards = new CardLayout();
    private final JPanel authCardPanel = new JPanel(authCards);
    private final JTextField bearerToken = new JTextField();
    private final JTextField basicUser = new JTextField();
    private final JPasswordField basicPass = new JPasswordField();
    private final JTextField apiKeyName = new JTextField();
    private final JTextField apiKeyValue = new JTextField();
    private final JComboBox<String> apiKeyIn = new JComboBox<>(new String[]{"Header", "Query Params"});

    // Body
    private final JRadioButton bNone = new JRadioButton("none");
    private final JRadioButton bForm = new JRadioButton("form-data");
    private final JRadioButton bUrlEnc = new JRadioButton("x-www-form-urlencoded");
    private final JRadioButton bRaw = new JRadioButton("raw", true);
    private final JRadioButton bBinary = new JRadioButton("binary");
    private final JRadioButton bGraphql = new JRadioButton("GraphQL");
    private final JComboBox<String> rawLangCombo =
            new JComboBox<>(new String[]{"Text", "JSON", "JavaScript", "HTML", "XML"});
    private final JTextArea bodyArea = new JTextArea();

    private final JTextArea preScriptArea = new JTextArea();
    private final JTextArea testScriptArea = new JTextArea();
    private final JTextArea settingsArea = new JTextArea();
    private final JLabel statusPill = TatsTheme.statusPill("Idle", TatsTheme.Tone.NEUTRAL);
    private final JTextArea responseArea = new JTextArea();
    private final JTabbedPane responseTabs = new JTabbedPane();
    private final CardLayout respCards = new CardLayout();
    private final JPanel respCardPanel = new JPanel(respCards);
    private final JComboBox<String> bodyFormatCombo = new JComboBox<>(
            new String[]{"JSON", "XML", "HTML", "JavaScript", "YAML", "Markdown", "Raw", "Hex", "Base64"});
    private final JButton copyRespBtn = new JButton("Copy");
    private final DefaultTableModel cookiesModel = new DefaultTableModel(
            new Object[]{"Name", "Value", "Domain", "Path", "Expires", "HttpOnly", "Secure"}, 0);
    private final JTable cookiesTable = new JTable(cookiesModel);
    private final DefaultTableModel respHeadersModel = new DefaultTableModel(
            new Object[]{"Key", "Value"}, 0);
    private final JTable respHeadersTable = new JTable(respHeadersModel);
    private String lastBody = "";
    private boolean suppressFmt;
    private final JTextArea logArea = new JTextArea();
    private final JButton clearLogBtn = new JButton("Clear");

    private ApiRequest currentRequest;

    // Test Cases / Test Suites side rail
    private final ApiTestCaseStore tcStore;
    private final TestSuiteStore suiteStore;
    private final JTabbedPane westTabs = new JTabbedPane();
    private final DefaultListModel<String> tcListModel = new DefaultListModel<>();
    private final JList<String> tcList = new JList<>(tcListModel);
    private final CardLayout tcCards = new CardLayout();
    private final JPanel tcCardPanel = new JPanel(tcCards);
    private final JComboBox<String> suiteCombo = new JComboBox<>();
    private final DefaultListModel<String> memberModel = new DefaultListModel<>();
    private final JList<String> memberList = new JList<>(memberModel);
    private String currentTcName;
    private String currentSuiteName;
    private boolean suppressSuiteEvents;

    private final JButton saveAsTcBtn = new JButton("Save as case");
    private final JButton openTcBtn = new JButton("Open");
    private final JButton runTcBtn = new JButton("Run");
    private final JButton renameTcBtn = new JButton("Rename");
    private final JButton deleteTcBtn = new JButton("Delete");
    private final JButton addToSuiteBtn = new JButton("Add to suite");
    private final JButton newSuiteBtn = new JButton("New");
    private final JButton saveSuiteBtn = new JButton("Save");
    private final JButton deleteSuiteBtn = new JButton("Delete");
    private final JButton runSuiteBtn = new JButton("Run suite");
    private final JButton removeMemberBtn = new JButton("Remove");
    private final JButton memberUpBtn = new JButton("Up");
    private final JButton memberDownBtn = new JButton("Down");

    private JPanel railPanel;
    private JPanel railBottom;
    private JPanel rightShell;
    private JPanel headerBar;
    private JPanel reqPanel;
    private JPanel respPanel;
    private JPanel colEmptyPanel;
    private JPanel tcEmptyPanel;
    private JPanel respEmptyPanel;
    private JScrollPane treeScroll;
    private JScrollPane tcScroll;
    private JScrollPane memberScroll;
    private JScrollPane bodyScroll;
    private JScrollPane respBodyScroll;
    private JScrollPane cookiesScroll;
    private JScrollPane headersScroll;
    private JScrollPane logScroll;
    private JSplitPane centerSplit;
    private final Runnable themeListener = this::applyThemeColors;

    public ApiMainWindow(Project project, Runnable onClose) {
        super("TATS");
        this.project = project;
        this.onClose = onClose;
        this.tcStore = new ApiTestCaseStore(project);
        this.suiteStore = new TestSuiteStore(project);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setSize(1340, 840);
        setMinimumSize(new Dimension(1020, 640));
        setLocationRelativeTo(null);
        buildUi();
        wireActions();
        applyThemeColors();
        TatsTheme.installSlashSearch(getRootPane(), searchField);
        try {
            project.ensureDirs();
        } catch (IOException ex) {
            log("Could not create project folders: " + ex.getMessage());
        }
        updateTitle();
        autoLoadFromProject();
        refreshTestCases();
        refreshSuites();
        TatsTheme.onThemeChange(themeListener);
        log("Opened API project '" + project.getName() + "'.");
    }

    private void buildUi() {
        // Left Sidebar (256px, #F8F8FA)
        buildWest();

        // Right Workspace (#FFFFFF)
        rightShell = new JPanel(new BorderLayout());

        // 44px Header Bar
        headerBar = new JPanel(new BorderLayout(10, 0));
        headerBar.setPreferredSize(new Dimension(0, 44));

        JPanel headerLeft = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 10));
        headerLeft.setOpaque(false);
        infoLabel.setFont(TatsTheme.monoFont(11));
        headerLeft.add(breadcrumb);
        headerLeft.add(infoLabel);

        JPanel headerRight = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 7));
        headerRight.setOpaque(false);
        headerRight.add(importColBtn);
        headerRight.add(importEnvBtn);
        headerRight.add(runBtn);
        headerRight.add(reportBtn);
        headerBar.add(headerLeft, BorderLayout.WEST);
        headerBar.add(headerRight, BorderLayout.EAST);

        // Request Pane
        JPanel urlRow = new JPanel(new BorderLayout(6, 0));
        urlRow.setOpaque(false);
        methodCombo.setPreferredSize(new Dimension(96, 30));
        methodCombo.setFont(TatsTheme.monoFont(12));
        methodCombo.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        TatsTheme.styleMonoField(urlField, "https://api.example.com/v1/users");
        urlField.setPreferredSize(new Dimension(420, 30));
        urlRow.add(methodCombo, BorderLayout.WEST);
        urlRow.add(urlField, BorderLayout.CENTER);
        urlRow.add(sendBtn, BorderLayout.EAST);

        JTabbedPane reqTabs = new JTabbedPane();
        TatsTheme.styleTabs(reqTabs);
        reqTabs.addTab("Params", paramsTable);
        reqTabs.addTab("Authorization", buildAuthTab());
        reqTabs.addTab("Headers", headersTable);
        reqTabs.addTab("Body", buildBodyTab());
        reqTabs.addTab("Pre-request", readOnly(preScriptArea, "Pre-request script (read-only)"));
        reqTabs.addTab("Tests", readOnly(testScriptArea, "Postman test script (read-only)"));
        reqTabs.addTab("Settings", readOnly(settingsArea, null));
        reqTabs.setSelectedIndex(0);
        settingsArea.setText("Pass rule: HTTP 2xx status codes.\n"
                + "Supported auth: Basic Auth, Bearer Token, API Key (Header or Query Params).\n"
                + "Postman pre-request and test scripts are shown for reference.");

        reqPanel = new JPanel(new BorderLayout(0, 8));
        reqPanel.setBorder(BorderFactory.createEmptyBorder(10, 16, 8, 16));
        reqPanel.add(urlRow, BorderLayout.NORTH);
        reqPanel.add(reqTabs, BorderLayout.CENTER);

        // Response Pane
        responseArea.setEditable(false);
        respBodyScroll = new JScrollPane(responseArea);
        JPanel fmtRow = new JPanel(new BorderLayout());
        fmtRow.setOpaque(false);
        fmtRow.setBorder(BorderFactory.createEmptyBorder(4, 0, 4, 0));
        JPanel fmtLeft = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        fmtLeft.setOpaque(false);
        bodyFormatCombo.setPreferredSize(new Dimension(112, 26));
        bodyFormatCombo.setFont(TatsTheme.font(Font.PLAIN, 12));
        fmtLeft.add(new JLabel("Format"));
        fmtLeft.add(bodyFormatCombo);
        bodyFormatCombo.addActionListener(e -> {
            if (!suppressFmt) {
                renderBody();
            }
        });
        JPanel fmtRight = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        fmtRight.setOpaque(false);
        fmtRight.add(copyRespBtn);
        fmtRow.add(fmtLeft, BorderLayout.WEST);
        fmtRow.add(fmtRight, BorderLayout.EAST);

        JPanel bodyTab = new JPanel(new BorderLayout());
        bodyTab.setOpaque(false);
        bodyTab.add(fmtRow, BorderLayout.NORTH);
        bodyTab.add(respBodyScroll, BorderLayout.CENTER);

        cookiesScroll = new JScrollPane(cookiesTable);
        headersScroll = new JScrollPane(respHeadersTable);

        logArea.setEditable(false);
        logScroll = new JScrollPane(logArea);
        JPanel logToolbar = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 4));
        logToolbar.setOpaque(false);
        logToolbar.add(clearLogBtn);
        JPanel logTab = new JPanel(new BorderLayout());
        logTab.setOpaque(false);
        logTab.add(logToolbar, BorderLayout.NORTH);
        logTab.add(logScroll, BorderLayout.CENTER);

        responseTabs.addTab("Body", bodyTab);
        responseTabs.addTab("Cookies", cookiesScroll);
        responseTabs.addTab("Headers", headersScroll);
        responseTabs.addTab("Run Log", logTab);
        TatsTheme.styleTabs(responseTabs);

        respEmptyPanel = buildRespEmpty();
        respCardPanel.setOpaque(false);
        respCardPanel.add(responseTabs, "data");
        respCardPanel.add(respEmptyPanel, "empty");
        respCards.show(respCardPanel, "empty");

        JPanel respHeader = new JPanel(new BorderLayout(8, 0));
        respHeader.setOpaque(false);
        respHeader.setBorder(BorderFactory.createEmptyBorder(0, 0, 6, 0));
        JLabel respTitle = new JLabel("Response");
        respTitle.setFont(TatsTheme.font(Font.BOLD, 13.5f));
        respHeader.add(respTitle, BorderLayout.WEST);
        respHeader.add(statusPill, BorderLayout.EAST);

        respPanel = new JPanel(new BorderLayout());
        respPanel.setBorder(BorderFactory.createEmptyBorder(8, 16, 10, 16));
        respPanel.add(respHeader, BorderLayout.NORTH);
        respPanel.add(respCardPanel, BorderLayout.CENTER);

        centerSplit = new JSplitPane(JSplitPane.VERTICAL_SPLIT, reqPanel, respPanel);
        centerSplit.setResizeWeight(0.52);
        TatsTheme.styleSplitPane(centerSplit);

        rightShell.add(headerBar, BorderLayout.NORTH);
        rightShell.add(centerSplit, BorderLayout.CENTER);

        setLayout(new BorderLayout());
        add(railPanel, BorderLayout.WEST);
        add(rightShell, BorderLayout.CENTER);
    }

    private JPanel buildRespEmpty() {
        return TatsTheme.emptyState(
                TatsIcons.Kind.SEND,
                "No response yet",
                "Enter an endpoint URL above or pick a request from Collection, then click Send.",
                null, null);
    }

    private void buildWest() {
        JPanel searchWrap = new JPanel(new BorderLayout());
        searchWrap.setOpaque(false);
        searchWrap.setBorder(BorderFactory.createEmptyBorder(10, 10, 6, 10));
        searchField.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { applyCaseFilter(); }
            @Override public void removeUpdate(DocumentEvent e) { applyCaseFilter(); }
            @Override public void changedUpdate(DocumentEvent e) { applyCaseFilter(); }
        });
        searchWrap.add(searchField, BorderLayout.CENTER);

        // Tab 1: Collection
        treeScroll = new JScrollPane(tree);
        colEmptyPanel = TatsTheme.emptyState(
                TatsIcons.Kind.API,
                "No collection",
                "Import a Postman collection (.json) to browse endpoints.",
                "Import collection",
                this::importCollection, 165);
        colCardPanel.setOpaque(false);
        colCardPanel.add(treeScroll, "tree");
        colCardPanel.add(colEmptyPanel, "empty");
        colCards.show(colCardPanel, "empty");

        saveAsTcBtn.addActionListener(e -> saveCurrentAsTestCase());
        JPanel colTab = new JPanel(new BorderLayout(0, 8));
        colTab.setOpaque(false);
        colTab.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        colTab.add(colCardPanel, BorderLayout.CENTER);
        colTab.add(saveAsTcBtn, BorderLayout.SOUTH);

        // Tab 2: Cases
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
                "Save any request to reuse it here.",
                null, null, 165);
        tcCardPanel.setOpaque(false);
        tcCardPanel.add(tcScroll, "list");
        tcCardPanel.add(tcEmptyPanel, "empty");

        openTcBtn.addActionListener(e -> openTestCase(tcList.getSelectedValue()));
        runTcBtn.addActionListener(e -> runTestCaseSelected());
        renameTcBtn.addActionListener(e -> renameTestCase());
        deleteTcBtn.addActionListener(e -> deleteTestCase());
        addToSuiteBtn.addActionListener(e -> addSelectedTcToSuite());

        JPanel tcBtns = new JPanel(new GridLayout(0, 2, 4, 4));
        tcBtns.setOpaque(false);
        tcBtns.add(openTcBtn);
        tcBtns.add(runTcBtn);
        tcBtns.add(renameTcBtn);
        tcBtns.add(deleteTcBtn);
        JPanel tcSouth = new JPanel(new BorderLayout(0, 4));
        tcSouth.setOpaque(false);
        tcSouth.add(tcBtns, BorderLayout.CENTER);
        tcSouth.add(addToSuiteBtn, BorderLayout.SOUTH);

        JPanel tcTab = new JPanel(new BorderLayout(0, 8));
        tcTab.setOpaque(false);
        tcTab.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        tcTab.add(tcCardPanel, BorderLayout.CENTER);
        tcTab.add(tcSouth, BorderLayout.SOUTH);

        // Tab 3: Suites
        memberList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        memberList.setFixedCellHeight(28);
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
            if (sel != null && !sel.toString().isBlank()) {
                loadSuite(sel.toString());
            }
        });

        JPanel suiteSel = new JPanel(new BorderLayout(6, 0));
        suiteSel.setOpaque(false);
        suiteSel.add(new JLabel("Suite"), BorderLayout.WEST);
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

        westTabs.addTab("Collection", colTab);
        westTabs.addTab("Cases", tcTab);
        westTabs.addTab("Suites", suiteTab);
        TatsTheme.styleTabs(westTabs);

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
        railPanel.setPreferredSize(new Dimension(256, 0));
        railPanel.add(searchWrap, BorderLayout.NORTH);
        railPanel.add(westTabs, BorderLayout.CENTER);
        railPanel.add(railBottom, BorderLayout.SOUTH);
    }

    private JScrollPane readOnly(JTextArea area, String tip) {
        area.setEditable(false);
        TatsTheme.styleCodeArea(area);
        if (tip != null) {
            area.setToolTipText(tip);
        }
        JScrollPane sp = new JScrollPane(area);
        TatsTheme.styleScrollPane(sp);
        return sp;
    }

    private JPanel buildAuthTab() {
        JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 8));
        row.setOpaque(false);
        authCombo.setPreferredSize(new Dimension(220, 28));
        authCombo.setFont(TatsTheme.font(Font.PLAIN, 12));
        row.add(new JLabel("Type"));
        row.add(authCombo);

        TatsTheme.styleMonoField(bearerToken, "Bearer token");
        TatsTheme.styleTextField(basicUser, "Username");
        basicPass.setFont(TatsTheme.font(Font.PLAIN, 12));
        TatsTheme.styleMonoField(apiKeyName, "X-API-Key");
        TatsTheme.styleMonoField(apiKeyValue, "Value");

        authCardPanel.setOpaque(false);
        authCardPanel.setBorder(BorderFactory.createEmptyBorder(4, 8, 8, 8));
        authCardPanel.add(new JLabel("This request does not use authorization."), "none");
        authCardPanel.add(fields(new String[]{"Token"}, bearerToken), "bearer");
        authCardPanel.add(fields(new String[]{"Username", "Password"}, basicUser, basicPass), "basic");
        JPanel apikey = new JPanel(new GridLayout(0, 2, 8, 6));
        apikey.setOpaque(false);
        apikey.add(new JLabel("Key"));
        apikey.add(apiKeyName);
        apikey.add(new JLabel("Value"));
        apikey.add(apiKeyValue);
        apikey.add(new JLabel("Add to"));
        apikey.add(apiKeyIn);
        JPanel apikeyWrap = new JPanel(new BorderLayout());
        apikeyWrap.setOpaque(false);
        apikeyWrap.add(apikey, BorderLayout.NORTH);
        authCardPanel.add(apikeyWrap, "apikey");
        authCardPanel.add(new JLabel("Shown for reference (not sent automatically yet)."), "other");

        JPanel p = new JPanel(new BorderLayout());
        p.setOpaque(false);
        p.add(row, BorderLayout.NORTH);
        p.add(authCardPanel, BorderLayout.CENTER);
        authCombo.addActionListener(e -> authCards.show(authCardPanel, authCardId((String) authCombo.getSelectedItem())));
        return p;
    }

    private JPanel fields(String[] labels, JTextField... fs) {
        JPanel p = new JPanel(new GridLayout(0, 2, 8, 6));
        p.setOpaque(false);
        for (int i = 0; i < labels.length; i++) {
            JLabel l = new JLabel(labels[i]);
            l.setLabelFor(fs[i]);
            p.add(l);
            p.add(fs[i]);
        }
        JPanel wrap = new JPanel(new BorderLayout());
        wrap.setOpaque(false);
        wrap.add(p, BorderLayout.NORTH);
        return wrap;
    }

    private static String authCardId(String sel) {
        if (sel == null) {
            return "none";
        }
        return switch (sel) {
            case "Basic Auth" -> "basic";
            case "Bearer Token", "JWT Bearer" -> "bearer";
            case "API Key" -> "apikey";
            case "No Auth", "Inherit auth from parent" -> "none";
            default -> "other";
        };
    }

    private JPanel buildBodyTab() {
        JPanel modes = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        modes.setOpaque(false);
        ButtonGroup g = new ButtonGroup();
        for (JRadioButton rb : new JRadioButton[]{bNone, bForm, bUrlEnc, bRaw, bBinary, bGraphql}) {
            rb.setOpaque(false);
            rb.setFont(TatsTheme.font(Font.PLAIN, 12));
            rb.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            g.add(rb);
            modes.add(rb);
        }
        rawLangCombo.setPreferredSize(new Dimension(108, 26));
        rawLangCombo.setFont(TatsTheme.font(Font.PLAIN, 12));
        modes.add(rawLangCombo);
        Runnable sync = () -> {
            rawLangCombo.setEnabled(bRaw.isSelected());
            bodyArea.setEnabled(!bNone.isSelected() && !bBinary.isSelected());
        };
        for (JRadioButton rb : new JRadioButton[]{bNone, bForm, bUrlEnc, bRaw, bBinary, bGraphql}) {
            rb.addActionListener(e -> sync.run());
        }
        bodyScroll = new JScrollPane(bodyArea);
        JPanel p = new JPanel(new BorderLayout(0, 4));
        p.setOpaque(false);
        p.add(modes, BorderLayout.NORTH);
        p.add(bodyScroll, BorderLayout.CENTER);
        sync.run();
        return p;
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

        reqPanel.setBackground(TatsTheme.surface());
        reqPanel.setOpaque(true);
        respPanel.setBackground(TatsTheme.surface());
        respPanel.setOpaque(true);

        infoLabel.setForeground(TatsTheme.textHelper());
        TatsTheme.updateBreadcrumb(breadcrumb, "TATS", project.getName(), "API");
        TatsTheme.updateStatusPill(statusPill, respStatusText, respStatusTone);

        TatsTheme.styleSearchField(searchField, "Search cases");
        TatsTheme.styleSidebarNavButton(backBtn,
                TatsIcons.of(TatsIcons.Kind.ARROW_LEFT, 14, TatsTheme.iconDefault()), false);
        TatsTheme.updateThemeToggleButton(themeBtn);

        TatsTheme.styleSecondaryButton(importColBtn, TatsIcons.of(TatsIcons.Kind.FOLDER, 14, TatsTheme.iconDefault()));
        TatsTheme.styleSecondaryButton(importEnvBtn, null);
        TatsTheme.styleRunButton(runBtn, TatsIcons.of(TatsIcons.Kind.PLAY, 13, TatsTheme.primaryInk()));
        TatsTheme.styleSecondaryButton(reportBtn, TatsIcons.of(TatsIcons.Kind.REPORT, 14, TatsTheme.iconDefault()));

        TatsTheme.stylePrimaryButton(sendBtn, TatsIcons.of(TatsIcons.Kind.SEND, 13, TatsTheme.primaryInk()));
        TatsTheme.styleSecondaryButton(copyRespBtn, TatsIcons.of(TatsIcons.Kind.COPY, 13, TatsTheme.iconDefault()));
        TatsTheme.styleGhostButton(clearLogBtn, null);

        TatsTheme.stylePrimaryButton(saveAsTcBtn, null);
        TatsTheme.styleSecondaryButton(openTcBtn, null);
        TatsTheme.styleRunButton(runTcBtn, TatsIcons.of(TatsIcons.Kind.PLAY, 12, TatsTheme.primaryInk()));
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

        paramsTable.applyTheme();
        headersTable.applyTheme();
        TatsTheme.styleTable(cookiesTable);
        TatsTheme.styleTable(respHeadersTable);
        TatsTheme.styleCodeArea(bodyArea);
        TatsTheme.styleCodeArea(responseArea);
        TatsTheme.styleCodeArea(preScriptArea);
        TatsTheme.styleCodeArea(testScriptArea);
        TatsTheme.styleCodeArea(settingsArea);
        TatsTheme.styleCodeArea(logArea);

        TatsTheme.styleScrollPane(treeScroll);
        TatsTheme.styleScrollPane(tcScroll);
        TatsTheme.styleScrollPane(memberScroll);
        TatsTheme.styleBorderedScrollPane(bodyScroll);
        TatsTheme.styleBorderedScrollPane(respBodyScroll);
        TatsTheme.styleScrollPane(cookiesScroll);
        TatsTheme.styleScrollPane(headersScroll);
        TatsTheme.styleScrollPane(logScroll);
        TatsTheme.styleSplitPane(centerSplit);

        tree.setBackground(TatsTheme.rail());
        treeScroll.getViewport().setBackground(TatsTheme.rail());
        tcList.setBackground(TatsTheme.rail());
        tcScroll.getViewport().setBackground(TatsTheme.rail());
        memberList.setBackground(TatsTheme.rail());
        memberScroll.getViewport().setBackground(TatsTheme.rail());

        colCardPanel.remove(colEmptyPanel);
        colEmptyPanel = TatsTheme.emptyState(
                TatsIcons.Kind.API,
                "No collection",
                "Import a Postman collection (.json) to browse endpoints.",
                "Import collection",
                this::importCollection, 165);
        colEmptyPanel.setBackground(TatsTheme.rail());
        colCardPanel.add(colEmptyPanel, "empty");
        colCards.show(colCardPanel, collection == null ? "empty" : "tree");

        tcCardPanel.remove(tcEmptyPanel);
        tcEmptyPanel = TatsTheme.emptyState(
                TatsIcons.Kind.REPORT,
                "No saved cases",
                "Save any request to reuse it here.",
                null, null, 165);
        tcEmptyPanel.setBackground(TatsTheme.rail());
        tcCardPanel.add(tcEmptyPanel, "empty");
        tcCards.show(tcCardPanel, tcListModel.isEmpty() ? "empty" : "list");

        respCardPanel.remove(respEmptyPanel);
        respEmptyPanel = buildRespEmpty();
        respCardPanel.add(respEmptyPanel, "empty");
        respCards.show(respCardPanel, lastBody.isEmpty() && respStatusTone == TatsTheme.Tone.NEUTRAL ? "empty" : "data");
    }

    private void wireActions() {
        backBtn.addActionListener(e -> dispatchEvent(new WindowEvent(this, WindowEvent.WINDOW_CLOSING)));
        importColBtn.addActionListener(e -> importCollection());
        importEnvBtn.addActionListener(e -> importEnvironment());
        runBtn.addActionListener(e -> runCollection());
        reportBtn.addActionListener(e -> chooseAndSaveReport());
        sendBtn.addActionListener(e -> sendCurrent());
        copyRespBtn.addActionListener(e -> {
            if (!responseArea.getText().isBlank()) {
                Toolkit.getDefaultToolkit().getSystemClipboard()
                        .setContents(new StringSelection(responseArea.getText()), null);
                log("Copied response body to clipboard.");
            }
        });
        clearLogBtn.addActionListener(e -> logArea.setText(""));
        reportBtn.setEnabled(false);

        tree.addTreeSelectionListener(e -> {
            DefaultMutableTreeNode node = (DefaultMutableTreeNode) tree.getLastSelectedPathComponent();
            if (node != null && node.getUserObject() instanceof ApiItem item && item.request != null) {
                showRequest(item.request);
            }
        });

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                TatsTheme.removeThemeListener(themeListener);
                exec.shutdownNow();
                if (onClose != null) {
                    onClose.run();
                }
            }
        });
    }

    private void setRespStatus(String text, TatsTheme.Tone tone) {
        respStatusText = text;
        respStatusTone = tone;
        SwingUtilities.invokeLater(() -> TatsTheme.updateStatusPill(statusPill, text, tone));
    }

    // ---- Import / load ------------------------------------------------------

    private void autoLoadFromProject() {
        try {
            if (project.getApiEnvironmentPath() != null && Files.exists(Paths.get(project.getApiEnvironmentPath()))) {
                envVars.clear();
                envVars.putAll(importer.importEnvironment(Paths.get(project.getApiEnvironmentPath())));
            }
            if (project.getApiCollectionPath() != null && Files.exists(Paths.get(project.getApiCollectionPath()))) {
                loadCollection(importer.importCollection(Paths.get(project.getApiCollectionPath())));
                log("Loaded saved collection: " + project.getApiCollectionPath());
            }
        } catch (Exception ex) {
            log("Could not auto-load saved collection: " + ex.getMessage());
        }
    }

    private void importCollection() {
        JFileChooser fc = new JFileChooser();
        fc.setFileFilter(new FileNameExtensionFilter("Postman collection (*.json)", "json"));
        if (fc.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        Path f = fc.getSelectedFile().toPath();
        try {
            loadCollection(importer.importCollection(f));
            project.setApiCollectionPath(f.toAbsolutePath().toString());
            projectStore.save(project);
            log("Imported collection: " + f.getFileName() + " (" + countRequests() + " request(s)).");
        } catch (Exception ex) {
            log("Import error: " + ex.getMessage());
            JOptionPane.showMessageDialog(this, "Could not import collection:\n" + ex.getMessage(),
                    "Import Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void importEnvironment() {
        JFileChooser fc = new JFileChooser();
        fc.setFileFilter(new FileNameExtensionFilter("Postman environment (*.json)", "json"));
        if (fc.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        Path f = fc.getSelectedFile().toPath();
        try {
            Map<String, String> loaded = importer.importEnvironment(f);
            envVars.clear();
            envVars.putAll(loaded);
            project.setApiEnvironmentPath(f.toAbsolutePath().toString());
            projectStore.save(project);
            updateInfo();
            log("Imported environment: " + f.getFileName() + " (" + envVars.size() + " variable(s)).");
        } catch (Exception ex) {
            log("Environment import error: " + ex.getMessage());
        }
    }

    private void loadCollection(PostmanImporter.Collection c) {
        this.collection = c;
        rootNode.removeAllChildren();
        rootNode.setUserObject(c.name);
        for (ApiItem it : c.items) {
            rootNode.add(toNode(it));
        }
        treeModel.reload();
        for (int i = 0; i < tree.getRowCount(); i++) {
            tree.expandRow(i);
        }
        colCards.show(colCardPanel, "tree");
        updateInfo();
    }

    private DefaultMutableTreeNode toNode(ApiItem item) {
        DefaultMutableTreeNode node = new DefaultMutableTreeNode(item);
        if (item.folder) {
            for (ApiItem child : item.children) {
                node.add(toNode(child));
            }
        }
        return node;
    }

    private void showRequest(ApiRequest req) {
        currentRequest = req;
        methodCombo.setSelectedItem(req.method == null ? "GET" : req.method.toUpperCase());
        urlField.setText(req.url);

        List<String[]> params = new ArrayList<>();
        int q = req.url == null ? -1 : req.url.indexOf('?');
        if (q >= 0) {
            for (String pair : req.url.substring(q + 1).split("&")) {
                int eq = pair.indexOf('=');
                if (eq >= 0) {
                    params.add(new String[]{pair.substring(0, eq), pair.substring(eq + 1)});
                } else if (!pair.isEmpty()) {
                    params.add(new String[]{pair, ""});
                }
            }
        }
        paramsTable.setRows(params);
        headersTable.setRows(req.headers);

        switch (req.authType == null ? "" : req.authType.toLowerCase()) {
            case "bearer" -> {
                authCombo.setSelectedItem("Bearer Token");
                bearerToken.setText(req.authParams.getOrDefault("token", ""));
            }
            case "basic" -> {
                authCombo.setSelectedItem("Basic Auth");
                basicUser.setText(req.authParams.getOrDefault("username", ""));
                basicPass.setText(req.authParams.getOrDefault("password", ""));
            }
            case "apikey" -> {
                authCombo.setSelectedItem("API Key");
                apiKeyName.setText(req.authParams.getOrDefault("key", ""));
                apiKeyValue.setText(req.authParams.getOrDefault("value", ""));
                apiKeyIn.setSelectedItem("query".equalsIgnoreCase(req.authParams.getOrDefault("in", "header"))
                        ? "Query Params" : "Header");
            }
            default -> authCombo.setSelectedItem("No Auth");
        }
        authCards.show(authCardPanel, authCardId((String) authCombo.getSelectedItem()));

        String mode = req.bodyMode == null ? "" : req.bodyMode;
        if (mode.isEmpty()) {
            mode = (req.body != null && !req.body.isEmpty()) ? "raw" : "none";
        }
        switch (mode) {
            case "urlencoded" -> bUrlEnc.setSelected(true);
            case "formdata" -> bForm.setSelected(true);
            case "graphql" -> bGraphql.setSelected(true);
            case "file", "binary" -> bBinary.setSelected(true);
            case "none" -> bNone.setSelected(true);
            default -> bRaw.setSelected(true);
        }
        rawLangCombo.setSelectedItem(switch (req.rawLanguage == null ? "" : req.rawLanguage.toLowerCase()) {
            case "json" -> "JSON";
            case "xml" -> "XML";
            case "html" -> "HTML";
            case "javascript" -> "JavaScript";
            default -> "Text";
        });
        rawLangCombo.setEnabled(bRaw.isSelected());
        bodyArea.setEnabled(!bNone.isSelected() && !bBinary.isSelected());
        bodyArea.setText(req.body == null ? "" : req.body);

        preScriptArea.setText(req.preRequestScript == null ? "" : req.preRequestScript);
        testScriptArea.setText(req.testScript == null ? "" : req.testScript);
        setRespStatus("Idle", TatsTheme.Tone.NEUTRAL);
        responseArea.setText("");
    }

    // ---- Send / Run ---------------------------------------------------------

    private ApiRequest currentRequestFromUi() {
        ApiRequest r = new ApiRequest();
        r.method = (String) methodCombo.getSelectedItem();

        String base = urlField.getText().trim();
        List<String[]> ps = paramsTable.enabledPairs();
        if (!ps.isEmpty()) {
            int q = base.indexOf('?');
            if (q >= 0) {
                base = base.substring(0, q);
            }
            StringBuilder qs = new StringBuilder();
            for (String[] p : ps) {
                if (qs.length() > 0) {
                    qs.append('&');
                }
                qs.append(p[0]).append('=').append(p[1]);
            }
            r.url = base + "?" + qs;
        } else {
            r.url = base;
        }

        for (String[] h : headersTable.enabledPairs()) {
            r.headers.add(h);
        }

        applyAuthFromUi(r);

        String mode = selectedBodyMode();
        r.bodyMode = mode;
        r.rawLanguage = (String) rawLangCombo.getSelectedItem();
        r.preRequestScript = preScriptArea.getText();
        r.testScript = testScriptArea.getText();
        if (!"none".equals(mode)) {
            r.body = bodyArea.getText();
            String ct = bodyContentType(mode);
            if (ct != null && r.headers.stream().noneMatch(x -> x[0].equalsIgnoreCase("content-type"))) {
                r.headers.add(new String[]{"Content-Type", ct});
            }
        }
        return r;
    }

    private void applyAuthFromUi(ApiRequest r) {
        String sel = (String) authCombo.getSelectedItem();
        if (sel == null) {
            return;
        }
        switch (sel) {
            case "Basic Auth" -> {
                r.authType = "basic";
                r.authParams.put("username", basicUser.getText());
                r.authParams.put("password", new String(basicPass.getPassword()));
            }
            case "Bearer Token", "JWT Bearer" -> {
                r.authType = "bearer";
                r.authParams.put("token", bearerToken.getText());
            }
            case "API Key" -> {
                r.authType = "apikey";
                r.authParams.put("key", apiKeyName.getText());
                r.authParams.put("value", apiKeyValue.getText());
                r.authParams.put("in", "Query Params".equals(apiKeyIn.getSelectedItem()) ? "query" : "header");
            }
            default -> r.authType = "";
        }
    }

    private String selectedBodyMode() {
        if (bNone.isSelected()) { return "none"; }
        if (bForm.isSelected()) { return "formdata"; }
        if (bUrlEnc.isSelected()) { return "urlencoded"; }
        if (bBinary.isSelected()) { return "binary"; }
        if (bGraphql.isSelected()) { return "graphql"; }
        return "raw";
    }

    private String bodyContentType(String mode) {
        if ("urlencoded".equals(mode)) { return "application/x-www-form-urlencoded"; }
        if ("graphql".equals(mode)) { return "application/json"; }
        if ("raw".equals(mode)) {
            return switch ((String) rawLangCombo.getSelectedItem()) {
                case "JSON" -> "application/json";
                case "XML" -> "application/xml";
                case "HTML" -> "text/html";
                case "JavaScript" -> "application/javascript";
                default -> "text/plain";
            };
        }
        return null;
    }

    private void sendCurrent() {
        if (urlField.getText().trim().isEmpty()) {
            log("Enter a URL first.");
            return;
        }
        ApiRequest req = currentRequestFromUi();
        Map<String, String> snapshotVars = vars();
        sendBtn.setEnabled(false);
        setRespStatus("Sending", TatsTheme.Tone.BRAND);
        respCards.show(respCardPanel, "data");
        responseTabs.setSelectedIndex(0);
        exec.submit(() -> {
            try {
                ApiExecutor.Result res = executor.send(req, snapshotVars);
                SwingUtilities.invokeLater(() -> {
                    sendBtn.setEnabled(true);
                    int bytes = res.body == null ? 0 : res.body.getBytes(StandardCharsets.UTF_8).length;
                    if (res.ok) {
                        setRespStatus("HTTP " + res.status + "  " + res.timeMs + " ms  " + bytes + " B",
                                TatsTheme.Tone.SUCCESS);
                    } else {
                        setRespStatus((res.error == null ? "Failed" : res.error) + "  " + res.timeMs + " ms",
                                TatsTheme.Tone.DANGER);
                    }
                    populateResponse(res);
                });
            } catch (Throwable t) {
                SwingUtilities.invokeLater(() -> {
                    sendBtn.setEnabled(true);
                    setRespStatus("Error: " + t.getMessage(), TatsTheme.Tone.DANGER);
                });
            }
        });
    }

    private void populateResponse(ApiExecutor.Result res) {
        lastBody = res.body == null ? "" : res.body;

        respHeadersModel.setRowCount(0);
        cookiesModel.setRowCount(0);
        int cookies = 0;
        for (String[] h : res.headers) {
            respHeadersModel.addRow(new Object[]{h[0], h[1]});
            if (h[0].equalsIgnoreCase("set-cookie")) {
                cookiesModel.addRow(parseCookie(h[1]));
                cookies++;
            }
        }
        responseTabs.setTitleAt(1, cookies > 0 ? "Cookies (" + cookies + ")" : "Cookies");
        responseTabs.setTitleAt(2, res.headers.isEmpty() ? "Headers" : "Headers (" + res.headers.size() + ")");

        String ct = headerValue(res.headers, "content-type").toLowerCase();
        String fmt = ct.contains("json") ? "JSON" : ct.contains("xml") ? "XML"
                : ct.contains("html") ? "HTML" : "Raw";
        suppressFmt = true;
        bodyFormatCombo.setSelectedItem(fmt);
        suppressFmt = false;
        renderBody();
    }

    private void renderBody() {
        responseArea.setText(formatBody(lastBody, (String) bodyFormatCombo.getSelectedItem()));
        responseArea.setCaretPosition(0);
    }

    private static String formatBody(String body, String fmt) {
        if (body == null) {
            return "";
        }
        try {
            return switch (fmt == null ? "Raw" : fmt) {
                case "JSON" -> {
                    com.google.gson.JsonElement el = com.google.gson.JsonParser.parseString(body);
                    yield new com.google.gson.GsonBuilder().setPrettyPrinting().disableHtmlEscaping()
                            .create().toJson(el);
                }
                case "Hex" -> toHex(body.getBytes(StandardCharsets.UTF_8));
                case "Base64" -> Base64.getEncoder().encodeToString(body.getBytes(StandardCharsets.UTF_8));
                default -> body;
            };
        } catch (Exception e) {
            return body;
        }
    }

    private static String toHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < bytes.length; i++) {
            sb.append(String.format("%02x ", bytes[i]));
            if ((i + 1) % 16 == 0) {
                sb.append('\n');
            }
        }
        return sb.toString();
    }

    private static Object[] parseCookie(String setCookie) {
        String[] parts = setCookie.split(";");
        String nv = parts[0].trim();
        int eq = nv.indexOf('=');
        String name = eq >= 0 ? nv.substring(0, eq) : nv;
        String value = eq >= 0 ? nv.substring(eq + 1) : "";
        String domain = "";
        String path = "";
        String expires = "";
        boolean httpOnly = false;
        boolean secure = false;
        for (int i = 1; i < parts.length; i++) {
            String a = parts[i].trim();
            String al = a.toLowerCase();
            if (al.startsWith("domain=")) { domain = a.substring(7); }
            else if (al.startsWith("path=")) { path = a.substring(5); }
            else if (al.startsWith("expires=")) { expires = a.substring(8); }
            else if (al.startsWith("max-age=")) { expires = a; }
            else if (al.equals("httponly")) { httpOnly = true; }
            else if (al.equals("secure")) { secure = true; }
        }
        return new Object[]{name, value, domain, path, expires, httpOnly, secure};
    }

    private static String headerValue(List<String[]> headers, String name) {
        for (String[] h : headers) {
            if (h[0].equalsIgnoreCase(name)) {
                return h.length > 1 ? h[1] : "";
            }
        }
        return "";
    }

    private void runCollection() {
        if (collection == null || collection.items.isEmpty()) {
            log("Import a collection first.");
            return;
        }
        runItems(collection.name, collection.items);
    }

    private void runItems(String name, List<ApiItem> items) {
        if (items == null || items.isEmpty()) {
            return;
        }
        final String startedAt = LocalDateTime.now().format(TS_HUMAN);
        final Map<String, String> snapshotVars = vars();
        setBusy(true);
        setRespStatus("Running", TatsTheme.Tone.BRAND);
        respCards.show(respCardPanel, "data");
        responseTabs.setSelectedIndex(3);
        log("=== Run '" + name + "' ===");
        exec.submit(() -> {
            try {
                SuiteReport sr = runner.run(name, items, snapshotVars, startedAt, this::log);
                lastReport = sr;
                int passed = sr.passedTestCases();
                int total = sr.totalTestCases();
                boolean allPassed = passed == total;
                SwingUtilities.invokeLater(() -> {
                    setBusy(false);
                    reportBtn.setEnabled(true);
                    setRespStatus(allPassed ? "Passed " + passed + "/" + total : "Failed " + passed + "/" + total,
                            allPassed ? TatsTheme.Tone.SUCCESS : TatsTheme.Tone.DANGER);
                    log("=== Done: " + passed + "/" + total + " passed ===");
                    promptSaveReport(passed, total);
                });
            } catch (Throwable t) {
                SwingUtilities.invokeLater(() -> {
                    setBusy(false);
                    setRespStatus("Error", TatsTheme.Tone.DANGER);
                    log("Run error: " + t.getMessage());
                });
            }
        });
    }

    private Map<String, String> vars() {
        Map<String, String> m = new LinkedHashMap<>();
        if (collection != null) {
            m.putAll(collection.variables);
        }
        m.putAll(envVars);
        return m;
    }

    // ---- Test Cases ---------------------------------------------------------

    private void saveCurrentAsTestCase() {
        if (urlField.getText().trim().isEmpty()) {
            log("Open or type a request first.");
            return;
        }
        String suggested = currentTcName != null ? currentTcName : "TC_" + LocalDateTime.now().format(TS_FILE);
        String name = JOptionPane.showInputDialog(this, "API test case name:", suggested);
        if (name == null || name.isBlank()) {
            return;
        }
        name = name.trim();
        if (tcStore.exists(name)) {
            int c = JOptionPane.showConfirmDialog(this, "Test case '" + name + "' exists. Replace it?",
                    "Confirm Save", JOptionPane.YES_NO_OPTION);
            if (c != JOptionPane.YES_OPTION) {
                return;
            }
        }
        ApiTestCase tc = new ApiTestCase();
        tc.setName(name);
        tc.setRequest(currentRequestFromUi());
        try {
            tcStore.save(tc);
            currentTcName = name;
            refreshTestCases();
            westTabs.setSelectedIndex(1);
            tcList.setSelectedValue(name, true);
            log("Saved '" + name + "'.");
        } catch (IOException ex) {
            log("Save error: " + ex.getMessage());
        }
    }

    private void openTestCase(String name) {
        if (name == null) {
            return;
        }
        try {
            ApiTestCase tc = tcStore.load(name);
            showRequest(tc.getRequest());
            currentTcName = name;
            log("Opened '" + name + "'.");
        } catch (IOException ex) {
            log("Open error: " + ex.getMessage());
        }
    }

    private void runTestCaseSelected() {
        String name = tcList.getSelectedValue();
        if (name == null) {
            name = currentTcName;
        }
        if (name == null) {
            log("Select a test case first.");
            return;
        }
        try {
            ApiTestCase tc = tcStore.load(name);
            List<ApiItem> items = new ArrayList<>();
            items.add(ApiItem.request(name, tc.getRequest()));
            runItems(name, items);
        } catch (IOException ex) {
            log("Run error: " + ex.getMessage());
        }
    }

    private void renameTestCase() {
        String name = tcList.getSelectedValue();
        if (name == null) {
            return;
        }
        String newName = JOptionPane.showInputDialog(this, "New name for '" + name + "':", name);
        if (newName == null || newName.isBlank() || newName.trim().equals(name)) {
            return;
        }
        newName = newName.trim();
        if (tcStore.exists(newName)) {
            log("'" + newName + "' already exists.");
            return;
        }
        try {
            tcStore.rename(name, newName);
            updateSuiteReferences(name, newName);
            if (name.equals(currentTcName)) {
                currentTcName = newName;
            }
            refreshTestCases();
            tcList.setSelectedValue(newName, true);
            log("Renamed '" + name + "' to '" + newName + "'.");
        } catch (IOException ex) {
            log("Rename error: " + ex.getMessage());
        }
    }

    private void deleteTestCase() {
        String name = tcList.getSelectedValue();
        if (name == null) {
            return;
        }
        int c = JOptionPane.showConfirmDialog(this, "Delete test case '" + name + "'?",
                "Confirm Delete", JOptionPane.YES_NO_OPTION);
        if (c != JOptionPane.YES_OPTION) {
            return;
        }
        try {
            tcStore.delete(name);
            if (name.equals(currentTcName)) {
                currentTcName = null;
            }
            refreshTestCases();
            log("Deleted '" + name + "'.");
        } catch (IOException ex) {
            log("Delete error: " + ex.getMessage());
        }
    }

    private void refreshTestCases() {
        try {
            allTestCases.clear();
            allTestCases.addAll(tcStore.list());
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

    // ---- Test Suites --------------------------------------------------------

    private void addSelectedTcToSuite() {
        String name = tcList.getSelectedValue();
        if (name == null) {
            return;
        }
        memberModel.addElement(name);
        westTabs.setSelectedIndex(2);
    }

    private void newSuite() {
        memberModel.clear();
        currentSuiteName = null;
        suppressSuiteEvents = true;
        suiteCombo.setSelectedItem("");
        suppressSuiteEvents = false;
    }

    private void removeMember() {
        int i = memberList.getSelectedIndex();
        if (i >= 0) {
            memberModel.remove(i);
        }
    }

    private void moveMember(int dir) {
        int i = memberList.getSelectedIndex();
        if (i < 0) { return; }
        int j = i + dir;
        if (j < 0 || j >= memberModel.size()) { return; }
        String v = memberModel.remove(i);
        memberModel.add(j, v);
        memberList.setSelectedIndex(j);
    }

    private void saveSuite() {
        if (memberModel.isEmpty()) {
            log("Add test cases first.");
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
            log("Saved suite '" + name + "'.");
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

    private void updateSuiteReferences(String oldName, String newName) {
        try {
            for (String sn : suiteStore.list()) {
                TestSuite ts = suiteStore.load(sn);
                boolean changed = false;
                List<String> names = ts.getTestCaseNames();
                for (int i = 0; i < names.size(); i++) {
                    if (names.get(i).equals(oldName)) {
                        names.set(i, newName);
                        changed = true;
                    }
                }
                if (changed) {
                    suiteStore.save(ts);
                }
            }
        } catch (IOException ex) {
            log("Update suite references error: " + ex.getMessage());
        }
        for (int i = 0; i < memberModel.size(); i++) {
            if (memberModel.get(i).equals(oldName)) {
                memberModel.set(i, newName);
            }
        }
    }

    private void runSuite() {
        String name = currentSuiteName;
        if (name == null) {
            Object sel = suiteCombo.getSelectedItem();
            name = sel == null ? null : sel.toString();
        }
        if (name == null || name.isBlank() || memberModel.isEmpty()) {
            log("Select a non-empty suite first.");
            return;
        }
        List<ApiItem> items = new ArrayList<>();
        for (int i = 0; i < memberModel.size(); i++) {
            String tcName = memberModel.get(i);
            try {
                ApiTestCase tc = tcStore.load(tcName);
                items.add(ApiItem.request(tcName, tc.getRequest()));
            } catch (IOException ex) {
                log("Skipping missing '" + tcName + "'.");
            }
        }
        if (!items.isEmpty()) {
            runItems(name, items);
        }
    }

    // ---- Reports ------------------------------------------------------------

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

    private void setBusy(boolean busy) {
        runBtn.setEnabled(!busy);
        sendBtn.setEnabled(!busy);
        importColBtn.setEnabled(!busy);
    }

    private int countRequests() {
        List<ApiItem> reqs = new ArrayList<>();
        if (collection != null) {
            ApiRunner.flatten(collection.items, reqs);
        }
        return reqs.size();
    }

    private void updateInfo() {
        String col = collection == null ? "no collection" : collection.name + " (" + countRequests() + " req)";
        infoLabel.setText(col + "  |  " + envVars.size() + " env");
    }

    private void updateTitle() {
        setTitle("TATS - " + project.getName() + " / API");
        TatsTheme.updateBreadcrumb(breadcrumb, "TATS", project.getName(), "API");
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
}
