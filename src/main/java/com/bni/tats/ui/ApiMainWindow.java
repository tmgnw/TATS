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

import javax.swing.BorderFactory;
import javax.swing.ButtonGroup;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.JTree;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeModel;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.ArrayList;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** API testing window styled like Postman: import a collection, send/run, get a report. */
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
    private SuiteReport lastReport;

    private final JButton importColBtn = new JButton("Import Collection…");
    private final JButton importEnvBtn = new JButton("Import Environment…");
    private final JButton runBtn = new JButton("▶ Run Collection");
    private final JButton reportBtn = new JButton("📄 Report");
    private final JLabel infoLabel = new JLabel("No collection loaded");

    private final DefaultMutableTreeNode rootNode = new DefaultMutableTreeNode("Collection");
    private final DefaultTreeModel treeModel = new DefaultTreeModel(rootNode);
    private final JTree tree = new JTree(treeModel);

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
    private final JTextField basicPass = new JTextField();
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
    private final JLabel statusLabel = new JLabel(" ");
    private final JTextArea responseArea = new JTextArea();
    private final JTabbedPane responseTabs = new JTabbedPane();
    private final JComboBox<String> bodyFormatCombo = new JComboBox<>(
            new String[]{"JSON", "XML", "HTML", "JavaScript", "YAML", "Markdown", "Raw", "Hex", "Base64"});
    private final javax.swing.table.DefaultTableModel cookiesModel = new javax.swing.table.DefaultTableModel(
            new Object[]{"Name", "Value", "Domain", "Path", "Expires", "HttpOnly", "Secure"}, 0);
    private final javax.swing.JTable cookiesTable = new javax.swing.JTable(cookiesModel);
    private final javax.swing.table.DefaultTableModel respHeadersModel = new javax.swing.table.DefaultTableModel(
            new Object[]{"Key", "Value"}, 0);
    private final javax.swing.JTable respHeadersTable = new javax.swing.JTable(respHeadersModel);
    private String lastBody = "";
    private boolean suppressFmt;
    private final JTextArea logArea = new JTextArea();

    private ApiRequest currentRequest;

    // ---- Test Cases / Test Suites side panel --------------------------------
    private final ApiTestCaseStore tcStore;
    private final TestSuiteStore suiteStore;
    private final JTabbedPane westTabs = new JTabbedPane();
    private final DefaultListModel<String> tcListModel = new DefaultListModel<>();
    private final JList<String> tcList = new JList<>(tcListModel);
    private final JComboBox<String> suiteCombo = new JComboBox<>();
    private final DefaultListModel<String> memberModel = new DefaultListModel<>();
    private final JList<String> memberList = new JList<>(memberModel);
    private String currentTcName;
    private String currentSuiteName;
    private boolean suppressSuiteEvents;

    public ApiMainWindow(Project project, Runnable onClose) {
        super("TATS");
        this.project = project;
        this.onClose = onClose;
        this.tcStore = new ApiTestCaseStore(project);
        this.suiteStore = new TestSuiteStore(project);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setSize(1300, 840);
        setLocationRelativeTo(null);
        buildUi();
        wireActions();
        try {
            project.ensureDirs();
        } catch (IOException ex) {
            log("Could not create project folders: " + ex.getMessage());
        }
        updateTitle();
        autoLoadFromProject();
        refreshTestCases();
        refreshSuites();
        log("API project '" + project.getName() + "'. Import a Postman collection, then Send a request or Run "
                + "Collection. (Postman test scripts are shown but not executed; pass = HTTP 2xx.)");
    }

    private void buildUi() {
        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 6));
        top.add(importColBtn);
        top.add(importEnvBtn);
        top.add(runBtn);
        top.add(reportBtn);
        top.add(infoLabel);

        JPanel urlRow = new JPanel(new BorderLayout(6, 0));
        methodCombo.setPreferredSize(new Dimension(110, 28));
        urlRow.add(methodCombo, BorderLayout.WEST);
        urlRow.add(urlField, BorderLayout.CENTER);
        urlRow.add(sendBtn, BorderLayout.EAST);

        JTabbedPane reqTabs = new JTabbedPane();
        reqTabs.addTab("Params", wrapTitled(paramsTable, "Query Params"));
        reqTabs.addTab("Authorization", buildAuthTab());
        reqTabs.addTab("Headers", wrapTitled(headersTable, "Headers"));
        reqTabs.addTab("Body", buildBodyTab());
        reqTabs.addTab("Scripts", readOnly(preScriptArea, "Pre-request script (shown, not executed)"));
        reqTabs.addTab("Tests", readOnly(testScriptArea, "Test script (shown, not executed)"));
        reqTabs.addTab("Settings", readOnly(settingsArea, null));
        reqTabs.setSelectedIndex(0);
        settingsArea.setText("Pass/fail is based on HTTP 2xx.\n"
                + "Authorization (Basic / Bearer / API Key) is applied automatically.\n"
                + "Postman scripts (pre-request/test) are shown but not executed yet.");

        JPanel reqPanel = new JPanel(new BorderLayout(0, 6));
        reqPanel.setBorder(BorderFactory.createTitledBorder("Request"));
        reqPanel.add(urlRow, BorderLayout.NORTH);
        reqPanel.add(reqTabs, BorderLayout.CENTER);

        responseArea.setEditable(false);
        responseArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        JPanel fmtRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 2));
        bodyFormatCombo.setPreferredSize(new Dimension(130, 26));
        fmtRow.add(new JLabel("Format:"));
        fmtRow.add(bodyFormatCombo);
        bodyFormatCombo.addActionListener(e -> {
            if (!suppressFmt) {
                renderBody();
            }
        });
        JPanel bodyTab = new JPanel(new BorderLayout(0, 4));
        bodyTab.add(fmtRow, BorderLayout.NORTH);
        bodyTab.add(new JScrollPane(responseArea), BorderLayout.CENTER);
        responseTabs.addTab("Body", bodyTab);
        responseTabs.addTab("Cookies", new JScrollPane(cookiesTable));
        responseTabs.addTab("Headers", new JScrollPane(respHeadersTable));

        JPanel respPanel = new JPanel(new BorderLayout(0, 4));
        respPanel.setBorder(BorderFactory.createTitledBorder("Response"));
        respPanel.add(statusLabel, BorderLayout.NORTH);
        respPanel.add(responseTabs, BorderLayout.CENTER);

        JSplitPane center = new JSplitPane(JSplitPane.VERTICAL_SPLIT, reqPanel, respPanel);
        center.setResizeWeight(0.55);

        logArea.setEditable(false);
        logArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        JScrollPane logScroll = new JScrollPane(logArea);
        logScroll.setBorder(BorderFactory.createTitledBorder("Run Log"));
        logScroll.setPreferredSize(new Dimension(1300, 130));

        setLayout(new BorderLayout());
        add(top, BorderLayout.NORTH);
        add(buildWest(), BorderLayout.WEST);
        add(center, BorderLayout.CENTER);
        add(logScroll, BorderLayout.SOUTH);
    }

    /** West side: three tabs — Collection (the imported tree), Test Cases, Test Suites. */
    private JTabbedPane buildWest() {
        // Tab 1: Collection tree + "Save Request as Test Case".
        JScrollPane treeScroll = new JScrollPane(tree);
        JButton saveAsTcBtn = new JButton("Save Request as Test Case");
        saveAsTcBtn.setToolTipText("Save the request currently open in the editor as a reusable API test case");
        saveAsTcBtn.addActionListener(e -> saveCurrentAsTestCase());
        JPanel colTab = new JPanel(new BorderLayout(4, 4));
        colTab.add(treeScroll, BorderLayout.CENTER);
        colTab.add(saveAsTcBtn, BorderLayout.SOUTH);

        // Tab 2: Test Cases.
        tcList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        tcList.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2) {
                    openTestCase(tcList.getSelectedValue());
                }
            }
        });
        JButton openTcBtn = new JButton("Open");
        JButton runTcBtn = new JButton("▶ Run");
        JButton renameTcBtn = new JButton("Rename");
        JButton deleteTcBtn = new JButton("Delete");
        JButton addToSuiteBtn = new JButton("Add to Suite ▶");
        openTcBtn.addActionListener(e -> openTestCase(tcList.getSelectedValue()));
        runTcBtn.addActionListener(e -> runTestCaseSelected());
        renameTcBtn.addActionListener(e -> renameTestCase());
        deleteTcBtn.addActionListener(e -> deleteTestCase());
        addToSuiteBtn.addActionListener(e -> addSelectedTcToSuite());
        JPanel tcBtns = new JPanel(new GridLayout(0, 2, 4, 4));
        tcBtns.add(openTcBtn);
        tcBtns.add(runTcBtn);
        tcBtns.add(renameTcBtn);
        tcBtns.add(deleteTcBtn);
        JPanel tcSouth = new JPanel(new BorderLayout(4, 4));
        tcSouth.add(tcBtns, BorderLayout.CENTER);
        tcSouth.add(addToSuiteBtn, BorderLayout.SOUTH);
        JPanel tcTab = new JPanel(new BorderLayout(4, 4));
        tcTab.add(new JScrollPane(tcList), BorderLayout.CENTER);
        tcTab.add(tcSouth, BorderLayout.SOUTH);

        // Tab 3: Test Suites. GridLayout rows so nothing clips in the narrow panel.
        memberList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        JButton newSuiteBtn = new JButton("New");
        JButton saveSuiteBtn = new JButton("Save");
        JButton deleteSuiteBtn = new JButton("Delete");
        JButton runSuiteBtn = new JButton("▶ Run Suite");
        JButton removeMemberBtn = new JButton("Remove");
        JButton memberUpBtn = new JButton("▲");
        JButton memberDownBtn = new JButton("▼");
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

        JPanel suiteSel = new JPanel(new BorderLayout(4, 4));
        suiteSel.add(new JLabel("Suite:"), BorderLayout.WEST);
        suiteSel.add(suiteCombo, BorderLayout.CENTER);
        JPanel suiteBtns = new JPanel(new GridLayout(1, 3, 4, 4));
        suiteBtns.add(newSuiteBtn);
        suiteBtns.add(saveSuiteBtn);
        suiteBtns.add(deleteSuiteBtn);
        JPanel suiteNorth = new JPanel(new GridLayout(0, 1, 4, 4));
        suiteNorth.add(suiteSel);
        suiteNorth.add(suiteBtns);
        suiteNorth.add(runSuiteBtn); // full-width, prominent
        JPanel sCenter = new JPanel(new BorderLayout());
        sCenter.setBorder(BorderFactory.createTitledBorder("Test cases in this suite (top to bottom = run order)"));
        sCenter.add(new JScrollPane(memberList), BorderLayout.CENTER);
        JPanel sSouth = new JPanel(new GridLayout(1, 3, 4, 4));
        sSouth.add(removeMemberBtn);
        sSouth.add(memberUpBtn);
        sSouth.add(memberDownBtn);
        JPanel suiteTab = new JPanel(new BorderLayout(4, 4));
        suiteTab.add(suiteNorth, BorderLayout.NORTH);
        suiteTab.add(sCenter, BorderLayout.CENTER);
        suiteTab.add(sSouth, BorderLayout.SOUTH);

        westTabs.addTab("Collection", colTab);
        westTabs.addTab("Test Cases", tcTab);
        westTabs.addTab("Test Suites", suiteTab);
        westTabs.setPreferredSize(new Dimension(285, 0));
        return westTabs;
    }

    private JPanel wrapTitled(JPanel inner, String title) {
        JPanel p = new JPanel(new BorderLayout());
        p.setBorder(BorderFactory.createTitledBorder(title));
        p.add(inner, BorderLayout.CENTER);
        return p;
    }

    private JScrollPane readOnly(JTextArea area, String tip) {
        area.setEditable(false);
        area.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        if (tip != null) {
            area.setToolTipText(tip);
        }
        return new JScrollPane(area);
    }

    private JPanel buildAuthTab() {
        JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 6));
        row.add(new JLabel("Auth Type:"));
        authCombo.setPreferredSize(new Dimension(220, 28));
        row.add(authCombo);

        authCardPanel.add(new JLabel("  This request does not use authorization."), "none");
        authCardPanel.add(fields(new String[]{"Token"}, bearerToken), "bearer");
        authCardPanel.add(fields(new String[]{"Username", "Password"}, basicUser, basicPass), "basic");
        JPanel apikey = new JPanel(new GridLayout(0, 2, 6, 6));
        apikey.add(new JLabel("Key")); apikey.add(apiKeyName);
        apikey.add(new JLabel("Value")); apikey.add(apiKeyValue);
        apikey.add(new JLabel("Add to")); apikey.add(apiKeyIn);
        authCardPanel.add(apikey, "apikey");
        authCardPanel.add(new JLabel("  This auth type isn't applied by TATS yet (shown for reference)."), "other");

        JPanel p = new JPanel(new BorderLayout());
        p.add(row, BorderLayout.NORTH);
        p.add(authCardPanel, BorderLayout.CENTER);
        authCombo.addActionListener(e -> authCards.show(authCardPanel, authCardId((String) authCombo.getSelectedItem())));
        return p;
    }

    private JPanel fields(String[] labels, JTextField... fs) {
        JPanel p = new JPanel(new GridLayout(0, 2, 6, 6));
        for (int i = 0; i < labels.length; i++) {
            p.add(new JLabel(labels[i]));
            p.add(fs[i]);
        }
        JPanel wrap = new JPanel(new BorderLayout());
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
        JPanel modes = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
        ButtonGroup g = new ButtonGroup();
        for (JRadioButton rb : new JRadioButton[]{bNone, bForm, bUrlEnc, bRaw, bBinary, bGraphql}) {
            g.add(rb);
            modes.add(rb);
        }
        rawLangCombo.setPreferredSize(new Dimension(120, 26));
        modes.add(rawLangCombo);
        Runnable sync = () -> {
            rawLangCombo.setEnabled(bRaw.isSelected());
            bodyArea.setEnabled(!bNone.isSelected() && !bBinary.isSelected());
        };
        for (JRadioButton rb : new JRadioButton[]{bNone, bForm, bUrlEnc, bRaw, bBinary, bGraphql}) {
            rb.addActionListener(e -> sync.run());
        }
        bodyArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        JPanel p = new JPanel(new BorderLayout(0, 4));
        p.add(modes, BorderLayout.NORTH);
        p.add(new JScrollPane(bodyArea), BorderLayout.CENTER);
        sync.run();
        return p;
    }

    private void wireActions() {
        importColBtn.addActionListener(e -> importCollection());
        importEnvBtn.addActionListener(e -> importEnvironment());
        runBtn.addActionListener(e -> runCollection());
        reportBtn.addActionListener(e -> chooseAndSaveReport());
        sendBtn.addActionListener(e -> sendCurrent());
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
                exec.shutdownNow();
                if (onClose != null) {
                    onClose.run();
                }
            }
        });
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
                    "Error", JOptionPane.ERROR_MESSAGE);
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
            envVars.clear();
            envVars.putAll(importer.importEnvironment(f));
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

        // Params from the URL query
        java.util.List<String[]> params = new java.util.ArrayList<>();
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

        // Authorization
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

        // Body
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
        statusLabel.setText(" ");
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
                r.authParams.put("password", basicPass.getText());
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
            default -> r.authType = ""; // No Auth / unsupported
        }
    }

    private String selectedBodyMode() {
        if (bNone.isSelected()) {
            return "none";
        }
        if (bForm.isSelected()) {
            return "formdata";
        }
        if (bUrlEnc.isSelected()) {
            return "urlencoded";
        }
        if (bBinary.isSelected()) {
            return "binary";
        }
        if (bGraphql.isSelected()) {
            return "graphql";
        }
        return "raw";
    }

    private String bodyContentType(String mode) {
        if ("urlencoded".equals(mode)) {
            return "application/x-www-form-urlencoded";
        }
        if ("graphql".equals(mode)) {
            return "application/json";
        }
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
            log("Select a request (or type a URL) first.");
            return;
        }
        ApiRequest req = currentRequestFromUi();
        sendBtn.setEnabled(false);
        statusLabel.setText("Sending…");
        statusLabel.setForeground(Color.GRAY);
        exec.submit(() -> {
            ApiExecutor.Result res = executor.send(req, vars());
            SwingUtilities.invokeLater(() -> {
                sendBtn.setEnabled(true);
                int bytes = res.body == null ? 0 : res.body.getBytes().length;
                if (res.ok) {
                    statusLabel.setForeground(new Color(0x2e, 0x7d, 0x32));
                    statusLabel.setText("  " + res.status + " · " + res.timeMs + " ms · " + bytes + " B");
                } else {
                    statusLabel.setForeground(new Color(0xc6, 0x28, 0x28));
                    statusLabel.setText("  " + (res.error == null ? "FAILED" : res.error) + " · " + res.timeMs + " ms");
                }
                populateResponse(res);
            });
        });
    }

    /** Fill the Body / Cookies / Headers response tabs (Postman-style). */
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
            switch (fmt == null ? "Raw" : fmt) {
                case "JSON" -> {
                    com.google.gson.JsonElement el = com.google.gson.JsonParser.parseString(body);
                    return new com.google.gson.GsonBuilder().setPrettyPrinting().disableHtmlEscaping()
                            .create().toJson(el);
                }
                case "Hex" -> {
                    return toHex(body.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                }
                case "Base64" -> {
                    return java.util.Base64.getEncoder()
                            .encodeToString(body.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                }
                default -> {
                    return body; // XML / HTML / JavaScript / YAML / Markdown / Raw -> as-is
                }
            }
        } catch (Exception e) {
            return body; // not valid JSON etc. -> show raw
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
            if (al.startsWith("domain=")) {
                domain = a.substring(7);
            } else if (al.startsWith("path=")) {
                path = a.substring(5);
            } else if (al.startsWith("expires=")) {
                expires = a.substring(8);
            } else if (al.startsWith("max-age=")) {
                expires = a;
            } else if (al.equals("httponly")) {
                httpOnly = true;
            } else if (al.equals("secure")) {
                secure = true;
            }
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

    /** Run an arbitrary list of API items (whole collection, one test case, or a suite) → report. */
    private void runItems(String name, List<ApiItem> items) {
        if (items == null || items.isEmpty()) {
            log("Nothing to run.");
            return;
        }
        final String startedAt = LocalDateTime.now().format(TS_HUMAN);
        setBusy(true);
        log("");
        log("################ RUN '" + name + "' ################");
        exec.submit(() -> {
            SuiteReport sr = runner.run(name, items, vars(), startedAt, this::log);
            lastReport = sr;
            SwingUtilities.invokeLater(() -> {
                setBusy(false);
                reportBtn.setEnabled(true);
                int passed = sr.passedTestCases();
                int total = sr.totalTestCases();
                log("===== DONE: " + passed + "/" + total + " request(s) passed (HTTP 2xx) =====");
                promptSaveReport(passed, total);
            });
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
            log("Open or type a request first, then save it as a test case.");
            return;
        }
        String suggested = currentTcName != null ? currentTcName : "TC_" + LocalDateTime.now().format(TS_FILE);
        String name = JOptionPane.showInputDialog(this, "API test case name:", suggested);
        if (name == null || name.isBlank()) {
            return;
        }
        name = name.trim();
        if (tcStore.exists(name)) {
            int c = JOptionPane.showConfirmDialog(this, "Test case '" + name + "' exists. Overwrite?",
                    "Confirm", JOptionPane.YES_NO_OPTION);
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
            log("Saved API test case '" + name + "'.");
        } catch (IOException ex) {
            log("Save test case error: " + ex.getMessage());
        }
    }

    private void openTestCase(String name) {
        if (name == null) {
            log("Select a test case to open.");
            return;
        }
        try {
            ApiTestCase tc = tcStore.load(name);
            showRequest(tc.getRequest());
            currentTcName = name;
            log("Opened API test case '" + name + "'.");
        } catch (IOException ex) {
            log("Open test case error: " + ex.getMessage());
        }
    }

    private void runTestCaseSelected() {
        String name = tcList.getSelectedValue();
        if (name == null) {
            name = currentTcName;
        }
        if (name == null) {
            log("Select a test case in the Test Cases tab first.");
            return;
        }
        try {
            ApiTestCase tc = tcStore.load(name);
            List<ApiItem> items = new ArrayList<>();
            items.add(ApiItem.request(name, tc.getRequest()));
            runItems(name, items);
        } catch (IOException ex) {
            log("Run test case error: " + ex.getMessage());
        }
    }

    private void renameTestCase() {
        String name = tcList.getSelectedValue();
        if (name == null) {
            log("Select a test case to rename.");
            return;
        }
        String newName = JOptionPane.showInputDialog(this, "New name for '" + name + "':", name);
        if (newName == null || newName.isBlank() || newName.trim().equals(name)) {
            return;
        }
        newName = newName.trim();
        if (tcStore.exists(newName)) {
            log("A test case named '" + newName + "' already exists.");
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
            log("Renamed test case '" + name + "' → '" + newName + "'.");
        } catch (IOException ex) {
            log("Rename test case error: " + ex.getMessage());
        }
    }

    private void deleteTestCase() {
        String name = tcList.getSelectedValue();
        if (name == null) {
            log("Select a test case to delete.");
            return;
        }
        int c = JOptionPane.showConfirmDialog(this, "Delete test case '" + name + "'?",
                "Confirm", JOptionPane.YES_NO_OPTION);
        if (c != JOptionPane.YES_OPTION) {
            return;
        }
        try {
            tcStore.delete(name);
            if (name.equals(currentTcName)) {
                currentTcName = null;
            }
            refreshTestCases();
            log("Deleted test case '" + name + "'.");
        } catch (IOException ex) {
            log("Delete test case error: " + ex.getMessage());
        }
    }

    private void refreshTestCases() {
        try {
            List<String> names = tcStore.list();
            tcListModel.clear();
            for (String n : names) {
                tcListModel.addElement(n);
            }
        } catch (IOException ex) {
            log("List test cases error: " + ex.getMessage());
        }
    }

    // ---- Test Suites --------------------------------------------------------

    private void addSelectedTcToSuite() {
        String name = tcList.getSelectedValue();
        if (name == null) {
            log("Select a test case in the Test Cases tab first.");
            return;
        }
        memberModel.addElement(name);
        westTabs.setSelectedIndex(2);
        log("Added '" + name + "' to the suite. Click Save (Test Suites tab) to keep it.");
    }

    private void newSuite() {
        memberModel.clear();
        currentSuiteName = null;
        suppressSuiteEvents = true;
        suiteCombo.setSelectedItem("");
        suppressSuiteEvents = false;
        log("New suite. Go to Test Cases, select a test case, and click 'Add to Suite ▶'.");
    }

    private void removeMember() {
        int i = memberList.getSelectedIndex();
        if (i < 0) {
            log("Select a test case in the suite to remove.");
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
            log("Suite is empty — add test cases first.");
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
            log("Saved suite '" + name + "' (" + names.size() + " test case(s)).");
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
            log("Open/select a suite to delete.");
            return;
        }
        int c = JOptionPane.showConfirmDialog(this, "Delete suite '" + name + "'?",
                "Confirm", JOptionPane.YES_NO_OPTION);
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
            log("Opened suite '" + name + "' (" + memberModel.size() + " test case(s)).");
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

    /** When a test case is renamed, keep saved suites and the in-memory member list pointing at it. */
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
        if (name == null || name.isBlank()) {
            log("Select or open a suite first.");
            return;
        }
        if (memberModel.isEmpty()) {
            log("Suite is empty — add test cases in the Test Suites tab first.");
            return;
        }
        List<ApiItem> items = new ArrayList<>();
        List<String> missing = new ArrayList<>();
        for (int i = 0; i < memberModel.size(); i++) {
            String tcName = memberModel.get(i);
            try {
                ApiTestCase tc = tcStore.load(tcName);
                items.add(ApiItem.request(tcName, tc.getRequest()));
            } catch (IOException ex) {
                missing.add(tcName);
            }
        }
        if (!missing.isEmpty()) {
            log("Skipping missing test case(s): " + String.join(", ", missing));
        }
        if (items.isEmpty()) {
            log("No runnable test cases in this suite.");
            return;
        }
        runItems(name, items);
    }

    // ---- Reports ------------------------------------------------------------

    private void promptSaveReport(int passed, int total) {
        Object[] opts = {"Save HTML", "Save PDF", "Later"};
        int ch = JOptionPane.showOptionDialog(this, "Run finished: " + passed + "/" + total + " passed.\nSave report now?",
                "Run Complete", JOptionPane.DEFAULT_OPTION,
                passed == total ? JOptionPane.INFORMATION_MESSAGE : JOptionPane.WARNING_MESSAGE, null, opts, opts[0]);
        if (ch == 0) {
            saveReport("html");
        } else if (ch == 1) {
            saveReport("pdf");
        }
    }

    private void chooseAndSaveReport() {
        if (lastReport == null) {
            log("Run the collection first to generate a report.");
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

    // ---- Misc ---------------------------------------------------------------

    private void setBusy(boolean busy) {
        runBtn.setEnabled(!busy);
        sendBtn.setEnabled(!busy);
        importColBtn.setEnabled(!busy);
    }

    private int countRequests() {
        java.util.List<ApiItem> reqs = new java.util.ArrayList<>();
        if (collection != null) {
            ApiRunner.flatten(collection.items, reqs);
        }
        return reqs.size();
    }

    private void updateInfo() {
        String col = collection == null ? "no collection" : collection.name + " (" + countRequests() + " req)";
        infoLabel.setText("   " + col + " · env vars: " + envVars.size());
    }

    private void updateTitle() {
        setTitle("TATS — " + project.getName() + " (API)");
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
