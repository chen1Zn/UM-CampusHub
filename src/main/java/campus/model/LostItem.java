package campus.model;

import campus.exception.InvalidInputException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;

/**
 * A lost-and-found post in the CampusFind module.
 * One line of data/lostitems.txt has the format
 * id|ownerId|createdDate|kind|itemName|description|location|eventDate|status|claimantId|claimProof.
 * <ul>
 *   <li>kind LOST  = "I lost something":  status OPEN -&gt; RESOLVED</li>
 *   <li>kind FOUND = "I found something": status OPEN -&gt; CLAIM_PENDING -&gt; CLAIMED
 *       (a rejected claim goes back to OPEN)</li>
 * </ul>
 * Empty text fields are kept as "" in memory and written as "-" in the file.
 */
public class LostItem extends CampusRecord {
    /** Kind of a post made by someone who lost an item. */
    public static final String KIND_LOST = "LOST";
    /** Kind of a post made by someone who found an item. */
    public static final String KIND_FOUND = "FOUND";
    /** Every allowed kind. */
    public static final String[] KINDS = {KIND_LOST, KIND_FOUND};

    /** Post is open (LOST: still missing; FOUND: waiting for the owner). */
    public static final String STATUS_OPEN = "OPEN";
    /** FOUND item with a claim waiting for admin approval. */
    public static final String STATUS_CLAIM_PENDING = "CLAIM_PENDING";
    /** FOUND item handed back to its owner (claim approved). */
    public static final String STATUS_CLAIMED = "CLAIMED";
    /** LOST post closed by its owner because the item was found. */
    public static final String STATUS_RESOLVED = "RESOLVED";
    /** Every status, in the order used by the report. */
    public static final String[] STATUSES = {STATUS_OPEN, STATUS_CLAIM_PENDING, STATUS_CLAIMED, STATUS_RESOLVED};

    /** Number of fields in one line of lostitems.txt. */
    private static final int FIELD_COUNT = 11;

    /** LOST or FOUND. */
    private String kind;
    /** Short item name, e.g. "Blue water bottle". */
    private String itemName;
    /** Longer description (may be empty). */
    private String description;
    /** Where the item was lost or found, e.g. "FSKTM Lab 3". */
    private String location;
    /** Date the item was lost or found (yyyy-MM-dd). */
    private String eventDate;
    /** One of STATUSES. */
    private String status;
    /** Matric number of the student claiming a FOUND item ("" when none). */
    private String claimantId;
    /** Claimant's description of the item's features ("" when none). */
    private String claimProof;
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

    /**
     * Creates an empty OPEN post with only the common record fields.
     * Kept for compatibility with the T0 skeleton; prefer the full constructor.
     * @param id item ID, e.g. L001
     * @param ownerId matric number of the poster
     * @param createdDate creation date (yyyy-MM-dd)
     */
    public LostItem(String id, String ownerId, String createdDate) {
        this(id, ownerId, createdDate, KIND_LOST, "", "", "", createdDate, STATUS_OPEN, "", "");
    }

    /**
     * Creates a post with every field.
     * @param id item ID, e.g. L001
     * @param ownerId matric number of the poster
     * @param createdDate creation date (yyyy-MM-dd)
     * @param kind LOST or FOUND
     * @param itemName short item name
     * @param description longer description ("" allowed)
     * @param location where it was lost or found
     * @param eventDate date it was lost or found (yyyy-MM-dd)
     * @param status one of STATUSES
     * @param claimantId matric number of the claimant ("" when none)
     * @param claimProof claimant's proof text ("" when none)
     */
    public LostItem(String id, String ownerId, String createdDate, String kind, String itemName,
                    String description, String location, String eventDate, String status,
                    String claimantId, String claimProof) {
        super(id, ownerId, createdDate);
        this.kind = kind;
        this.itemName = itemName;
        this.description = description;
        this.location = location;
        this.eventDate = eventDate;
        this.status = status;
        this.claimantId = claimantId;
        this.claimProof = claimProof;
    }

    /** @return LOST or FOUND */
    public String getKind() {
        return kind;
    }

    /** @return the item name */
    public String getItemName() {
        return itemName;
    }

    /** @return the description ("" when none) */
    public String getDescription() {
        return description;
    }

    /** @return where the item was lost or found */
    public String getLocation() {
        return location;
    }

