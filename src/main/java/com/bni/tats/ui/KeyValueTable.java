package com.bni.tats.ui;

import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.SwingUtilities;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.util.ArrayList;
import java.util.List;

/** Editable Key / Value / Description table with enable checkbox and auto-appended trailing row. */
public class KeyValueTable extends JPanel {

    private final DefaultTableModel model;
    private final JTable table;
    private final JScrollPane scroll;
    private boolean suppress;

    public KeyValueTable() {
        model = new DefaultTableModel(new Object[]{"", "Key", "Value", "Description"}, 0) {
            @Override
            public Class<?> getColumnClass(int c) {
                return c == 0 ? Boolean.class : String.class;
            }
        };
        table = new JTable(model);
        table.getColumnModel().getColumn(0).setMaxWidth(34);
        table.getColumnModel().getColumn(0).setMinWidth(34);
        scroll = new JScrollPane(table);
        setLayout(new BorderLayout());
        add(scroll, BorderLayout.CENTER);
        applyTheme();
        ensureTrailingRow();
        model.addTableModelListener(e -> {
            if (!suppress) {
                SwingUtilities.invokeLater(this::ensureTrailingRow);
            }
        });
    }

    public void applyTheme() {
        TatsTheme.styleTable(table);
        TatsTheme.styleScrollPane(scroll);
        setBackground(TatsTheme.surface());
    }

    /** Ensure exactly one blank trailing row so users can keep adding entries. */
    private void ensureTrailingRow() {
        int n = model.getRowCount();
        boolean addRow = n == 0;
        if (n > 0) {
            Object k = model.getValueAt(n - 1, 1);
            Object v = model.getValueAt(n - 1, 2);
            addRow = (k != null && !k.toString().isEmpty()) || (v != null && !v.toString().isEmpty());
        }
        if (addRow) {
            suppress = true;
            try {
                model.addRow(new Object[]{Boolean.TRUE, "", "", ""});
            } finally {
                suppress = false;
            }
        }
    }

    public void setRows(List<String[]> rows) {
        if (table.isEditing()) {
            table.getCellEditor().stopCellEditing();
        }
        suppress = true;
        try {
            model.setRowCount(0);
            if (rows != null) {
                for (String[] r : rows) {
                    model.addRow(new Object[]{Boolean.TRUE, r[0], r.length > 1 ? r[1] : "", r.length > 2 ? r[2] : ""});
                }
            }
        } finally {
            suppress = false;
        }
        ensureTrailingRow();
    }

    /** Enabled, non-blank rows as [key, value]. */
    public List<String[]> enabledPairs() {
        if (table.isEditing()) {
            table.getCellEditor().stopCellEditing();
        }
        List<String[]> out = new ArrayList<>();
        for (int i = 0; i < model.getRowCount(); i++) {
            Object en = model.getValueAt(i, 0);
            Object k = model.getValueAt(i, 1);
            Object v = model.getValueAt(i, 2);
            boolean enabled = en == null || Boolean.TRUE.equals(en);
            if (enabled && k != null && !k.toString().trim().isEmpty()) {
                out.add(new String[]{k.toString().trim(), v == null ? "" : v.toString()});
            }
        }
        return out;
    }
}
