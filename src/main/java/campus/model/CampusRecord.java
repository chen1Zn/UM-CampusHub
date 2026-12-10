package campus.model;

/**
 * Abstract parent of every record a student creates:
 * LostItem, Booking, RepairTicket and Errand.
 * Each subclass overrides getType, getSummary and toFileLine, so one CampusRecord[]
 * holding mixed records can be displayed with the same method call (polymorphism).
 */
public abstract class CampusRecord {
    /** Record ID such as L001, B001, T001 or E001. */
    protected String id;
    /** Matric number of the student who created the record. */
    protected String ownerId;
    /** Creation date, yyyy-MM-dd. */
    protected String createdDate;

    /**
     * Creates a record.
     * @param id record ID
     * @param ownerId matric number of the creator
     * @param createdDate creation date (yyyy-MM-dd)
     */
    public CampusRecord(String id, String ownerId, String createdDate) {
        this.id = id;
        this.ownerId = ownerId;
        this.createdDate = createdDate;
    }

    /** @return the record ID */
    public String getId() {
        return id;
    }

    /** @return the creator's matric number */
    public String getOwnerId() {
        return ownerId;
    }

    /** @return the creation date */
    public String getCreatedDate() {
        return createdDate;
    }

    /** @return "LOST_ITEM", "BOOKING", "REPAIR" or "ERRAND" */
    public abstract String getType();

    /** @return a one-line description for people; each subclass shows different details */
    public abstract String getSummary();

    /** @return one line of the matching data file */
    public abstract String toFileLine();

    /** @return "[TYPE] id - summary" for display in the console menu and web tables */
    @Override
    public String toString() {
        return "[" + getType() + "] " + id + " - " + getSummary();
    }
}
