package campus.ui.gui;

import campus.CampusSystem;
import campus.exception.CampusException;
import campus.model.Admin;
import campus.model.LostItem;
import campus.model.Student;
import campus.model.User;
import campus.service.CampusFindService;
import campus.util.FileManager;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.ListSelectionModel;

/**
 * Swing tab for the CampusFind lost-and-found module.
 * A JTable lists items; the button row differs for students (post, search, claim, resolve)
 * and admins (pending claims, approve, reject, delete, export report).
 * The table is refreshed after every action and errors are shown with GuiUtil.showError.
 */
public class CampusFindPanel extends JPanel {
    /** Table shows every item. */
    private static final int VIEW_ALL = 0;
    /** Table shows the result of the last search. */
    private static final int VIEW_SEARCH = 1;
    /** Table shows only items waiting for claim approval. */
    private static final int VIEW_PENDING = 2;

    private final CampusSystem system;
    private final User user;
    private final boolean admin;
    private final JTable table = new JTable();
    private final JLabel viewLabel = new JLabel();

    /** What the table currently shows (one of the VIEW_ constants). */
    private int view = VIEW_ALL;
    /** Keyword of the last search (used when view is VIEW_SEARCH). */
    private String keyword = "";

    /**
     * Builds the panel with the buttons that fit the user's role.
     * @param system the shared backend
     * @param user the logged-in user
     */
    public CampusFindPanel(CampusSystem system, User user) {
        super(new BorderLayout(8, 8));
        this.system = system;
        this.user = user;
        this.admin = user instanceof Admin;
        setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        add(viewLabel, BorderLayout.NORTH);
        add(new JScrollPane(table), BorderLayout.CENTER);
        add(admin ? buildAdminButtons() : buildStudentButtons(), BorderLayout.SOUTH);
        refresh();
    }

    /** @return the button row for students */
    private JPanel buildStudentButtons() {
        JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        row.add(button("Post Item", this::postItem));
        row.add(button("Search", this::search));
        row.add(button("Show All", this::showAll));
        row.add(button("Claim Selected", this::claim));
        row.add(button("Mark My Lost Item Resolved", this::markResolved));
        return row;
    }

    /** @return the button row for admins */
    private JPanel buildAdminButtons() {
        JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        row.add(button("Show All", this::showAll));
        row.add(button("Pending Claims", this::showPending));
        row.add(button("Approve Claim", this::approve));
        row.add(button("Reject Claim", this::reject));
        row.add(button("Delete Item", this::delete));
        row.add(button("Export Report", this::exportReport));
        return row;
    }

    /** Creates a button that runs the given action. */
    private static JButton button(String text, Runnable action) {
        JButton b = new JButton(text);
        b.addActionListener(e -> action.run());
        return b;
    }

    /**
     * Reloads the table for the current view. Students do not see claimants or proofs
     * (proofs describe private features of the item); admins do.
     */
    public void refresh() {
        CampusFindService find = system.getFind();
        LostItem[] list;
        if (view == VIEW_PENDING) {
            list = find.getPendingClaims();
            viewLabel.setText("Claims waiting for approval: " + list.length);
        } else if (view == VIEW_SEARCH) {
            list = find.search(keyword);
            viewLabel.setText("Search results for \"" + keyword + "\": " + list.length + " item(s)");
        } else {
            list = find.getAllItems();
            viewLabel.setText("All lost and found items: " + list.length);
        }
        String[] cols;
        if (admin) {
            cols = new String[]{"ID", "Kind", "Item", "Description", "Location", "Date", "Status", "Posted by", "Claimant", "Proof"};
        } else {
            cols = new String[]{"ID", "Kind", "Item", "Description", "Location", "Date", "Status", "Posted by"};
        }
        Object[][] rows = new Object[list.length][cols.length];
        for (int i = 0; i < list.length; i++) {
            LostItem it = list[i];
            rows[i][0] = it.getId();
            rows[i][1] = it.getKind();
            rows[i][2] = it.getItemName();
            rows[i][3] = it.getDescription();
            rows[i][4] = it.getLocation();
            rows[i][5] = it.getEventDate();
            rows[i][6] = it.getStatus();
            rows[i][7] = it.getOwnerId();
            if (admin) {
                rows[i][8] = it.getClaimantId();
                rows[i][9] = it.getClaimProof();
            }
        }
        GuiUtil.setTableData(table, rows, cols);
    }

    // ------------------------------------------------------------------ shared actions

    /** Shows every item. */
    private void showAll() {
        view = VIEW_ALL;
        refresh();
    }

