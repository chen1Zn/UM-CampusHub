package campus.service;

import campus.exception.InvalidInputException;
import campus.exception.InvalidStatusException;
import campus.model.CampusRecord;
import campus.model.RepairTicket;
import campus.model.Student;
import campus.util.FileManager;
import campus.util.Validator;

/**
 * CampusFix module: students submit hostel repair tickets and rate finished repairs;
 * admins move tickets forward PENDING -> IN_PROGRESS -> DONE and export a report.
 * Tickets are kept in a plain array with a counter and saved to data/repairs.txt
 * after every change.
 */
public class CampusFixService {
    /** Allowed repair categories. */
    public static final String[] CATEGORIES = {"ELECTRICAL", "PLUMBING", "FURNITURE", "INTERNET", "AIRCOND", "OTHER"};
    /** Ticket statuses in the only order they may follow. */
    public static final String[] STATUSES = {"PENDING", "IN_PROGRESS", "DONE"};

    /** Data file name inside data/. */
    private static final String FILE = "repairs.txt";
    /** Prefix of ticket IDs (T001, T002, ...). */
    private static final String ID_PREFIX = "T";

    private RepairTicket[] tickets = new RepairTicket[50];
    private int ticketCount = 0;

    /**
     * Loads data/repairs.txt. Bad lines and lines with a duplicate ticket ID are skipped
     * with a warning; a missing file means there are no tickets yet.
     */
    public void load() {
        for (int i = 0; i < ticketCount; i++) {
            tickets[i] = null;
        }
        ticketCount = 0;
        String[] lines = FileManager.readLines(FILE);
        for (int i = 0; i < lines.length; i++) {
            try {
                RepairTicket t = RepairTicket.fromFileLine(lines[i]);
                if (findTicket(t.getId()) != null) {
                    throw new InvalidInputException("Duplicate ticket ID " + t.getId());
                }
                addTicket(t);
            } catch (InvalidInputException e) {
                System.err.println("Warning: skipped a line in " + FILE + ": " + e.getMessage());
            }
        }
    }

    /** Rewrites data/repairs.txt with every ticket. */
    public void save() {
        String[] lines = new String[ticketCount];
        for (int i = 0; i < ticketCount; i++) {
            lines[i] = tickets[i].toFileLine();
        }
        FileManager.writeLines(FILE, lines, ticketCount);
    }

    /**
     * Submits a new repair ticket with status PENDING and saves the file.
     * @param s the student submitting the ticket
     * @param hostel hostel; when left empty the student's own hostel is used
     * @param roomNo room number (required)
     * @param category one of CATEGORIES (case does not matter)
     * @param description what is broken (required)
     * @return the new ticket
     * @throws InvalidInputException when a required field is empty, the hostel is not KK1-KK13
     *         or the category is unknown
     */
    public RepairTicket submit(Student s, String hostel, String roomNo, String category, String description)
            throws InvalidInputException {
        return submit(s, hostel, roomNo, category, description, "");
    }

    /** Saves a repair request with an optional photo. */
    public RepairTicket submit(Student s, String hostel, String roomNo, String category, String description, String photo)
            throws InvalidInputException {
        if (s == null) {
            throw new InvalidInputException("Only a logged-in student can submit a repair ticket.");
        }
        String cleanHostel = FileManager.clean(hostel);
        if (cleanHostel.isEmpty()) {
            cleanHostel = FileManager.clean(s.getHostel());
        }
        if (cleanHostel.isEmpty() || cleanHostel.equals(Validator.OFF_CAMPUS)) {
            throw new InvalidInputException("Type the residential college of the room (KK1 to KK13).");
        }
        // only UM residential colleges have hostel repairs (KK1 to KK13)
        cleanHostel = Validator.requireHostel(cleanHostel, false);
        String cleanRoom = Validator.requireText(roomNo, "Room number");
        String cleanCategory = Validator.requireOneOf(category, CATEGORIES, "Category");
        String cleanDescription = Validator.requireText(description, "Description");

        RepairTicket t = new RepairTicket(nextId(), s.getId(), FileManager.today(), cleanHostel, cleanRoom,
                cleanCategory, cleanDescription, STATUSES[0], 0, "-");
        t.setPhoto(photo);
        addTicket(t);
        save();
        return t;
    }

