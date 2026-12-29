package com.bni.tats.ui;

import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.SwingUtilities;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.util.ArrayList;
import java.util.List;

/** A Postman-style editable Key / Value / Description table (with an enable checkbox
 *  and an auto-appended blank trailing row). Used for Params and Headers. */
public class KeyValueTable extends JPanel {

    private final DefaultTableModel model;
    private boolean suppress;

    public KeyValueTable() {
        model = new DefaultTableModel(new Object[]{"", "Key", "Value", "Description"}, 0) {
            @Override
            public Class<?> getColumnClass(int c) {
                return c == 0 ? Boolean.class : String.class;
            }
        };
        JTable table = new JTable(model);
        table.getColumnModel().getColumn(0).setMaxWidth(28);
        table.getColumnModel().getColumn(0).setMinWidth(28);
        setLayout(new BorderLayout());
        add(new JScrollPane(table), BorderLayout.CENTER);
        ensureTrailingRow();
        model.addTableModelListener(e -> {
            if (!suppress) {
                SwingUtilities.invokeLater(this::ensureTrailingRow);
            }
        });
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
            model.addRow(new Object[]{Boolean.TRUE, "", "", ""});
            suppress = false;
        }
    }

    public void setRows(List<String[]> rows) {
        suppress = true;
        model.setRowCount(0);
        for (String[] r : rows) {
            model.addRow(new Object[]{Boolean.TRUE, r[0], r.length > 1 ? r[1] : "", r.length > 2 ? r[2] : ""});
        }
        suppress = false;
        ensureTrailingRow();
    }

    /** Enabled, non-blank rows as [key, value]. */
    public List<String[]> enabledPairs() {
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
