package campus.ui.gui;

import java.awt.Component;
import java.awt.GridLayout;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.table.DefaultTableModel;

/**
 * Swing helpers shared by every panel: messages, simple input forms
 * and filling a JTable from plain arrays.
 */
public class GuiUtil {

    /** Shows an error dialog. */
    public static void showError(Component parent, String message) {
        JOptionPane.showMessageDialog(parent, message, "Error", JOptionPane.ERROR_MESSAGE);
    }

    /** Shows an information dialog. */
    public static void showInfo(Component parent, String message) {
        JOptionPane.showMessageDialog(parent, message, "Information", JOptionPane.INFORMATION_MESSAGE);
    }

    /**
     * Shows a small form with one text field per label.
     * @param parent owner component
     * @param title dialog title
     * @param labels field labels
     * @param defaults starting values (may be null, or contain nulls)
     * @return the typed values in label order, or null when the user cancelled
     */
    public static String[] askFields(Component parent, String title, String[] labels, String[] defaults) {
        JPanel form = new JPanel(new GridLayout(labels.length, 2, 8, 6));
        JTextField[] fields = new JTextField[labels.length];
        for (int i = 0; i < labels.length; i++) {
            form.add(new JLabel(labels[i]));
            String start = (defaults != null && i < defaults.length && defaults[i] != null) ? defaults[i] : "";
            fields[i] = new JTextField(start, 22);
            form.add(fields[i]);
        }
        int answer = JOptionPane.showConfirmDialog(parent, form, title,
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (answer != JOptionPane.OK_OPTION) {
            return null;
        }
        String[] values = new String[labels.length];
        for (int i = 0; i < labels.length; i++) {
            values[i] = fields[i].getText();
        }
        return values;
    }

    /**
     * Lets the user pick one option from a list.
     * @return the chosen option, or null when cancelled
     */
    public static String askChoice(Component parent, String title, String message, String[] options) {
        Object chosen = JOptionPane.showInputDialog(parent, message, title,
                JOptionPane.PLAIN_MESSAGE, null, options, options.length > 0 ? options[0] : null);
        return chosen == null ? null : chosen.toString();
    }

    /** Asks a yes/no question. @return true for Yes */
    public static boolean confirm(Component parent, String message) {
        return JOptionPane.showConfirmDialog(parent, message, "Please confirm",
                JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION;
    }

    /**
     * Replaces the table's contents. Data comes in as plain arrays; the cells are read-only.
     * @param table the table to fill
     * @param rows one Object[] per row
     * @param columns column headers
     */
    public static void setTableData(JTable table, Object[][] rows, String[] columns) {
        table.setModel(new DefaultTableModel(rows, columns) {
            /** Cells are read-only; always returns false. */
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        });
    }

    /**
     * @return the text in column 0 of the selected row (usually the ID), or null when no row is selected
     */
    public static String selectedId(JTable table) {
        int row = table.getSelectedRow();
        if (row < 0) {
            return null;
        }
        Object v = table.getValueAt(row, 0);
        return v == null ? null : v.toString();
    }
}