    /**
     * @param studentId matric number
     * @return the tickets submitted by that student, in submission order
     */
    public RepairTicket[] getTicketsOf(String studentId) {
        int n = 0;
        for (int i = 0; i < ticketCount; i++) {
            if (tickets[i].getOwnerId().equals(studentId)) {
                n++;
            }
        }
        RepairTicket[] result = new RepairTicket[n];
        int k = 0;
        for (int i = 0; i < ticketCount; i++) {
            if (tickets[i].getOwnerId().equals(studentId)) {
                result[k++] = tickets[i];
            }
        }
        return result;
    }

    /** @return every ticket, in submission order (a new array of exact length) */
    public RepairTicket[] getAllTickets() {
        RepairTicket[] result = new RepairTicket[ticketCount];
        for (int i = 0; i < ticketCount; i++) {
            result[i] = tickets[i];
        }
        return result;
    }

    /**
     * Filters tickets by status (case does not matter).
     * @param status PENDING, IN_PROGRESS or DONE; empty or null returns every ticket
     * @return the matching tickets (empty array for an unknown status)
     */
    public RepairTicket[] getTicketsByStatus(String status) {
        String wanted = FileManager.clean(status);
        if (wanted.isEmpty()) {
            return getAllTickets();
        }
        int n = 0;
        for (int i = 0; i < ticketCount; i++) {
            if (tickets[i].getStatus().equalsIgnoreCase(wanted)) {
                n++;
            }
        }
        RepairTicket[] result = new RepairTicket[n];
        int k = 0;
        for (int i = 0; i < ticketCount; i++) {
            if (tickets[i].getStatus().equalsIgnoreCase(wanted)) {
                result[k++] = tickets[i];
            }
        }
        return result;
    }

    /**
     * Moves a ticket exactly one step forward (PENDING -> IN_PROGRESS -> DONE),
     * stores the admin note and saves the file.
     * @param ticketId ticket ID, e.g. T001
     * @param newStatus the next status
     * @param adminNote note for the student; when empty the previous note is kept
     * @throws InvalidInputException when the ticket does not exist or the status is not a known status
     * @throws InvalidStatusException when the ticket is already DONE, or the change goes backwards,
     *         skips a step or does not change the status
     */
    public void updateStatus(String ticketId, String newStatus, String adminNote)
            throws InvalidInputException, InvalidStatusException {
        RepairTicket t = requireTicket(ticketId);
        String target = Validator.requireOneOf(newStatus, STATUSES, "Status");
        int current = statusIndex(t.getStatus());
        int next = statusIndex(target);
        if (current == STATUSES.length - 1) {
            throw new InvalidStatusException("Ticket " + t.getId() + " is already DONE and cannot be changed.");
        }
        if (next != current + 1) {
            throw new InvalidStatusException("Ticket " + t.getId() + " is " + t.getStatus()
                    + "; the only allowed next status is " + STATUSES[current + 1]
                    + " (no going back or skipping steps).");
        }
        t.setStatus(target);
        String note = FileManager.clean(adminNote);
        if (!note.isEmpty()) {
            t.setAdminNote(note);
        }
        save();
    }

    /**
     * Lets the student who submitted a finished ticket rate it once, then saves the file.
     * @param s the student giving the rating
     * @param ticketId ticket ID
     * @param rating 1 to 5
     * @throws InvalidInputException when the ticket does not exist, belongs to someone else,
     *         or the rating is outside 1-5
     * @throws InvalidStatusException when the ticket is not DONE yet or was already rated
     */
    public void rate(Student s, String ticketId, int rating) throws InvalidInputException, InvalidStatusException {
        if (s == null) {
            throw new InvalidInputException("Only a logged-in student can rate a ticket.");
        }
        RepairTicket t = requireTicket(ticketId);
        if (!t.getOwnerId().equals(s.getId())) {
            throw new InvalidInputException("You can only rate your own tickets.");
        }
        if (!t.getStatus().equals(STATUSES[STATUSES.length - 1])) {
            throw new InvalidStatusException("Ticket " + t.getId() + " is " + t.getStatus()
                    + "; you can rate it only after it is DONE.");
        }
        if (t.isRated()) {
            throw new InvalidStatusException("Ticket " + t.getId() + " was already rated ("
                    + t.getRating() + "/5). Each ticket can be rated only once.");
        }
        if (rating < 1 || rating > 5) {
            throw new InvalidInputException("Rating must be between 1 and 5.");
        }
        t.setRating(rating);
        save();
    }

