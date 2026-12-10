package campus.ui.gui;

import campus.CampusSystem;
import campus.model.CampusRecord;
import campus.model.User;
import java.awt.BorderLayout;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;

/**
 * Student tab that lists every record from all four modules in one table.
 * Each row calls getType() and getSummary() on a CampusRecord, and the subclass
 * decides what is shown (polymorphism).
 */
public class MyRecordsPanel extends JPanel {
    private final CampusSystem system;
    private final User user;
    private final JTable table = new JTable();

    /** Builds the panel and loads the records. */
    public MyRecordsPanel(CampusSystem system, User user) {
        super(new BorderLayout(8, 8));
        this.system = system;
        this.user = user;
        setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        JButton refreshButton = new JButton("Refresh");
        refreshButton.addActionListener(e -> refresh());
        JPanel top = new JPanel(new BorderLayout());
        top.add(new JLabel("All my records across CampusFind, StudySpace, CampusFix and CampusDesk"), BorderLayout.CENTER);
        top.add(refreshButton, BorderLayout.EAST);
        add(top, BorderLayout.NORTH);
        add(new JScrollPane(table), BorderLayout.CENTER);
        refresh();
    }

    /** Reloads the table from every module. */
    public void refresh() {
        CampusRecord[] records = system.getRecordsOf(user.getId());
        Object[][] rows = new Object[records.length][4];
        for (int i = 0; i < records.length; i++) {
            rows[i][0] = records[i].getId();
            rows[i][1] = records[i].getType();
            rows[i][2] = records[i].getCreatedDate();
            rows[i][3] = records[i].getSummary();
        }
        GuiUtil.setTableData(table, rows, new String[]{"ID", "Type", "Created", "Summary"});
        table.getColumnModel().getColumn(3).setPreferredWidth(520);
    }
}
