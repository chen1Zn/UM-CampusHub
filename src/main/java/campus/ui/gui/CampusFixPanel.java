package campus.ui.gui;

import campus.CampusSystem;
import campus.exception.CampusException;
import campus.exception.InvalidInputException;
import campus.model.Admin;
import campus.model.RepairTicket;
import campus.model.Student;
import campus.model.User;
import campus.service.CampusFixService;
import campus.util.FileManager;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;

/**
 * Swing tab of the CampusFix (hostel repair) module.
 * Students see their own tickets and can submit and rate them;
 * admins see every ticket, can filter by status, move a ticket forward and export a report.
 */
public class CampusFixPanel extends JPanel {
    /** Filter option that shows every ticket. */
    private static final String ALL = "ALL";

    private final CampusSystem system;
    private final User user;
    private final JTable table = new JTable();
    private final JComboBox<String> statusFilter;
    private final boolean admin;

    /**
     * Builds the panel for the logged-in user.
     * @param system the shared backend
     * @param user the logged-in student or admin
     */
    public CampusFixPanel(CampusSystem system, User user) {
        super(new BorderLayout(8, 8));
        this.system = system;
        this.user = user;
        this.admin = user instanceof Admin;
        setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        String[] filterOptions = new String[CampusFixService.STATUSES.length + 1];
        filterOptions[0] = ALL;
        for (int i = 0; i < CampusFixService.STATUSES.length; i++) {
            filterOptions[i + 1] = CampusFixService.STATUSES[i];
        }
        statusFilter = new JComboBox<>(filterOptions);
        statusFilter.addActionListener(e -> refresh());

        JPanel top = new JPanel(new BorderLayout());
        if (admin) {
            top.add(new JLabel("All hostel repair tickets (select a row, then use the buttons below)"),
                    BorderLayout.CENTER);
            JPanel filterBox = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
            filterBox.add(new JLabel("Status:"));
            filterBox.add(statusFilter);
            top.add(filterBox, BorderLayout.EAST);
        } else {
            top.add(new JLabel("My hostel repair tickets (default hostel: " + ((Student) user).getHostel() + ")"),
                    BorderLayout.CENTER);
        }
        add(top, BorderLayout.NORTH);
        add(new JScrollPane(table), BorderLayout.CENTER);

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        if (admin) {
            JButton update = new JButton("Update status");
            update.addActionListener(e -> updateStatus());
            JButton export = new JButton("Export report");
            export.addActionListener(e -> exportReport());
            buttons.add(update);
            buttons.add(export);
        } else {
            JButton submit = new JButton("Submit ticket");
            submit.addActionListener(e -> submitTicket());
            JButton rate = new JButton("Rate selected ticket");
            rate.addActionListener(e -> rateTicket());
            buttons.add(submit);
            buttons.add(rate);
        }
        JButton refreshButton = new JButton("Refresh");
        refreshButton.addActionListener(e -> refresh());
        buttons.add(refreshButton);
        add(buttons, BorderLayout.SOUTH);

        refresh();
    }

    /** Reloads the table: all tickets (filtered by status) for admins, own tickets for students. */
    public void refresh() {
        CampusFixService fix = system.getFix();
        RepairTicket[] list;
        if (admin) {
            Object chosen = statusFilter.getSelectedItem();
            if (chosen == null || ALL.equals(chosen)) {
                list = fix.getAllTickets();
            } else {
                list = fix.getTicketsByStatus(chosen.toString());
            }
        } else {
            list = fix.getTicketsOf(user.getId());
        }
        String[] cols = {"ID", "Student", "Created", "Hostel", "Room", "Category", "Description",
            "Status", "Rating", "Admin note"};
        Object[][] rows = new Object[list.length][cols.length];
        for (int i = 0; i < list.length; i++) {
            RepairTicket t = list[i];
            rows[i][0] = t.getId();
            rows[i][1] = t.getOwnerId();
            rows[i][2] = t.getCreatedDate();
            rows[i][3] = t.getHostel();
            rows[i][4] = t.getRoomNo();
            rows[i][5] = t.getCategory();
            rows[i][6] = t.getDescription();
            rows[i][7] = t.getStatus();
            rows[i][8] = t.isRated() ? t.getRating() + "/5" : "-";
            rows[i][9] = t.getAdminNote();
        }
        GuiUtil.setTableData(table, rows, cols);
        table.getColumnModel().getColumn(6).setPreferredWidth(240);
        table.getColumnModel().getColumn(9).setPreferredWidth(180);
    }

