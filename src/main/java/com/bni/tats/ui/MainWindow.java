package com.bni.tats.ui;

import com.bni.tats.model.Project;
import com.bni.tats.codegen.GroovyScriptGenerator;
import com.bni.tats.data.ExcelDataReader;
import com.bni.tats.exec.TestRunner;
import com.bni.tats.model.Browser;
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
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.TableColumnModel;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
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

/** The main application window. Test Cases · Test Suites · Recorder · Run · Reports. */
public class MainWindow extends JFrame {

    private static final DateTimeFormatter TS_FILE = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss");
    private static final DateTimeFormatter TS_HUMAN = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final Project project;
    private final Runnable onClose;
    private final StepTableModel stepModel = new StepTableModel();
    private final GroovyScriptGenerator generator = new GroovyScriptGenerator();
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

    private BrowserRecorder recorder;
    private String currentTestCaseName;
    private String currentSuiteName;
    private String dataFilePath;
    private String dataSheet;
    private SuiteReport lastReport;
    private boolean suppressSuiteEvents;

    // Recorder / run controls
    private final JTextField urlField = new JTextField("https://", 24);
    private final JButton recordBtn = new JButton("● Record");
    private final JButton stopBtn = new JButton("■ Stop");
    private final JButton genBtn = new JButton("Generate Script");
    private final JButton runBtn = new JButton("▶ Run Test Case");
    private final JButton reportBtn = new JButton("📄 Report");
    private final JButton saveBtn = new JButton("Export .groovy");
    private final JButton clearBtn = new JButton("Clear");
    private final JSpinner retrySpinner = new JSpinner(new SpinnerNumberModel(3, 1, 20, 1));
    private final JComboBox<Browser> browserCombo = new JComboBox<>(Browser.values());

    // Step editing
    private final JButton deleteBtn = new JButton("🗑 Delete");
    private final JButton upBtn = new JButton("▲ Up");
    private final JButton downBtn = new JButton("▼ Down");

    // Test cases
    private final DefaultListModel<String> tcListModel = new DefaultListModel<>();
    private final JList<String> tcList = new JList<>(tcListModel);
    private final JButton newTcBtn = new JButton("New");
    private final JButton openTcBtn = new JButton("Open");
    private final JButton saveTcBtn = new JButton("Save");
    private final JButton renameTcBtn = new JButton("Rename");
    private final JButton deleteTcBtn = new JButton("Delete");
    private final JButton addToSuiteBtn = new JButton("Add to Suite ▶");

    // Test suites
    private final JComboBox<String> suiteCombo = new JComboBox<>();
    private final JButton newSuiteBtn = new JButton("New");
    private final JButton saveSuiteBtn = new JButton("Save");
    private final JButton deleteSuiteBtn = new JButton("Delete");
    private final JButton runSuiteBtn = new JButton("▶ Run Suite");
    private final DefaultListModel<String> memberModel = new DefaultListModel<>();
    private final JList<String> memberList = new JList<>(memberModel);
    private final JButton removeMemberBtn = new JButton("Remove");
    private final JButton memberUpBtn = new JButton("▲");
    private final JButton memberDownBtn = new JButton("▼");
    private final JTabbedPane westTabs = new JTabbedPane();

    // Data file
    private final JButton attachDataBtn = new JButton("Attach Excel…");
    private final JButton sheetBtn = new JButton("Sheet…");
    private final JButton detachDataBtn = new JButton("Detach");
    private final JLabel dataLabel = new JLabel("Data: (none)");

    private final JTextArea scriptArea = new JTextArea();
    private final JTextArea logArea = new JTextArea();
    private final JTable stepTable = new JTable(stepModel);

    public MainWindow(Project project, Runnable onClose) {
        super("TATS");
        this.project = project;
        this.onClose = onClose;
        this.testCaseStore = new TestCaseStore(project);
        this.suiteStore = new TestSuiteStore(project);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setSize(1320, 840);
        setLocationRelativeTo(null);
        buildUi();
        wireActions();
        setRecordingUi(false);
        reportBtn.setEnabled(false);
        try {
            project.ensureDirs();
        } catch (IOException ex) {
            log("Could not create project folders: " + ex.getMessage());
        }
        refreshTestCases();
        refreshSuites();
        updateTitle();
        log("Project '" + project.getName() + "' (" + project.getType().label() + ") opened at " + project.getRoot());
        log("Ready. Record a test case · attach Excel data (optional) · Run (per-step report + screenshots).");
    }

