package campus.ui.gui;

import campus.CampusSystem;
import campus.exception.CampusException;
import campus.exception.RoomFullException;
import campus.model.Admin;
import campus.model.Booking;
import campus.model.Student;
import campus.model.StudyRoom;
import campus.model.User;
import campus.service.StudySpaceService;
import campus.util.FileManager;
import campus.util.Validator;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.time.LocalDate;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;

/**
 * StudySpace tab (study room booking).
 * The top table lists every room with its free seats per slot on the chosen date.
 * Students also see "My bookings" with their waitlist positions and can book
 * (joining the waitlist when a slot is full) or cancel. Admins add, update and delete
 * rooms, check usage rates and export the report.
 */
public class StudySpacePanel extends JPanel {
    private final CampusSystem system;
    private final StudySpaceService study;
    private final User user;
    private final JTable roomTable = new JTable();
    private final JTable myTable = new JTable();
    private final JComboBox<String> dateBox;
    private final JLabel roomTitle = new JLabel();

    /**
     * Builds the panel with student or admin buttons and fills the tables.
     * @param system the shared backend
     * @param user the logged-in user
     */
    public StudySpacePanel(CampusSystem system, User user) {
        super(new BorderLayout(8, 8));
        this.system = system;
        this.study = system.getStudy();
        this.user = user;
        setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        // Date chooser: today .. today + MAX_DAYS_AHEAD; editable so any date can be typed.
        String[] dates = new String[StudySpaceService.MAX_DAYS_AHEAD + 1];
        LocalDate today = LocalDate.parse(FileManager.today());
        for (int i = 0; i < dates.length; i++) {
            dates[i] = today.plusDays(i).toString();
        }
        dateBox = new JComboBox<>(dates);
        dateBox.setEditable(true);
        dateBox.addActionListener(e -> {
            // An edited combo box fires twice (edited + changed); refresh only once.
            if ("comboBoxChanged".equals(e.getActionCommand())) {
                refresh();
            }
        });

        JPanel top = new JPanel(new BorderLayout());
        JPanel datePanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        datePanel.add(new JLabel("Date:"));
        datePanel.add(dateBox);
        top.add(datePanel, BorderLayout.WEST);
        top.add(roomTitle, BorderLayout.CENTER);
        add(top, BorderLayout.NORTH);

        roomTable.getTableHeader().setReorderingAllowed(false);
        myTable.getTableHeader().setReorderingAllowed(false);
        JScrollPane roomScroll = new JScrollPane(roomTable);
        roomScroll.setBorder(BorderFactory.createTitledBorder("Study rooms (free seats / capacity per slot)"));

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT));
        if (user instanceof Admin) {
            add(roomScroll, BorderLayout.CENTER);
            addButton(buttons, "Add room", this::addRoom);
            addButton(buttons, "Update room", this::updateRoom);
            addButton(buttons, "Delete room", this::deleteRoom);
            addButton(buttons, "Usage rate of this day", this::showUsage);
            addButton(buttons, "Export report", this::exportReport);
        } else {
            JScrollPane myScroll = new JScrollPane(myTable);
            myScroll.setBorder(BorderFactory.createTitledBorder("My bookings"));
            JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, roomScroll, myScroll);
            split.setResizeWeight(0.55);
            add(split, BorderLayout.CENTER);
            addButton(buttons, "Book selected room", this::bookRoom);
            addButton(buttons, "Cancel selected booking", this::cancelBooking);
        }
        addButton(buttons, "Refresh", this::refresh);
        add(buttons, BorderLayout.SOUTH);
        refresh();
    }

    /** Adds a button that runs the given action. */
    private void addButton(JPanel bar, String text, Runnable action) {
        JButton b = new JButton(text);
        b.addActionListener(e -> action.run());
        bar.add(b);
    }

    // ------------------------------------------------------------------ tables

    /** Reloads both tables for the chosen date. */
    public void refresh() {
        String date;
        try {
            date = chosenDate();
        } catch (CampusException e) {
            GuiUtil.showError(this, e.getMessage());
            dateBox.setSelectedItem(FileManager.today());
            return;
        }
        roomTitle.setText("   Showing " + date + ". Select a room row, then use the buttons below.");
        fillRoomTable(date);
        if (!(user instanceof Admin)) {
            fillMyTable();
        }
    }

    /** Fills the room table: one row per room, one column per slot with free/capacity. */
    private void fillRoomTable(String date) {
        StudyRoom[] rooms = study.getRooms();
        int slots = StudySpaceService.SLOT_TIMES.length;
        boolean admin = user instanceof Admin;
        String[] cols = new String[5 + slots + (admin ? 1 : 0)];
        cols[0] = "ID";
        cols[1] = "Name";
        cols[2] = "Location";
        cols[3] = "Capacity";
        cols[4] = "Status";
        for (int k = 0; k < slots; k++) {
            cols[5 + k] = (k + 1) + ": " + StudySpaceService.SLOT_TIMES[k];
        }
        if (admin) {
            cols[cols.length - 1] = "Usage";
        }
        Object[][] rows = new Object[rooms.length][cols.length];
        for (int i = 0; i < rooms.length; i++) {
            StudyRoom r = rooms[i];
            rows[i][0] = r.getRoomId();
            rows[i][1] = r.getName();
            rows[i][2] = r.getLocation();
            rows[i][3] = r.getCapacity();
            rows[i][4] = r.getStatus();
            for (int k = 1; k <= slots; k++) {
                int free = r.getCapacity() - study.countBooked(r.getRoomId(), date, k);
                rows[i][4 + k] = free <= 0 ? "FULL" : free + "/" + r.getCapacity();
            }
            if (admin) {
                rows[i][cols.length - 1] = String.format("%.1f%%", study.getUsageRate(r.getRoomId(), date) * 100);
            }
        }
        GuiUtil.setTableData(roomTable, rows, cols);
        if (rooms.length > 0) {
            roomTable.getColumnModel().getColumn(0).setPreferredWidth(40);
            roomTable.getColumnModel().getColumn(1).setPreferredWidth(220);
            roomTable.getColumnModel().getColumn(2).setPreferredWidth(160);
        }
    }

    /** Fills "My bookings" with the waitlist position of each WAITLISTED booking. */
    private void fillMyTable() {
        Booking[] mine = study.getBookingsOf(user.getId());
        String[] cols = {"Booking ID", "Room", "Date", "Slot", "Time", "Status", "Waitlist position"};
        Object[][] rows = new Object[mine.length][cols.length];
        for (int i = 0; i < mine.length; i++) {
            Booking b = mine[i];
            int pos = study.getWaitlistPosition(b.getId());
            rows[i][0] = b.getId();
            rows[i][1] = b.getRoomId();
            rows[i][2] = b.getDate();
            rows[i][3] = b.getSlot();
            rows[i][4] = b.getSlotTime();
            rows[i][5] = b.getStatus();
            rows[i][6] = pos > 0 ? "#" + pos : "-";
        }
        GuiUtil.setTableData(myTable, rows, cols);
    }

    // ------------------------------------------------------------------ student actions

    /** Books the selected room on the chosen date; offers the waitlist when the slot is full. */
    private void bookRoom() {
        if (!(user instanceof Student)) {
            return;
        }
        Student s = (Student) user;
        String roomId = selectedOrAskRoom("Book a room");
        if (roomId == null) {
            return;
        }
        String date;
        try {
            date = chosenDate();
        } catch (CampusException e) {
            GuiUtil.showError(this, e.getMessage());
            return;
        }
        int slot = askSlot(roomId, date);
        if (slot == 0) {
            return;
        }
        try {
            try {
                Booking b = study.book(s, roomId, date, slot);
                GuiUtil.showInfo(this, "Booked!\n" + b.getId() + ": " + b.getSummary());
            } catch (RoomFullException full) {
                if (GuiUtil.confirm(this, full.getMessage() + "\n\nJoin the waitlist?")) {
                    Booking w = study.joinWaitlist(s, roomId, date, slot);
                    GuiUtil.showInfo(this, "You joined the waitlist.\n" + w.getId() + ": " + w.getSummary()
                            + "\nYour waitlist position: " + study.getWaitlistPosition(w.getId())
                            + "\nYou get the seat automatically when someone cancels.");
                }
            }
        } catch (CampusException e) {
            GuiUtil.showError(this, e.getMessage());
        }
        refresh();
    }

    /** Cancels the selected booking in "My bookings" and tells who was promoted, if anyone. */
    private void cancelBooking() {
        if (!(user instanceof Student)) {
            return;
        }
        String id = GuiUtil.selectedId(myTable);
        if (id == null) {
            GuiUtil.showError(this, "Please select one of your bookings in the \"My bookings\" table first.");
            return;
        }
        if (!GuiUtil.confirm(this, "Cancel booking " + id + "?")) {
            return;
        }
        try {
            Booking promoted = study.cancel((Student) user, id);
            String msg = "Booking " + id + " cancelled.";
            if (promoted != null) {
                msg += "\nThe seat went to the first student on the waitlist: "
                        + describeStudent(promoted.getOwnerId()) + "\n(" + promoted.getId() + " is now BOOKED).";
            }
            GuiUtil.showInfo(this, msg);
        } catch (CampusException e) {
            GuiUtil.showError(this, e.getMessage());
        }
        refresh();
    }

    // ------------------------------------------------------------------ admin actions

    /** Asks for a new room's fields and adds it. */
    private void addRoom() {
        String[] v = GuiUtil.askFields(this, "Add room",
                new String[]{"Name", "Location", "Capacity (1-100)"}, null);
        if (v == null) {
            return;
        }
        try {
            int capacity = Validator.requireInt(v[2], 1, 100, "Capacity");
            StudyRoom r = study.addRoom(v[0], v[1], capacity);
            GuiUtil.showInfo(this, "Room added: " + r);
        } catch (CampusException e) {
            GuiUtil.showError(this, e.getMessage());
        }
        refresh();
    }

    /** Edits the selected room (name, location, capacity, status). */
    private void updateRoom() {
        StudyRoom room = findRoom(GuiUtil.selectedId(roomTable));
        if (room == null) {
            GuiUtil.showError(this, "Please select a room in the table first.");
            return;
        }
        String[] v = GuiUtil.askFields(this, "Update room " + room.getRoomId(),
                new String[]{"Name", "Location", "Capacity (1-100)", "Status (OPEN/CLOSED)"},
                new String[]{room.getName(), room.getLocation(), String.valueOf(room.getCapacity()), room.getStatus()});
        if (v == null) {
            return;
        }
        try {
            int capacity = Validator.requireInt(v[2], 1, 100, "Capacity");
            study.updateRoom(room.getRoomId(), v[0], v[1], capacity, v[3]);
            GuiUtil.showInfo(this, "Room updated: " + room);
        } catch (CampusException e) {
            GuiUtil.showError(this, e.getMessage());
        }
        refresh();
    }

    /** Deletes the selected room after confirmation. */
    private void deleteRoom() {
        String id = GuiUtil.selectedId(roomTable);
        if (id == null) {
            GuiUtil.showError(this, "Please select a room in the table first.");
            return;
        }
        if (!GuiUtil.confirm(this, "Delete room " + id + "?")) {
            return;
        }
        try {
            study.deleteRoom(id);
            GuiUtil.showInfo(this, "Room " + id + " deleted.");
        } catch (CampusException e) {
            GuiUtil.showError(this, e.getMessage());
        }
        refresh();
    }

    /** Shows the usage rate of every room on the chosen date. */
    private void showUsage() {
        String date;
        try {
            date = chosenDate();
        } catch (CampusException e) {
            GuiUtil.showError(this, e.getMessage());
            return;
        }
        StudyRoom[] rooms = study.getRooms();
        StringBuilder sb = new StringBuilder("Usage rate on " + date + " (BOOKED seats / (capacity x 7 slots)):\n\n");
        for (int i = 0; i < rooms.length; i++) {
            sb.append(String.format("%s  %s:  %.1f%%%n", rooms[i].getRoomId(), rooms[i].getName(),
                    study.getUsageRate(rooms[i].getRoomId(), date) * 100));
        }
        if (rooms.length == 0) {
            sb.append("No rooms yet.");
        }
        GuiUtil.showInfo(this, sb.toString());
    }

    /** Writes reports/report_studyspace_<today>.txt. */
    private void exportReport() {
        String path = FileManager.writeReport("studyspace", study.buildReport());
        if (path == null) {
            GuiUtil.showError(this, "The report file could not be written.");
        } else {
            GuiUtil.showInfo(this, "Report saved to " + path);
        }
    }

    // ------------------------------------------------------------------ helpers

    /**
     * @return the date in the date box as yyyy-MM-dd
     * @throws CampusException when the typed text is not a valid date
     */
    private String chosenDate() throws CampusException {
        Object item = dateBox.getSelectedItem();
        return Validator.requireDate(item == null ? "" : item.toString(), "Date");
    }

    /** @return the selected room's ID, or the room picked from a list; null when cancelled */
    private String selectedOrAskRoom(String title) {
        String id = GuiUtil.selectedId(roomTable);
        if (id != null) {
            return id;
        }
        StudyRoom[] rooms = study.getRooms();
        if (rooms.length == 0) {
            GuiUtil.showError(this, "There are no rooms yet.");
            return null;
        }
        String[] options = new String[rooms.length];
        for (int i = 0; i < rooms.length; i++) {
            options[i] = rooms[i].getRoomId() + " - " + rooms[i].getName();
        }
        String chosen = GuiUtil.askChoice(this, title, "Choose a room:", options);
        if (chosen == null) {
            return null;
        }
        return chosen.substring(0, chosen.indexOf(' '));
    }

    /** Asks for a slot showing the free seats of each one. @return slot 1-7, or 0 when cancelled */
    private int askSlot(String roomId, String date) {
        StudyRoom room = findRoom(roomId);
        String[] options = new String[StudySpaceService.SLOT_TIMES.length];
        for (int k = 1; k <= options.length; k++) {
            String seats = "";
            if (room != null) {
                int free = room.getCapacity() - study.countBooked(room.getRoomId(), date, k);
                seats = free <= 0 ? "  (FULL - waitlist)" : "  (" + free + " free)";
            }
            options[k - 1] = k + ". " + StudySpaceService.SLOT_TIMES[k - 1] + seats;
        }
        String chosen = GuiUtil.askChoice(this, "Book " + roomId + " on " + date, "Choose a time slot:", options);
        if (chosen == null) {
            return 0;
        }
        return chosen.charAt(0) - '0';
    }

    /** @return the room with this ID, or null */
    private StudyRoom findRoom(String id) {
        if (id == null) {
            return null;
        }
        StudyRoom[] rooms = study.getRooms();
        for (int i = 0; i < rooms.length; i++) {
            if (rooms[i].getRoomId().equalsIgnoreCase(id)) {
                return rooms[i];
            }
        }
        return null;
    }

    /** @return "Name (matric)" for a student ID, or just the ID when unknown */
    private String describeStudent(String studentId) {
        User u = system.getAuth().findById(studentId);
        return u == null ? studentId : u.getName() + " (" + studentId + ")";
    }
}