    /** Student action: asks for the ticket details and submits a new ticket. */
    private void submitTicket() {
        Student s = (Student) user;
        String[] labels = {"Hostel (empty = " + s.getHostel() + ")", "Room number (e.g. B-203)", "Problem description"};
        String[] values = GuiUtil.askFields(this, "Submit repair ticket", labels, null);
        if (values == null) {
            return;
        }
        String category = GuiUtil.askChoice(this, "Submit repair ticket", "Category:", CampusFixService.CATEGORIES);
        if (category == null) {
            return;
        }
        try {
            RepairTicket t = system.getFix().submit(s, values[0], values[1], category, values[2]);
            GuiUtil.showInfo(this, "Ticket " + t.getId() + " submitted:\n" + t.getSummary());
        } catch (CampusException ex) {
            GuiUtil.showError(this, ex.getMessage());
        }
        refresh();
    }

    /** Student action: rates the selected ticket from 1 to 5. */
    private void rateTicket() {
        String id = GuiUtil.selectedId(table);
        if (id == null) {
            GuiUtil.showError(this, "Please select one of your tickets first.");
            return;
        }
        String[] values = GuiUtil.askFields(this, "Rate ticket " + id, new String[]{"Rating (1-5)"}, null);
        if (values == null) {
            return;
        }
        try {
            int rating;
            try {
                rating = Integer.parseInt(values[0].trim());
            } catch (NumberFormatException nfe) {
                throw new InvalidInputException("Rating must be a whole number from 1 to 5.");
            }
            system.getFix().rate((Student) user, id, rating);
            GuiUtil.showInfo(this, "Thank you! Ticket " + id + " was rated " + rating + "/5.");
        } catch (CampusException ex) {
            GuiUtil.showError(this, ex.getMessage());
        }
        refresh();
    }

    /** Admin action: moves the selected ticket to a new status and stores a note. */
    private void updateStatus() {
        String id = GuiUtil.selectedId(table);
        if (id == null) {
            GuiUtil.showError(this, "Please select a ticket first.");
            return;
        }
        String current = selectedStatus();
        String status = GuiUtil.askChoice(this, "Update ticket " + id,
                "Current status: " + current + "\nNew status:", CampusFixService.STATUSES);
        if (status == null) {
            return;
        }
        String[] values = GuiUtil.askFields(this, "Update ticket " + id,
                new String[]{"Admin note (empty = keep current note)"}, null);
        if (values == null) {
            return;
        }
        try {
            system.getFix().updateStatus(id, status, values[0]);
            GuiUtil.showInfo(this, "Ticket " + id + " is now " + status + ".");
        } catch (CampusException ex) {
            GuiUtil.showError(this, ex.getMessage());
        }
        refresh();
    }

    /** Admin action: writes the CampusFix report file and shows its content. */
    private void exportReport() {
        String report = system.getFix().buildReport();
        String path = FileManager.writeReport("campusfix", report);
        if (path == null) {
            GuiUtil.showError(this, "The report could not be written.");
        } else {
            GuiUtil.showInfo(this, "Report written to " + path + "\n\n" + report);
        }
    }

    /** @return the status shown in the selected row, or "?" when no row is selected */
    private String selectedStatus() {
        int row = table.getSelectedRow();
        if (row < 0) {
            return "?";
        }
        Object v = table.getValueAt(row, 7);
        return v == null ? "?" : v.toString();
    }
}
