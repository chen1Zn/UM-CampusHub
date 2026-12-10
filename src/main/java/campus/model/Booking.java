package campus.model;

import campus.exception.InvalidInputException;
import campus.service.StudySpaceService;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;

/**
 * One study room booking or waitlist entry made by a student (StudySpace module).
 * Bookings are never deleted: cancelling only changes the status, so the order of
 * bookings in the service's array is also the order in which they were made
 * (this is how the waitlist order is kept).
 * One line of bookings.txt looks like: id|ownerId|createdDate|roomId|date|slot|status
 */
public class Booking extends CampusRecord {
    /** The student holds a seat. */
    public static final String BOOKED = "BOOKED";
    /** The student is waiting for a seat in a full slot. */
    public static final String WAITLISTED = "WAITLISTED";
    /** The booking was cancelled by the student. */
    public static final String CANCELLED = "CANCELLED";

    /** Booked room, e.g. R01. */
    private String roomId;
    /** Date of use, yyyy-MM-dd. */
    private String date;
    /** Slot number 1-7 (see StudySpaceService.SLOT_TIMES). */
    private int slot;
    /** BOOKED, WAITLISTED or CANCELLED. */
    private String status;

    /**
     * Creates a booking.
     * @param id booking ID such as B001
     * @param ownerId matric number of the student
     * @param createdDate date the booking was made (yyyy-MM-dd)
     * @param roomId booked room
     * @param date date of use (yyyy-MM-dd)
     * @param slot slot number 1-7
     * @param status BOOKED, WAITLISTED or CANCELLED
     */
    public Booking(String id, String ownerId, String createdDate, String roomId, String date, int slot, String status) {
        super(id, ownerId, createdDate);
        this.roomId = roomId;
        this.date = date;
        this.slot = slot;
        this.status = status;
    }

    /** @return the booked room ID */
    public String getRoomId() {
        return roomId;
    }

    /** @return the date of use (yyyy-MM-dd) */
    public String getDate() {
        return date;
    }

    /** @return the slot number 1-7 */
    public int getSlot() {
        return slot;
    }

    /** @return the slot as clock times, e.g. "10:00-12:00" */
    public String getSlotTime() {
        return slotTime(slot);
    }

    /** @return BOOKED, WAITLISTED or CANCELLED */
    public String getStatus() {
        return status;
    }

    /** @param status the new status (BOOKED, WAITLISTED or CANCELLED) */
    public void setStatus(String status) {
        this.status = status;
    }

    /** @return true when the booking is BOOKED or WAITLISTED (still counts towards the daily limit) */
    public boolean isActive() {
        return BOOKED.equals(status) || WAITLISTED.equals(status);
    }

    /**
     * Turns a slot number into its clock times.
     * @param slot slot number 1-7
     * @return e.g. "08:00-10:00", or "slot ?" for a number outside 1-7
     */
    public static String slotTime(int slot) {
        if (slot < 1 || slot > StudySpaceService.SLOT_TIMES.length) {
            return "slot ?";
        }
        return StudySpaceService.SLOT_TIMES[slot - 1];
    }

    /** @return "BOOKING" */
    @Override
    public String getType() {
        return "BOOKING";
    }

    /** @return e.g. "R01 2026-12-10 10:00-12:00 (BOOKED)" */
    @Override
    public String getSummary() {
        return roomId + " " + date + " " + getSlotTime() + " (" + status + ")";
    }

    /** @return one line of bookings.txt */
    @Override
    public String toFileLine() {
        return id + "|" + ownerId + "|" + createdDate + "|" + roomId + "|" + date + "|" + slot + "|" + status;
    }

    /**
     * Rebuilds a booking from one line of bookings.txt.
     * Format: id|ownerId|createdDate|roomId|date|slot|status
     * @param line the text line
     * @return the booking
     * @throws InvalidInputException when the field count, date, slot or status is wrong
     */
    public static Booking fromFileLine(String line) throws InvalidInputException {
        String[] f = line.split("\\|", -1);
        if (f.length != 7) {
            throw new InvalidInputException("Bad booking line (expected 7 fields): " + line);
        }
        for (int i = 0; i < f.length; i++) {
            f[i] = f[i].trim();
            if (f[i].isEmpty()) {
                throw new InvalidInputException("Empty field in booking line: " + line);
            }
        }
        String date;
        try {
            LocalDate.parse(f[2]);
            date = LocalDate.parse(f[4]).toString();
        } catch (DateTimeParseException e) {
            throw new InvalidInputException("Bad date in booking line: " + line);
        }
        int slot;
        try {
            slot = Integer.parseInt(f[5]);
        } catch (NumberFormatException e) {
            throw new InvalidInputException("Bad slot in booking line: " + line);
        }
        if (slot < 1 || slot > StudySpaceService.SLOT_TIMES.length) {
            throw new InvalidInputException("Slot must be 1-7 in booking line: " + line);
        }
        String status = f[6];
        if (!status.equals(BOOKED) && !status.equals(WAITLISTED) && !status.equals(CANCELLED)) {
            throw new InvalidInputException("Bad status in booking line: " + line);
        }
        return new Booking(f[0], f[1], f[2], f[3], date, slot, status);
    }
}