    /**
     * @param studentId matric number
     * @return the student's tickets as CampusRecord objects (for My Records)
     */
    public CampusRecord[] getRecordsOf(String studentId) {
        RepairTicket[] mine = getTicketsOf(studentId);
        CampusRecord[] result = new CampusRecord[mine.length];
        for (int i = 0; i < mine.length; i++) {
            result[i] = mine[i];
        }
        return result;
    }

    /**
     * Builds the CampusFix report: number of tickets per status, per category,
     * and the average rating of rated tickets.
     * @return the report text
     */
    public String buildReport() {
        StringBuilder sb = new StringBuilder();
        sb.append("Total repair tickets: ").append(ticketCount).append('\n');
        sb.append('\n').append("Tickets by status:").append('\n');
        for (int i = 0; i < STATUSES.length; i++) {
            int n = 0;
            for (int j = 0; j < ticketCount; j++) {
                if (tickets[j].getStatus().equals(STATUSES[i])) {
                    n++;
                }
            }
            sb.append(String.format("  %-12s %d\n", STATUSES[i], n));
        }
        sb.append('\n').append("Tickets by category:").append('\n');
        for (int i = 0; i < CATEGORIES.length; i++) {
            int n = 0;
            for (int j = 0; j < ticketCount; j++) {
                if (tickets[j].getCategory().equals(CATEGORIES[i])) {
                    n++;
                }
            }
            sb.append(String.format("  %-12s %d\n", CATEGORIES[i], n));
        }
        int rated = 0;
        int sum = 0;
        for (int j = 0; j < ticketCount; j++) {
            if (tickets[j].isRated()) {
                rated++;
                sum += tickets[j].getRating();
            }
        }
        sb.append('\n');
        if (rated == 0) {
            sb.append("Average rating: no rated tickets yet");
        } else {
            sb.append(String.format("Average rating: %.2f / 5 (from %d rated ticket%s)",
                    (double) sum / rated, rated, rated == 1 ? "" : "s"));
        }
        return sb.toString();
    }

    /**
     * Finds a ticket by ID (case does not matter).
     * @param ticketId the ID
     * @return the ticket, or null when not found
     */
    private RepairTicket findTicket(String ticketId) {
        String id = FileManager.clean(ticketId);
        for (int i = 0; i < ticketCount; i++) {
            if (tickets[i].getId().equalsIgnoreCase(id)) {
                return tickets[i];
            }
        }
        return null;
    }

    /** Finds a ticket or throws InvalidInputException when the ID is empty or unknown. */
    private RepairTicket requireTicket(String ticketId) throws InvalidInputException {
        String id = Validator.requireText(ticketId, "Ticket ID");
        RepairTicket t = findTicket(id);
        if (t == null) {
            throw new InvalidInputException("Ticket " + id + " does not exist.");
        }
        return t;
    }

    /** @return the position of a status in STATUSES, or -1 when unknown */
    private int statusIndex(String status) {
        for (int i = 0; i < STATUSES.length; i++) {
            if (STATUSES[i].equals(status)) {
                return i;
            }
        }
        return -1;
    }

    /** @return the next ticket ID: highest existing number + 1, e.g. T007 */
    private String nextId() {
        int max = 0;
        for (int i = 0; i < ticketCount; i++) {
            int n = FileManager.numberPart(tickets[i].getId());
            if (n > max) {
                max = n;
            }
        }
        return FileManager.formatId(ID_PREFIX, max + 1, 3);
    }

    /** Adds a ticket, doubling the array when it is full. */
    private void addTicket(RepairTicket t) {
        if (ticketCount == tickets.length) {
            RepairTicket[] bigger = new RepairTicket[tickets.length * 2];
            for (int i = 0; i < ticketCount; i++) {
                bigger[i] = tickets[i];
            }
            tickets = bigger;
        }
        tickets[ticketCount] = t;
        ticketCount++;
    }
}
