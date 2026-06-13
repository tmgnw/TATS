package com.bni.tats.ui;

import com.bni.tats.model.Project;
import com.bni.tats.model.ProjectType;
import com.bni.tats.persistence.ProjectStore;

import javax.swing.BorderFactory;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.Frame;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.nio.file.Paths;

/** Katalon-style "New Project" dialog: Name, Type, Location, Description. */
public class NewProjectDialog extends JDialog {

    private final JTextField nameField = new JTextField(28);
    private final JTextField locationField = new JTextField(24);
    private final JTextArea descArea = new JTextArea(4, 28);
    private final ButtonGroup typeGroup = new ButtonGroup();
    private ProjectType selectedType = ProjectType.WEB;

    private Project result;

    public NewProjectDialog(Frame owner) {
        super(owner, "New Project", true);
        locationField.setText(Paths.get(System.getProperty("user.home"), "Documents", "TATS").toString());
        buildUi();
        pack();
        setLocationRelativeTo(owner);
    }

    /** Show modally; returns the created project, or null if cancelled. */
    public Project showDialog() {
        setVisible(true);
        return result;
    }

    private void buildUi() {
        JPanel form = new JPanel(new GridBagLayout());
        form.setBorder(BorderFactory.createEmptyBorder(16, 16, 8, 16));
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(6, 6, 6, 6);
        c.anchor = GridBagConstraints.WEST;

        int row = 0;
        addLabel(form, c, "Name", row);
        c.gridx = 1;
        c.gridy = row;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.weightx = 1;
        form.add(nameField, c);

        row++;
        addLabel(form, c, "Type", row);
        JPanel types = new JPanel();
        for (ProjectType t : ProjectType.values()) {
            JRadioButton rb = new JRadioButton(t.label() + (t.isAvailable() ? "" : " (soon)"), t == ProjectType.WEB);
            rb.addActionListener(e -> selectedType = t);
            typeGroup.add(rb);
            types.add(rb);
        }
        c.gridx = 1;
        c.gridy = row;
        c.fill = GridBagConstraints.HORIZONTAL;
        form.add(types, c);

        row++;
        addLabel(form, c, "Location", row);
        JPanel loc = new JPanel(new BorderLayout(6, 0));
        loc.add(locationField, BorderLayout.CENTER);
        JButton browse = new JButton("Browse…");
        browse.addActionListener(e -> browseLocation());
        loc.add(browse, BorderLayout.EAST);
        c.gridx = 1;
        c.gridy = row;
        c.fill = GridBagConstraints.HORIZONTAL;
        form.add(loc, c);

        row++;
        addLabel(form, c, "Description", row);
        descArea.setLineWrap(true);
        descArea.setWrapStyleWord(true);
        c.gridx = 1;
        c.gridy = row;
        c.fill = GridBagConstraints.BOTH;
        c.weighty = 1;
        form.add(new JScrollPane(descArea), c);

        JButton ok = new JButton("OK");
        ok.addActionListener(e -> onOk());
        JButton cancel = new JButton("Cancel");
        cancel.addActionListener(e -> dispose());
        JPanel buttons = new JPanel();
        buttons.add(cancel);
        buttons.add(ok);
        getRootPane().setDefaultButton(ok);

        setLayout(new BorderLayout());
        add(form, BorderLayout.CENTER);
        add(buttons, BorderLayout.SOUTH);
        setPreferredSize(new Dimension(620, 380));
    }

    private void addLabel(JPanel form, GridBagConstraints c, String text, int row) {
        c.gridx = 0;
        c.gridy = row;
        c.fill = GridBagConstraints.NONE;
        c.weightx = 0;
        c.weighty = 0;
        form.add(new JLabel(text), c);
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
            JOptionPane.showMessageDialog(this, "Please enter a project name.", "Missing name",
                    JOptionPane.WARNING_MESSAGE);
            return;
        }
        if (loc.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Please choose a location.", "Missing location",
                    JOptionPane.WARNING_MESSAGE);
            return;
        }
        try {
            result = new ProjectStore().create(Paths.get(loc), name, selectedType, descArea.getText().trim());
            dispose();
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Could not create project:\n" + ex.getMessage(), "Error",
                    JOptionPane.ERROR_MESSAGE);
        }
    }
}