    /**
     * @param title dialog title used when no row is selected
     * @return the ID of the selected row, or an ID typed by the user; null when cancelled
     */
    private String selectedOrAsk(String title) {
        String id = GuiUtil.selectedId(table);
        if (id != null) {
            return id;
        }
        String[] v = GuiUtil.askFields(this, title, new String[]{"Item ID (e.g. L001)"}, null);
        return v == null ? null : v[0];
    }

    // ------------------------------------------------------------------ student actions

    /** Asks for a new post's fields and saves it. */
    private void postItem() {
        String kind = GuiUtil.askChoice(this, "Post Item",
                "LOST = you lost something\nFOUND = you found something", LostItem.KINDS);
        if (kind == null) {
            return;
        }
        String[] v = GuiUtil.askFields(this, "Post " + kind + " Item",
                new String[]{"Item name", "Description (optional)", "Location", "Date (yyyy-MM-dd)"},
                new String[]{"", "", "", FileManager.today()});
        if (v == null) {
            return;
        }
        try {
            LostItem item = system.getFind().postItem((Student) user, kind, v[0], v[1], v[2], v[3]);
            view = VIEW_ALL;
            refresh();
            GuiUtil.showInfo(this, "Posted " + item.getId() + ": " + item.getSummary());
        } catch (CampusException e) {
            GuiUtil.showError(this, e.getMessage());
        }
    }

    /** Asks for a keyword and shows the matching items. */
    private void search() {
        String[] v = GuiUtil.askFields(this, "Search",
                new String[]{"Keyword (name, description or place)"}, new String[]{keyword});
        if (v == null) {
            return;
        }
        keyword = FileManager.clean(v[0]);
        view = keyword.isEmpty() ? VIEW_ALL : VIEW_SEARCH;
        refresh();
    }

    /** Submits a claim for the selected (or typed) FOUND item. */
    private void claim() {
        String id = selectedOrAsk("Claim Item");
        if (id == null) {
            return;
        }
        String[] v = GuiUtil.askFields(this, "Claim " + id,
                new String[]{"Proof (colour, marks, contents...)"}, null);
        if (v == null) {
            return;
        }
        try {
            system.getFind().submitClaim((Student) user, id, v[0]);
            refresh();
            GuiUtil.showInfo(this, "Claim submitted for " + id + ". An admin will review it.");
        } catch (CampusException e) {
            GuiUtil.showError(this, e.getMessage());
        }
    }

    /** Marks the selected (or typed) LOST post of this student as RESOLVED. */
    private void markResolved() {
        String id = selectedOrAsk("Mark Resolved");
        if (id == null) {
            return;
        }
        try {
            system.getFind().markResolved((Student) user, id);
            refresh();
            GuiUtil.showInfo(this, "Item " + id + " marked as RESOLVED.");
        } catch (CampusException e) {
            GuiUtil.showError(this, e.getMessage());
        }
    }

    // ------------------------------------------------------------------ admin actions

    /** Shows only items with a claim waiting for approval. */
    private void showPending() {
        view = VIEW_PENDING;
        refresh();
    }

    /** Approves the claim of the selected (or typed) item. */
    private void approve() {
        String id = selectedOrAsk("Approve Claim");
        if (id == null) {
            return;
        }
        try {
            system.getFind().approveClaim(id);
            refresh();
            GuiUtil.showInfo(this, "Claim for " + id + " approved. Item is now CLAIMED.");
        } catch (CampusException e) {
            GuiUtil.showError(this, e.getMessage());
        }
    }

    /** Rejects the claim of the selected (or typed) item. */
    private void reject() {
        String id = selectedOrAsk("Reject Claim");
        if (id == null) {
            return;
        }
        try {
            system.getFind().rejectClaim(id);
            refresh();
            GuiUtil.showInfo(this, "Claim for " + id + " rejected. Item is OPEN again.");
        } catch (CampusException e) {
            GuiUtil.showError(this, e.getMessage());
        }
    }

    /** Deletes the selected (or typed) item after confirmation. */
    private void delete() {
        String id = selectedOrAsk("Delete Item");
        if (id == null) {
            return;
        }
        if (!GuiUtil.confirm(this, "Really delete item " + id + "?")) {
            return;
        }
        try {
            system.getFind().deleteItem(id);
            refresh();
            GuiUtil.showInfo(this, "Item " + id + " deleted.");
        } catch (CampusException e) {
            GuiUtil.showError(this, e.getMessage());
        }
    }

    /** Writes reports/report_campusfind_&lt;today&gt;.txt. */
    private void exportReport() {
        String path = FileManager.writeReport("campusfind", system.getFind().buildReport());
        if (path == null) {
            GuiUtil.showError(this, "The report could not be written.");
        } else {
            GuiUtil.showInfo(this, "Report written to " + path);
        }
    }
}
