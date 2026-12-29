package com.bni.tats.ui;

import com.bni.tats.model.Project;
import com.bni.tats.model.ProjectType;
import com.bni.tats.persistence.ProjectStore;
import com.bni.tats.persistence.RecentProjects;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.SwingConstants;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;

/** Start screen (à la Katalon / Xcode): create, open, or pick a recent project. */
public class LauncherWindow extends JFrame {

    private final ProjectStore projectStore = new ProjectStore();
    private final RecentProjects recent = new RecentProjects();
    private final DefaultListModel<String> recentModel = new DefaultListModel<>();
    private final JList<String> recentList = new JList<>(recentModel);

    public LauncherWindow() {
        super("TATS");
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setSize(760, 460);
        setLocationRelativeTo(null);
        buildUi();
        refreshRecent();
    }

    private void buildUi() {
        // Left: brand + actions
        JPanel left = new JPanel();
        left.setLayout(new BoxLayout(left, BoxLayout.Y_AXIS));
        left.setBorder(BorderFactory.createEmptyBorder(40, 36, 40, 24));

        JLabel brand = new JLabel("TATS");
        brand.setFont(new Font("SansSerif", Font.BOLD, 40));
        brand.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel sub = new JLabel("Thomas Automation Tools System");
        sub.setFont(new Font("SansSerif", Font.PLAIN, 13));
        sub.setForeground(new java.awt.Color(0x77, 0x77, 0x77));
        sub.setAlignmentX(Component.LEFT_ALIGNMENT);

        JButton createBtn = new JButton("Create New Project");
        JButton openBtn = new JButton("Open Existing Project");
        for (JButton b : new JButton[]{createBtn, openBtn}) {
            b.setFont(new Font("SansSerif", Font.PLAIN, 14));
            b.setAlignmentX(Component.LEFT_ALIGNMENT);
            b.setMaximumSize(new Dimension(320, 44));
            b.setPreferredSize(new Dimension(320, 44));
            b.setHorizontalAlignment(SwingConstants.LEFT);
        }
        createBtn.addActionListener(e -> createNew());
        openBtn.addActionListener(e -> openExisting());

        left.add(brand);
        left.add(sub);
        left.add(Box.createVerticalStrut(36));
        left.add(createBtn);
        left.add(Box.createVerticalStrut(10));
        left.add(openBtn);
        left.add(Box.createVerticalGlue());

        // Right: recent projects
        recentList.setCellRenderer(new RecentRenderer());
        recentList.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2 && recentList.getSelectedValue() != null) {
                    openProjectDir(Paths.get(recentList.getSelectedValue()));
                }
            }
        });
        JPanel right = new JPanel(new BorderLayout(0, 6));
        right.setBorder(BorderFactory.createEmptyBorder(40, 8, 40, 36));
        JLabel rh = new JLabel("Recent Projects");
        rh.setFont(rh.getFont().deriveFont(Font.BOLD));
        right.add(rh, BorderLayout.NORTH);
        right.add(new JScrollPane(recentList), BorderLayout.CENTER);

        setLayout(new BorderLayout());
        add(left, BorderLayout.WEST);
        add(right, BorderLayout.CENTER);
    }

    private void refreshRecent() {
        recentModel.clear();
        for (String p : recent.list()) {
            recentModel.addElement(p);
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
        fc.setDialogTitle("Open TATS Project (select the project folder)");
        if (fc.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            openProjectDir(fc.getSelectedFile().toPath());
        }
    }

    private void openProjectDir(Path dir) {
        if (!projectStore.isProjectDir(dir)) {
            JOptionPane.showMessageDialog(this,
                    "Not a TATS project folder (missing " + ProjectStore.DESCRIPTOR + "):\n" + dir,
                    "Cannot open", JOptionPane.ERROR_MESSAGE);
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
            setVisible(true);
        };
        switch (p.getType()) {
            case WEB -> {
                setVisible(false);
                new MainWindow(p, backToLauncher).setVisible(true);
            }
            case DESKTOP -> {
                setVisible(false);
                new DesktopMainWindow(p, backToLauncher).setVisible(true);
            }
            case API -> {
                setVisible(false);
                new ApiMainWindow(p, backToLauncher).setVisible(true);
            }
            default -> JOptionPane.showMessageDialog(this,
                    "The " + p.getType().label() + " module is not implemented yet.\n"
                            + "The project folder has been created at:\n" + p.getRoot(),
                    "Coming soon", JOptionPane.INFORMATION_MESSAGE);
        }
    }

    /** Renders a recent entry as "folderName" (bold-ish) with the full path beneath. */
    private static class RecentRenderer extends DefaultListCellRenderer {
        @Override
        public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                                                      boolean selected, boolean focus) {
            super.getListCellRendererComponent(list, value, index, selected, focus);
            String path = String.valueOf(value);
            String name = Paths.get(path).getFileName() == null ? path : Paths.get(path).getFileName().toString();
            setText("<html><b>" + escape(name) + "</b><br/><span style='color:#888;font-size:90%'>"
                    + escape(path) + "</span></html>");
            setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 8));
            return this;
        }

        private static String escape(String s) {
            return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
        }
    }
}
