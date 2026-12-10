package campus.model;

import campus.exception.InvalidInputException;

/**
 * A hostel repair ticket submitted by a student in the CampusFix module.
 * One line of data/repairs.txt has the format
 * id|ownerId|createdDate|hostel|roomNo|category|description|status|rating|adminNote.
 * The status moves PENDING -> IN_PROGRESS -> DONE; a rating of 0 means "not rated yet".
 */
public class RepairTicket extends CampusRecord {
    /** Number of fields in one line of repairs.txt. */
    private String photo = "";

    /** Returns the optional JPEG thumbnail as base64. */
    public String getPhoto() { return photo; }

    /** Accepts only small JPEG thumbnails produced by the item form. */
    public void setPhoto(String value) throws InvalidInputException {
        if (value == null || value.isEmpty()) { photo = ""; return; }
        if (value.length() > 24000 || !value.startsWith("/9j/") || !value.matches("[A-Za-z0-9+/]+={0,2}")) {
            throw new InvalidInputException("Choose a smaller JPEG photo.");
        }
        photo = value;
    }

    private static final int FIELD_COUNT = 10;

    /** Residential college or hostel, e.g. "KK8". */
    private String hostel;
    /** Room number, e.g. "B-203". */
    private String roomNo;
    /** One of CampusFixService.CATEGORIES. */
    private String category;
    /** What is broken, in the student's words. */
    private String description;
    /** One of CampusFixService.STATUSES. */
    private String status;
    /** Student rating 1-5 after the repair is done; 0 = not rated. */
    private int rating;
    /** Latest note from the admin, "-" when there is none. */
    private String adminNote;

    /**
     * Creates a repair ticket with every field.
     * @param id ticket ID such as T001
     * @param ownerId matric number of the student who submitted it
     * @param createdDate submission date (yyyy-MM-dd)
     * @param hostel hostel or residential college
     * @param roomNo room number
     * @param category repair category
     * @param description problem description
     * @param status PENDING, IN_PROGRESS or DONE
     * @param rating 0 for not rated, otherwise 1-5
     * @param adminNote admin note, "-" for none
     */
    public RepairTicket(String id, String ownerId, String createdDate, String hostel, String roomNo,
                        String category, String description, String status, int rating, String adminNote) {
        super(id, ownerId, createdDate);
        this.hostel = hostel;
        this.roomNo = roomNo;
        this.category = category;
        this.description = description;
        this.status = status;
        this.rating = rating;
        this.adminNote = (adminNote == null || adminNote.isEmpty()) ? "-" : adminNote;
    }

    /** @return the hostel */
    public String getHostel() {
        return hostel;
    }

    /** @return the room number */
    public String getRoomNo() {
        return roomNo;
    }

    /** @return the repair category */
    public String getCategory() {
        return category;
    }

    /** @return the problem description */
    public String getDescription() {
        return description;
    }

    /** @return PENDING, IN_PROGRESS or DONE */
    public String getStatus() {
        return status;
    }

    /** @return the rating 1-5, or 0 when not rated */
    public int getRating() {
        return rating;
    }

    /** @return the admin note ("-" when none) */
    public String getAdminNote() {
        return adminNote;
    }

    /** @return true when the student has already rated this ticket */
    public boolean isRated() {
        return rating > 0;
    }

    /**
     * Changes the status. The service checks that the change is allowed.
     * @param status the new status
     */
    public void setStatus(String status) {
        this.status = status;
    }

    /**
     * Stores the student's rating. The service checks the rules first.
     * @param rating 1-5
     */
    public void setRating(int rating) {
        this.rating = rating;
    }

    /**
     * Replaces the admin note.
     * @param adminNote the note; empty text is stored as "-"
     */
    public void setAdminNote(String adminNote) {
        this.adminNote = (adminNote == null || adminNote.isEmpty()) ? "-" : adminNote;
    }

    /** @return "REPAIR" */
    @Override
    public String getType() {
        return "REPAIR";
    }

    /**
     * Example: "PLUMBING at KK8 B-203 (IN_PROGRESS)". Rated tickets also show the rating.
     * @return a one-line description of the ticket
     */
    @Override
    public String getSummary() {
        String s = category + " at " + hostel + " " + roomNo + " (" + status + ")";
        if (rating > 0) {
            s += " - rated " + rating + "/5";
        }
        return s;
    }

    /** @return one line of repairs.txt, fields in the same order as fromFileLine reads them */
    @Override
    public String toFileLine() {
        return id + "|" + ownerId + "|" + createdDate + "|" + hostel + "|" + roomNo + "|" + category + "|"
                + description + "|" + status + "|" + rating + "|" + adminNote + (photo.isEmpty() ? "" : "|" + photo);
    }

    /**
     * Rebuilds a ticket from one line of repairs.txt.
     * @param line the text line
     * @return the ticket
     * @throws InvalidInputException when the field count is wrong, the rating is not a number
     *         in 0-5, or the status is unknown
     */
    public static RepairTicket fromFileLine(String line) throws InvalidInputException {
        String[] f = line.split("\\|", -1);
        if (f.length != FIELD_COUNT && f.length != FIELD_COUNT + 1) {
            throw new InvalidInputException("Expected " + FIELD_COUNT + " fields but found " + f.length + ": " + line);
        }
        int rating;
        try {
            rating = Integer.parseInt(f[8].trim());
        } catch (NumberFormatException e) {
            throw new InvalidInputException("Rating is not a number: " + line);
        }
        if (rating < 0 || rating > 5) {
            throw new InvalidInputException("Rating must be 0-5: " + line);
        }
        String status = f[7].trim();
        if (!status.equals("PENDING") && !status.equals("IN_PROGRESS") && !status.equals("DONE")) {
            throw new InvalidInputException("Unknown status: " + line);
        }
        if (f[0].trim().isEmpty() || f[1].trim().isEmpty()) {
            throw new InvalidInputException("Missing ticket ID or owner: " + line);
        }
        RepairTicket ticket = new RepairTicket(f[0].trim(), f[1].trim(), f[2].trim(), f[3], f[4], f[5].trim(), f[6],
                status, rating, f[9]);
        if (f.length > FIELD_COUNT) ticket.setPhoto(f[FIELD_COUNT]);
        return ticket;
    }
}