    private void buildUi() {
        JPanel row1 = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
        row1.add(new JLabel("Start URL:"));
        row1.add(urlField);
        row1.add(recordBtn);
        row1.add(stopBtn);
        row1.add(genBtn);
        row1.add(new JLabel("  Retries:"));
        row1.add(retrySpinner);
        row1.add(runBtn);
        row1.add(reportBtn);
        row1.add(saveBtn);
        row1.add(clearBtn);

        JPanel row2 = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
        row2.add(new JLabel("Browser:"));
        row2.add(browserCombo);
        row2.add(new JLabel("   Data file:"));
        row2.add(attachDataBtn);
        row2.add(sheetBtn);
        row2.add(detachDataBtn);
        row2.add(dataLabel);

        JPanel north = new JPanel();
        north.setLayout(new BoxLayout(north, BoxLayout.Y_AXIS));
        north.add(row1);
        north.add(row2);

        buildWest();

        // Steps table
        stepTable.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
        stepTable.setFillsViewportHeight(true);
        stepTable.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
        TableColumnModel cm = stepTable.getColumnModel();
        cm.getColumn(0).setPreferredWidth(36);
        cm.getColumn(1).setPreferredWidth(80);
        cm.getColumn(2).setPreferredWidth(300);
        cm.getColumn(3).setPreferredWidth(150);
        cm.getColumn(4).setPreferredWidth(150);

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

        scriptArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        scriptArea.setEditable(false);
        logArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        logArea.setEditable(false);

        JPanel editBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 2));
        editBar.add(deleteBtn);
        editBar.add(upBtn);
        editBar.add(downBtn);

        JPanel stepsPanel = new JPanel(new BorderLayout());
        stepsPanel.setBorder(BorderFactory.createTitledBorder(
                "Recorded Steps — Run executes THESE; select to delete/reorder; XPath/Value/Label editable; use ${col} for data"));
        stepsPanel.add(editBar, BorderLayout.NORTH);
        stepsPanel.add(new JScrollPane(stepTable), BorderLayout.CENTER);
        stepsPanel.setPreferredSize(new Dimension(560, 400));

        JScrollPane scriptScroll = new JScrollPane(scriptArea);
        scriptScroll.setBorder(BorderFactory.createTitledBorder("Groovy Script (generated preview — for 'Export .groovy')"));

        JSplitPane mid = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, stepsPanel, scriptScroll);
        mid.setResizeWeight(0.5);

        JScrollPane logScroll = new JScrollPane(logArea);
        logScroll.setBorder(BorderFactory.createTitledBorder("Run Log"));
        logScroll.setPreferredSize(new Dimension(1320, 200));

        JSplitPane root = new JSplitPane(JSplitPane.VERTICAL_SPLIT, mid, logScroll);
        root.setResizeWeight(0.7);

        addTooltips();

        setLayout(new BorderLayout());
        add(north, BorderLayout.NORTH);
        add(westTabs, BorderLayout.WEST);
        add(root, BorderLayout.CENTER);
    }

    private void buildWest() {
        // Tab 1: Test Cases
        tcList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        tcList.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2) {
                    openTestCase(tcList.getSelectedValue());
                }
            }
        });
        JPanel tcBtns = new JPanel(new GridLayout(0, 2, 4, 4));
        tcBtns.add(newTcBtn);
        tcBtns.add(openTcBtn);
        tcBtns.add(saveTcBtn);
        tcBtns.add(renameTcBtn);
        tcBtns.add(deleteTcBtn);
        JPanel tcSouth = new JPanel(new BorderLayout(4, 4));
        tcSouth.add(tcBtns, BorderLayout.CENTER);
        tcSouth.add(addToSuiteBtn, BorderLayout.SOUTH);
        JPanel tcTab = new JPanel(new BorderLayout(4, 4));
        tcTab.add(new JScrollPane(tcList), BorderLayout.CENTER);
        tcTab.add(tcSouth, BorderLayout.SOUTH);

        // Tab 2: Test Suites. Use GridLayout rows so nothing gets clipped in the
        // narrow side panel (FlowLayout-in-BoxLayout used to hide Run Suite/Delete).
        memberList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);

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

        westTabs.addTab("Test Cases", tcTab);
        westTabs.addTab("Test Suites", suiteTab);
        westTabs.setPreferredSize(new Dimension(265, 0));
    }

    private void addTooltips() {
        recordBtn.setToolTipText("Open Chrome and capture your actions as steps");
        stopBtn.setToolTipText("Stop recording and close the browser");
        genBtn.setToolTipText("Rebuild the Groovy preview from the current steps");
        runBtn.setToolTipText("Run the CURRENTLY-OPEN test case (the steps above). To run a suite, use 'Run Suite' in the Test Suites tab.");
        reportBtn.setToolTipText("Save the last run's result as an HTML or PDF report");
        saveBtn.setToolTipText("Export the generated script to a .groovy file — this does NOT add it to Test Cases");
        clearBtn.setToolTipText("Clear all steps and the script");
        deleteBtn.setToolTipText("Delete the selected step(s)");
        upBtn.setToolTipText("Move the selected step(s) up");
        downBtn.setToolTipText("Move the selected step(s) down");

        newTcBtn.setToolTipText("Start a new, empty test case");
        openTcBtn.setToolTipText("Open the selected saved test case (or double-click it)");
        saveTcBtn.setToolTipText("Save the current recording as a test case — it then appears in this list");
        renameTcBtn.setToolTipText("Rename the selected test case (also updates any test suite that references it)");
        deleteTcBtn.setToolTipText("Delete the selected test case");
        addToSuiteBtn.setToolTipText("Add the selected test case to the suite being edited (Test Suites tab)");
        tcList.setToolTipText("Saved test cases — double-click to open");

        suiteCombo.setToolTipText("Pick a saved suite to load its test cases");
        newSuiteBtn.setToolTipText("Start a new, empty suite");
        saveSuiteBtn.setToolTipText("Save the current suite (its list of test cases)");
        deleteSuiteBtn.setToolTipText("Delete the loaded suite");
        runSuiteBtn.setToolTipText("Run every test case in this suite, one after another");
        removeMemberBtn.setToolTipText("Remove the selected test case from the suite");
        memberUpBtn.setToolTipText("Move the selected test case earlier in the run order");
        memberDownBtn.setToolTipText("Move the selected test case later in the run order");

        browserCombo.setToolTipText("Browser used for Record, Run, and the exported .groovy. "
                + "Chrome/Firefox/Edge/Safari are first-class; Opera/Prisma Access are best-effort (Chromium).");
        attachDataBtn.setToolTipText("Attach an Excel (.xlsx) file; use ${column} in step values for data-driven runs");
        sheetBtn.setToolTipText("Choose which sheet of the attached Excel file to use");
        detachDataBtn.setToolTipText("Remove the attached data file");
    }

    private void wireActions() {
        recordBtn.addActionListener(e -> startRecording());
        stopBtn.addActionListener(e -> stopRecording());
        genBtn.addActionListener(e -> generateScript());
        runBtn.addActionListener(e -> runScript());
        reportBtn.addActionListener(e -> chooseAndSaveReport());
        saveBtn.addActionListener(e -> saveGroovy());
        clearBtn.addActionListener(e -> {
            stepModel.clear();
            scriptArea.setText("");
            log("Cleared steps and script.");
        });

        deleteBtn.addActionListener(e -> deleteSelectedSteps());
        upBtn.addActionListener(e -> moveSelected(-1));
        downBtn.addActionListener(e -> moveSelected(1));
        stepModel.setOnChange(this::generateScript);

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
            updateDataLabel();
            log("Detached data file.");
        });

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                try {
                    if (recorder != null) {
                        recorder.stop();
                    }
                } catch (Exception ignored) {
                    // best effort on close
                }
                exec.shutdownNow();
                if (onClose != null) {
                    onClose.run(); // return to the launcher
                }
            }
        });
    }

    // ---- Recording ---------------------------------------------------------

    private void startRecording() {
        final String url = urlField.getText().trim();
        final Browser browser = selectedBrowser();
        setRecordingUi(true);
        log("Launching " + browser.label() + " and starting recorder...");
        exec.submit(() -> {
            try {
                recorder = new BrowserRecorder(browser, step ->
                        SwingUtilities.invokeLater(() -> stepModel.addStep(step)));
                recorder.start(url);
                log("Recording. Interact with the browser — each action is captured. Click Stop when done.");
            } catch (Throwable t) {
                log("ERROR starting recorder: " + t.getMessage());
                recorder = null;
                SwingUtilities.invokeLater(() -> setRecordingUi(false));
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
                log("Error stopping: " + t.getMessage());
            } finally {
                recorder = null;
                SwingUtilities.invokeLater(() -> {
                    setRecordingUi(false);
                    generateScript();
                    log("Stopped. " + stepModel.getRowCount() + " steps captured.");
                    promptSaveAsTestCase();
                });
            }
        });
    }

    // ---- Script generation / step editing ----------------------------------

    private void generateScript() {
        String code = generator.generate(stepModel.getSteps(), selectedBrowser());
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
            log("Select one or more steps in the table first, then Delete.");
            return;
        }
        stepModel.removeRows(rows);
        log("Deleted " + rows.length + " step(s); script regenerated.");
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
        } else {
            log("Not saved as a test case. You can do it later via 'Save' in the Test Cases tab.");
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
            log("Save test case error: " + ex.getMessage());
        }
    }

    private void openTestCase(String name) {
        if (name == null) {
            log("Select a test case in the list, then Open (or double-click it).");
            return;
        }
        try {
            TestCase tc = testCaseStore.load(name);
            stepModel.setSteps(tc.getSteps());
            currentTestCaseName = tc.getName() == null ? name : tc.getName();
            dataFilePath = tc.getDataFilePath();
            dataSheet = tc.getDataSheet();
            updateDataLabel();
            generateScript();
            updateTitle();
            log("Opened test case '" + name + "' (" + tc.getSteps().size() + " steps).");
        } catch (IOException ex) {
            log("Open test case error: " + ex.getMessage());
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
            testCaseStore.delete(name);
            if (name.equals(currentTestCaseName)) {
                currentTestCaseName = null;
                updateTitle();
            }
            refreshTestCases();
            log("Deleted test case '" + name + "'.");
        } catch (IOException ex) {
            log("Delete error: " + ex.getMessage());
        }
    }

    private void renameTestCase() {
        String name = tcList.getSelectedValue();
        if (name == null) {
            log("Select a test case in the list to rename.");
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
                int c = JOptionPane.showConfirmDialog(this, "'" + newName + "' already exists. Overwrite it?",
                        "Confirm", JOptionPane.YES_NO_OPTION);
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
                    + (updatedSuites > 0 ? " (updated " + updatedSuites + " suite reference(s))" : "") + ".");
        } catch (IOException ex) {
            log("Rename error: " + ex.getMessage());
        }
    }

    /** Replace a test case name everywhere it is referenced by saved suites (and the open one). */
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
        updateDataLabel();
        updateTitle();
        log("New test case. Record steps, then Save.");
    }

    private void refreshTestCases() {
        try {
            List<String> names = testCaseStore.list();
            tcListModel.clear();
            for (String n : names) {
                tcListModel.addElement(n);
            }
        } catch (IOException ex) {
            log("List test cases error: " + ex.getMessage());
        }
    }

    // ---- Test suites -------------------------------------------------------

    private void newSuite() {
        memberModel.clear();
        currentSuiteName = null;
        suppressSuiteEvents = true;
        suiteCombo.setSelectedItem("");
        suppressSuiteEvents = false;
        log("New suite. Switch to Test Cases tab, select a test case, and click 'Add to Suite ▶'.");
    }

    private void addSelectedTcToSuite() {
        String name = tcList.getSelectedValue();
        if (name == null) {
            log("Select a test case in the Test Cases tab first.");
            return;
        }
        memberModel.addElement(name);
        westTabs.setSelectedIndex(1);
        log("Added '" + name + "' to the suite. Click Save (Test Suites tab) to keep it.");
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
                Object chosen = JOptionPane.showInputDialog(this, "Select sheet:", "Data Sheet",
                        JOptionPane.QUESTION_MESSAGE, null, sheets.toArray(), sheets.get(0));
                if (chosen == null) {
                    return;
                }
                sheet = chosen.toString();
            }
            dataFilePath = f.toAbsolutePath().toString();
            dataSheet = sheet;
            updateDataLabel();
            ExcelDataReader.Data d = excelReader.read(f, sheet);
            log("Attached data: " + f.getFileName() + " [" + sheet + "] — columns: " + d.columns
                    + ", data rows: " + d.rows.size());
            if (!d.columns.isEmpty()) {
                log("Inject data into steps with ${column}, e.g. ${" + d.columns.get(0) + "}.");
            }
        } catch (Exception ex) {
            log("Data file error: " + ex.getMessage());
            dataFilePath = null;
            dataSheet = null;
            updateDataLabel();
        }
    }

    private void chooseSheet() {
        if (dataFilePath == null) {
            log("Attach an Excel data file first.");
            return;
        }
        try {
            List<String> sheets = excelReader.sheetNames(Paths.get(dataFilePath));
            if (sheets.isEmpty()) {
                return;
            }
            Object chosen = JOptionPane.showInputDialog(this, "Select sheet:", "Data Sheet",
                    JOptionPane.QUESTION_MESSAGE, null, sheets.toArray(),
                    dataSheet != null ? dataSheet : sheets.get(0));
            if (chosen == null) {
                return;
            }
            dataSheet = chosen.toString();
            updateDataLabel();
            ExcelDataReader.Data d = excelReader.read(Paths.get(dataFilePath), dataSheet);
            log("Sheet '" + dataSheet + "' — columns: " + d.columns + ", data rows: " + d.rows.size());
        } catch (Exception ex) {
            log("Sheet error: " + ex.getMessage());
        }
    }

    private void updateDataLabel() {
        if (dataFilePath == null) {
            dataLabel.setText("Data: (none)");
        } else {
            dataLabel.setText("Data: " + Paths.get(dataFilePath).getFileName()
                    + (dataSheet != null ? " [" + dataSheet + "]" : ""));
        }
    }

    // ---- Running -----------------------------------------------------------

    private void runScript() {
        final List<Step> steps = stepModel.getSteps();
        if (steps.isEmpty()) {
            log("No steps to run — record or open a test case first.");
            return;
        }
        final int retries = (Integer) retrySpinner.getValue();
        final Browser browser = selectedBrowser();
        final String name = currentTestCaseName == null ? "(unsaved)" : currentTestCaseName;
        final String dfPath = dataFilePath;
        final String dfSheet = dataSheet;
        final String startedAt = LocalDateTime.now().format(TS_HUMAN);
        setRunning(true);
        log("");
        log("################ RUN '" + name + "' on " + browser.label()
                + " (up to " + retries + " attempt(s)/iteration) ################");
        exec.submit(() -> {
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
        });
    }

    private void runSuite() {
        final List<String> names = new ArrayList<>();
        for (int i = 0; i < memberModel.size(); i++) {
            names.add(memberModel.get(i));
        }
        if (names.isEmpty()) {
            log("Suite is empty — add test cases in the Test Suites tab first.");
            return;
        }
        final int retries = (Integer) retrySpinner.getValue();
        final Browser browser = selectedBrowser();
        final String sName = currentSuiteName == null ? "(unsaved suite)" : currentSuiteName;
        final String startedAt = LocalDateTime.now().format(TS_HUMAN);
        setRunning(true);
        log("");
        log("################ RUN SUITE '" + sName + "' on " + browser.label()
                + " (" + names.size() + " test case(s)) ################");
        exec.submit(() -> {
            List<TestCase> tcs = new ArrayList<>();
            for (String n : names) {
                try {
                    tcs.add(testCaseStore.load(n));
                } catch (Exception ex) {
                    log("Skipped '" + n + "': " + ex.getMessage());
                }
            }
            if (tcs.isEmpty()) {
                log("No loadable test cases in the suite.");
                SwingUtilities.invokeLater(() -> setRunning(false));
                return;
            }
            Path shotDir = makeShotDir();
            SuiteReport sr = engine.runSuite(sName, tcs, browser, retries, shotDir, startedAt, this::log);
            sr.browser = browser.label();
            finishRun(sr);
        });
    }

    private void finishRun(SuiteReport sr) {
        lastReport = sr;
        int passed = sr.passedTestCases();
        int total = sr.totalTestCases();
        SwingUtilities.invokeLater(() -> {
            setRunning(false);
            reportBtn.setEnabled(true);
            log("===== DONE: " + passed + "/" + total + " test case(s) passed =====");
            promptSaveReport(passed, total);
        });
    }

    private Path makeShotDir() {
        Path dir = project.reports().resolve("screenshots").resolve("run_" + LocalDateTime.now().format(TS_FILE));
        try {
            Files.createDirectories(dir);
        } catch (IOException ignored) {
            // screenshots are best-effort
        }
        return dir;
    }

    // ---- Reports -----------------------------------------------------------

    private void promptSaveReport(int passed, int total) {
        Object[] opts = {"Save HTML", "Save PDF", "Later"};
        int ch = JOptionPane.showOptionDialog(this,
                "Run finished: " + passed + "/" + total + " test case(s) passed.\nSave report now?",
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
            log("Run a test first to generate a report.");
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
            log("No run yet — run a test first.");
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

    // ---- Misc --------------------------------------------------------------

    private void saveGroovy() {
        try {
            project.ensureDirs();
            String ts = LocalDateTime.now().format(TS_FILE);
            String base = sanitize(currentTestCaseName == null ? "recorded" : currentTestCaseName) + "_" + ts + ".groovy";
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
        recordBtn.setEnabled(!recording);
        stopBtn.setEnabled(recording);
        urlField.setEnabled(!recording);
        runBtn.setEnabled(!recording);
        runSuiteBtn.setEnabled(!recording);
        genBtn.setEnabled(!recording);
        deleteBtn.setEnabled(!recording);
        upBtn.setEnabled(!recording);
        downBtn.setEnabled(!recording);
    }

    private void setRunning(boolean running) {
        runBtn.setEnabled(!running);
        runSuiteBtn.setEnabled(!running);
        recordBtn.setEnabled(!running);
        genBtn.setEnabled(!running);
        newTcBtn.setEnabled(!running);
        openTcBtn.setEnabled(!running);
    }

    private void updateTitle() {
        setTitle("TATS — " + project.getName() + "  ·  "
                + (currentTestCaseName == null ? "(unsaved test case)" : currentTestCaseName));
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

    /** Table model backing the recorded-steps view. */
    private static class StepTableModel extends AbstractTableModel {
        private final String[] cols = {"#", "Action", "XPath", "Value", "Label"};
        private final List<Step> steps = new ArrayList<>();
        private Runnable onChange;

        void setOnChange(Runnable r) {
            this.onChange = r;
        }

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

        List<Step> getSteps() {
            return new ArrayList<>(steps);
        }

        @Override
        public int getRowCount() {
            return steps.size();
        }

        @Override
        public int getColumnCount() {
            return cols.length;
        }

        @Override
        public String getColumnName(int c) {
            return cols[c];
        }

        @Override
        public Object getValueAt(int r, int c) {
            Step s = steps.get(r);
            return switch (c) {
                case 0 -> r + 1;
                case 1 -> s.getAction();
                case 2 -> s.getXpath();
                case 3 -> s.getValue();
                case 4 -> s.getLabel();
                default -> "";
            };
        }

        @Override
        public Class<?> getColumnClass(int c) {
            return c == 0 ? Integer.class : Object.class;
        }

        @Override
        public boolean isCellEditable(int r, int c) {
            return c == 2 || c == 3 || c == 4; // XPath, Value, Label
        }

        @Override
        public void setValueAt(Object value, int r, int c) {
            Step s = steps.get(r);
            String v = value == null ? "" : value.toString();
            switch (c) {
                case 2 -> s.setXpath(v);
                case 3 -> s.setValue(v);
                case 4 -> s.setLabel(v);
                default -> {
                    return;
                }
            }
            fireTableCellUpdated(r, c);
            notifyChange();
        }
    }
}
