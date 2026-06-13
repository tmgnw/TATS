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

import javax.swing.BorderFactory;
import javax.swing.JCheckBox;
import javax.swing.DefaultComboBoxModel;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.ListSelectionModel;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingUtilities;
import javax.swing.table.AbstractTableModel;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Frame;
import java.awt.GridLayout;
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

/** Desktop (macOS) recorder window — similar to the web one, coordinate-based. */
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

    private DesktopRecorder recorder;
    private String currentTestCaseName;
    private SuiteReport lastReport;

    private final JComboBox<String> appCombo = new JComboBox<>();
    private final JButton refreshAppsBtn = new JButton("Refresh");
    private final JCheckBox captureObjBox = new JCheckBox("Capture objects", true);
    private final JButton recordBtn = new JButton("● Record");
    private final JButton stopBtn = new JButton("■ Stop");
    private final JButton genBtn = new JButton("Generate Script");
    private final JButton runBtn = new JButton("▶ Run Test Case");
    private final JButton reportBtn = new JButton("📄 Report");
    private final JButton saveBtn = new JButton("Export .groovy");
    private final JButton clearBtn = new JButton("Clear");
    private final JSpinner retrySpinner = new JSpinner(new SpinnerNumberModel(1, 1, 20, 1));

    private final JButton deleteBtn = new JButton("🗑 Delete");
    private final JButton upBtn = new JButton("▲ Up");
    private final JButton downBtn = new JButton("▼ Down");

    private final DefaultListModel<String> tcListModel = new DefaultListModel<>();
    private final JList<String> tcList = new JList<>(tcListModel);
    private final JButton newTcBtn = new JButton("New");
    private final JButton openTcBtn = new JButton("Open");
    private final JButton saveTcBtn = new JButton("Save");
    private final JButton renameTcBtn = new JButton("Rename");
    private final JButton deleteTcBtn = new JButton("Delete");

    private final JTextArea scriptArea = new JTextArea();
    private final JTextArea logArea = new JTextArea();
    private final JTable stepTable = new JTable(stepModel);

    public DesktopMainWindow(Project project, Runnable onClose) {
        super("TATS");
        this.project = project;
        this.onClose = onClose;
        this.testCaseStore = new TestCaseStore(project);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setSize(1280, 820);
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
        refreshApps();
        refreshTestCases();
        updateTitle();
        log("Desktop project '" + project.getName() + "' opened at " + project.getRoot());
        log("Pick the Target App, click Record, interact with that app, then Stop. macOS needs "
                + "Accessibility + Screen Recording permission for TATS (System Settings ▸ Privacy & Security).");
    }

    private void buildUi() {
        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 6));
        top.add(new JLabel("Target App:"));
        appCombo.setEditable(true);
        appCombo.setPreferredSize(new Dimension(220, 26));
        top.add(appCombo);
        top.add(refreshAppsBtn);
        captureObjBox.setToolTipText("Capture the macOS Accessibility object (role/title/id) under each click");
        top.add(captureObjBox);
        top.add(recordBtn);
        top.add(stopBtn);
        top.add(genBtn);
        top.add(new JLabel("  Retries:"));
        top.add(retrySpinner);
        top.add(runBtn);
        top.add(reportBtn);
        top.add(saveBtn);
        top.add(clearBtn);

        // West: Test Cases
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
        JPanel west = new JPanel(new BorderLayout(4, 4));
        west.setBorder(BorderFactory.createTitledBorder("Test Cases"));
        west.add(new JScrollPane(tcList), BorderLayout.CENTER);
        west.add(tcBtns, BorderLayout.SOUTH);
        west.setPreferredSize(new Dimension(220, 0));

        stepTable.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
        stepTable.setFillsViewportHeight(true);
        stepTable.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
        stepTable.getColumnModel().getColumn(0).setPreferredWidth(36);
        stepTable.getColumnModel().getColumn(1).setPreferredWidth(120);
        stepTable.getColumnModel().getColumn(2).setPreferredWidth(110);
        stepTable.getColumnModel().getColumn(3).setPreferredWidth(220);
        stepTable.getColumnModel().getColumn(4).setPreferredWidth(180);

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
                "Recorded Steps — Run executes THESE; select to delete/reorder; Value/Label editable"));
        stepsPanel.add(editBar, BorderLayout.NORTH);
        stepsPanel.add(new JScrollPane(stepTable), BorderLayout.CENTER);
        stepsPanel.setPreferredSize(new Dimension(560, 400));

        JScrollPane scriptScroll = new JScrollPane(scriptArea);
        scriptScroll.setBorder(BorderFactory.createTitledBorder("Groovy Script (generated preview — for 'Export .groovy')"));

        JSplitPane mid = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, stepsPanel, scriptScroll);
        mid.setResizeWeight(0.5);

        JScrollPane logScroll = new JScrollPane(logArea);
        logScroll.setBorder(BorderFactory.createTitledBorder("Run Log"));
        logScroll.setPreferredSize(new Dimension(1280, 200));

        JSplitPane root = new JSplitPane(JSplitPane.VERTICAL_SPLIT, mid, logScroll);
        root.setResizeWeight(0.7);

        setLayout(new BorderLayout());
        add(top, BorderLayout.NORTH);
        add(west, BorderLayout.WEST);
        add(root, BorderLayout.CENTER);
    }

    private void wireActions() {
        refreshAppsBtn.addActionListener(e -> refreshApps());
        recordBtn.addActionListener(e -> startRecording());
        stopBtn.addActionListener(e -> stopRecording());
        genBtn.addActionListener(e -> generateScript());
        runBtn.addActionListener(e -> runTestCase());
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

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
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

    // ---- Recording ---------------------------------------------------------

    private void startRecording() {
        final String app = targetApp();
        if (app.isEmpty()) {
            log("Pick or type a Target App first.");
            return;
        }
        setRecordingUi(true);
        log("Activating '" + app + "' and starting global recorder...");
        exec.submit(() -> {
            try {
                recorder = new DesktopRecorder(app, captureObjBox.isSelected(),
                        step -> SwingUtilities.invokeLater(() -> stepModel.addStep(step)),
                        this::log);
                recorder.start();
                if (captureObjBox.isSelected()) {
                    log("Object capture ON — only clicks INSIDE '" + app + "' are recorded (with their AX object).");
                } else {
                    log("Object capture OFF — recording all clicks as coordinates.");
                }
                log("Recording. Interact with '" + app + "'. Click Stop when done.");
            } catch (Throwable t) {
                log("ERROR starting recorder: " + t.getMessage());
                log("If this is a permission error, enable TATS in System Settings ▸ Privacy & Security ▸ Accessibility.");
                recorder = null;
                SwingUtilities.invokeLater(() -> setRecordingUi(false));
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
                    generateScript();
                    log("Stopped. " + stepModel.getRowCount() + " steps captured.");
                    promptSaveAsTestCase();
                });
            }
        });
    }

    // ---- Steps -------------------------------------------------------------

    private void generateScript() {
        scriptArea.setText(generator.generate(stepModel.getSteps()));
        scriptArea.setCaretPosition(0);
    }

    private void deleteSelectedSteps() {
        if (stepTable.isEditing()) {
            stepTable.getCellEditor().stopCellEditing();
        }
        int[] rows = stepTable.getSelectedRows();
        if (rows.length == 0) {
            log("Select step(s) to delete.");
            return;
        }
        stepModel.removeRows(rows);
        log("Deleted " + rows.length + " step(s); script regenerated.");
    }

    private void moveSelected(int dir) {
        if (stepTable.isEditing()) {
            stepTable.getCellEditor().stopCellEditing();
        }
        int[] rows = stepTable.getSelectedRows();
        if (rows.length == 0) {
            return;
        }
        int[] moved = dir < 0 ? stepModel.moveUp(rows) : stepModel.moveDown(rows);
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
        if (JOptionPane.showConfirmDialog(this, msg, "Save Test Case",
                JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE) == JOptionPane.YES_OPTION) {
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
            log("Select a test case to open (or double-click).");
            return;
        }
        try {
            TestCase tc = testCaseStore.load(name);
            stepModel.setSteps(tc.getSteps());
            currentTestCaseName = tc.getName() == null ? name : tc.getName();
            generateScript();
            updateTitle();
            log("Opened test case '" + name + "' (" + tc.getSteps().size() + " steps).");
        } catch (IOException ex) {
            log("Open error: " + ex.getMessage());
        }
    }

    private void renameTestCase() {
        String name = tcList.getSelectedValue();
        if (name == null) {
            log("Select a test case to rename.");
            return;
        }
        String newName = JOptionPane.showInputDialog(this, "New name for '" + name + "':", name);
        if (newName == null || newName.trim().isEmpty() || newName.trim().equals(name)) {
            return;
        }
        newName = newName.trim();
        try {
            if (testCaseStore.exists(newName)
                    && JOptionPane.showConfirmDialog(this, "'" + newName + "' exists. Overwrite?", "Confirm",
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
            log("Renamed '" + name + "' to '" + newName + "'.");
        } catch (IOException ex) {
            log("Rename error: " + ex.getMessage());
        }
    }

    private void deleteTestCase() {
        String name = tcList.getSelectedValue();
        if (name == null) {
            log("Select a test case to delete.");
            return;
        }
        if (JOptionPane.showConfirmDialog(this, "Delete test case '" + name + "'?", "Confirm",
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
            log("Deleted test case '" + name + "'.");
        } catch (IOException ex) {
            log("Delete error: " + ex.getMessage());
        }
    }

    private void newTestCase() {
        stepModel.clear();
        scriptArea.setText("");
        currentTestCaseName = null;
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
            log("List error: " + ex.getMessage());
        }
    }

    // ---- Running & reports -------------------------------------------------

    private void runTestCase() {
        final List<Step> steps = stepModel.getSteps();
        if (steps.isEmpty()) {
            log("No steps to run — record or open a test case first.");
            return;
        }
        final int retries = (Integer) retrySpinner.getValue();
        final String name = currentTestCaseName == null ? "(unsaved)" : currentTestCaseName;
        final String startedAt = LocalDateTime.now().format(TS_HUMAN);
        setRunning(true);
        log("");
        log("################ RUN '" + name + "' (desktop) ################");
        // Minimize TATS so its window doesn't cover the target app — otherwise the
        // per-step screenshots (full-screen) would show TATS instead of the app.
        setExtendedState(Frame.ICONIFIED);
        exec.submit(() -> {
            try {
                Thread.sleep(450); // let the window actually minimize before the first screenshot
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
                SwingUtilities.invokeLater(() -> {
                    restoreWindow();
                    setRunning(false);
                    reportBtn.setEnabled(true);
                    log("===== DONE: " + sr.passedTestCases() + "/" + sr.totalTestCases() + " test case(s) passed =====");
                    promptSaveReport(sr.passedTestCases(), sr.totalTestCases());
                });
            } catch (Throwable t) {
                SwingUtilities.invokeLater(() -> {
                    restoreWindow();
                    setRunning(false);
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
        recordBtn.setEnabled(!recording);
        stopBtn.setEnabled(recording);
        appCombo.setEnabled(!recording);
        refreshAppsBtn.setEnabled(!recording);
        captureObjBox.setEnabled(!recording);
        runBtn.setEnabled(!recording);
        genBtn.setEnabled(!recording);
        deleteBtn.setEnabled(!recording);
        upBtn.setEnabled(!recording);
        downBtn.setEnabled(!recording);
    }

    private void setRunning(boolean running) {
        runBtn.setEnabled(!running);
        recordBtn.setEnabled(!running);
        genBtn.setEnabled(!running);
    }

    private void updateTitle() {
        setTitle("TATS — " + project.getName() + " (Desktop)  ·  "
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

    /** Steps table: #, Action, Target (coords/app/key), Value, Label. Value/Label editable. */
    private static class StepTableModel extends AbstractTableModel {
        private final String[] cols = {"#", "Action", "Target", "Value", "Label"};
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

        void setSteps(List<Step> ns) {
            steps.clear();
            if (ns != null) {
                steps.addAll(ns);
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
            int[] s = rows.clone();
            Arrays.sort(s);
            for (int i = s.length - 1; i >= 0; i--) {
                if (s[i] >= 0 && s[i] < steps.size()) {
                    steps.remove(s[i]);
                }
            }
            fireTableDataChanged();
            notifyChange();
        }

        int[] moveUp(int[] rows) {
            int[] s = rows.clone();
            Arrays.sort(s);
            if (s.length == 0 || s[0] == 0) {
                return s;
            }
            for (int r : s) {
                Collections.swap(steps, r, r - 1);
            }
            int[] m = new int[s.length];
            for (int i = 0; i < s.length; i++) {
                m[i] = s[i] - 1;
            }
            fireTableDataChanged();
            notifyChange();
            return m;
        }

        int[] moveDown(int[] rows) {
            int[] s = rows.clone();
            Arrays.sort(s);
            if (s.length == 0 || s[s.length - 1] == steps.size() - 1) {
                return s;
            }
            for (int i = s.length - 1; i >= 0; i--) {
                Collections.swap(steps, s[i], s[i] + 1);
            }
            int[] m = new int[s.length];
            for (int i = 0; i < s.length; i++) {
                m[i] = s[i] + 1;
            }
            fireTableDataChanged();
            notifyChange();
            return m;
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
                case 2 -> target(s);
                case 3 -> s.getValue();
                case 4 -> s.getLabel();
                default -> "";
            };
        }

        private String target(Step s) {
            return switch (s.getAction()) {
                case D_CLICK, D_DOUBLE_CLICK, D_RIGHT_CLICK -> {
                    if (!s.getAxId().isEmpty()) {
                        yield "#" + s.getAxId();
                    }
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

        @Override
        public Class<?> getColumnClass(int c) {
            return c == 0 ? Integer.class : Object.class;
        }

        @Override
        public boolean isCellEditable(int r, int c) {
            return c == 3 || c == 4; // Value, Label
        }

        @Override
        public void setValueAt(Object v, int r, int c) {
            Step s = steps.get(r);
            String val = v == null ? "" : v.toString();
            if (c == 3) {
                s.setValue(val);
            } else if (c == 4) {
                s.setLabel(val);
            } else {
                return;
            }
            fireTableCellUpdated(r, c);
            notifyChange();
        }
    }
}