    /** @return the date the item was lost or found */
    public String getEventDate() {
        return eventDate;
    }

    /** @return the current status */
    public String getStatus() {
        return status;
    }

    /** @return the claimant's matric number ("" when nobody has claimed) */
    public String getClaimantId() {
        return claimantId;
    }

    /** @return the claimant's proof text ("" when nobody has claimed) */
    public String getClaimProof() {
        return claimProof;
    }

    /** @return true when this is a FOUND post */
    public boolean isFound() {
        return KIND_FOUND.equals(kind);
    }

    /**
     * Changes the status. The service checks that the change is allowed.
     * @param status the new status
     */
    public void setStatus(String status) {
        this.status = status;
    }

    /**
     * Records a claim on this item and moves it to CLAIM_PENDING.
     * @param claimantId matric number of the claimant
     * @param claimProof claimant's description of the item
     */
    public void setClaim(String claimantId, String claimProof) {
        this.claimantId = claimantId;
        this.claimProof = claimProof;
        this.status = STATUS_CLAIM_PENDING;
    }

    /** Removes the claimant and proof and puts the item back to OPEN (used when a claim is rejected). */
    public void clearClaim() {
        this.claimantId = "";
        this.claimProof = "";
        this.status = STATUS_OPEN;
    }

    /** @return "LOST_ITEM" */
    @Override
    public String getType() {
        return "LOST_ITEM";
    }

    /**
     * Example: "FOUND Blue water bottle at FSKTM Lab 3 (OPEN)".
     * @return a one-line description of the post
     */
    @Override
    public String getSummary() {
        return kind + " " + itemName + " at " + location + " (" + status + ")";
    }

    /** @return one line of lostitems.txt (empty fields written as "-") */
    @Override
    public String toFileLine() {
        return id + "|" + ownerId + "|" + createdDate + "|" + kind + "|" + dash(itemName) + "|"
                + dash(description) + "|" + dash(location) + "|" + eventDate + "|" + status + "|"
                + dash(claimantId) + "|" + dash(claimProof) + (photo.isEmpty() ? "" : "|" + photo);
    }

    /**
     * Rebuilds a LostItem from one line of lostitems.txt.
     * @param line the text line
     * @return the item
     * @throws InvalidInputException when the field count, kind, status or a date is wrong
     */
    public static LostItem fromFileLine(String line) throws InvalidInputException {
        String[] f = line.split("\\|", -1);
        if (f.length != FIELD_COUNT && f.length != FIELD_COUNT + 1) {
            throw new InvalidInputException("Expected " + FIELD_COUNT + " fields but found " + f.length + ": " + line);
        }
        for (int i = 0; i < f.length; i++) {
            f[i] = f[i].trim();
        }
        if (f[0].isEmpty() || f[1].isEmpty()) {
            throw new InvalidInputException("Missing ID or owner: " + line);
        }
        String kind = f[3].toUpperCase();
        if (!kind.equals(KIND_LOST) && !kind.equals(KIND_FOUND)) {
            throw new InvalidInputException("Unknown kind '" + f[3] + "': " + line);
        }
        String status = f[8].toUpperCase();
        boolean statusOk;
        if (kind.equals(KIND_FOUND)) {
            statusOk = status.equals(STATUS_OPEN) || status.equals(STATUS_CLAIM_PENDING) || status.equals(STATUS_CLAIMED);
        } else {
            statusOk = status.equals(STATUS_OPEN) || status.equals(STATUS_RESOLVED);
        }
        if (!statusOk) {
            throw new InvalidInputException("Status '" + f[8] + "' is not valid for a " + kind + " item: " + line);
        }
        try {
            LocalDate.parse(f[2]);
            LocalDate.parse(f[7]);
        } catch (DateTimeParseException e) {
            throw new InvalidInputException("Bad date: " + line);
        }
        LostItem item = new LostItem(f[0], f[1], f[2], kind, undash(f[4]), undash(f[5]), undash(f[6]), f[7],
                status, undash(f[9]), undash(f[10]));
        if (f.length > FIELD_COUNT) item.setPhoto(f[FIELD_COUNT]);
        return item;
    }

    /** Writes "-" for an empty value. */
    private static String dash(String value) {
        return (value == null || value.isEmpty()) ? "-" : value;
    }

    /** Reads "-" back as an empty value. */
    private static String undash(String value) {
        return value.equals("-") ? "" : value;
    }
}
