package campus.model;

import campus.exception.InvalidInputException;

/**
 * A study room that students can book in fixed two-hour slots (StudySpace module).
 * A room is not a CampusRecord: it belongs to the campus, not to a student.
 * One line of rooms.txt looks like: roomId|name|location|capacity|status
 */
public class StudyRoom {
    /** Status of a room that accepts bookings. */
    public static final String OPEN = "OPEN";
    /** Status of a room that is closed for new bookings. */
    public static final String CLOSED = "CLOSED";
    /** Every allowed status. */
    public static final String[] STATUSES = {OPEN, CLOSED};

    /** Room ID such as R01. */
    private String roomId;
    /** Display name, e.g. "Main Library Discussion Room 1". */
    private String name;
    /** Where the room is, e.g. "Main Library Level 2". */
    private String location;
    /** How many students can hold a BOOKED seat in one slot (1-100). */
    private int capacity;
    /** OPEN or CLOSED. */
    private String status;

    /**
     * Creates a study room.
     * @param roomId room ID such as R01
     * @param name display name
     * @param location building and level
     * @param capacity seats per slot
     * @param status OPEN or CLOSED
     */
    public StudyRoom(String roomId, String name, String location, int capacity, String status) {
        this.roomId = roomId;
        this.name = name;
        this.location = location;
        this.capacity = capacity;
        this.status = status;
    }

    /** @return the room ID */
    public String getRoomId() {
        return roomId;
    }

    /** @return the display name */
    public String getName() {
        return name;
    }

    /** @return the location */
    public String getLocation() {
        return location;
    }

    /** @return seats per slot */
    public int getCapacity() {
        return capacity;
    }

    /** @return OPEN or CLOSED */
    public String getStatus() {
        return status;
    }

    /** @return true when the room accepts new bookings */
    public boolean isOpen() {
        return OPEN.equals(status);
    }

    /** @param name new display name */
    public void setName(String name) {
        this.name = name;
    }

    /** @param location new location */
    public void setLocation(String location) {
        this.location = location;
    }

    /** @param capacity new number of seats per slot */
    public void setCapacity(int capacity) {
        this.capacity = capacity;
    }

    /** @param status OPEN or CLOSED */
    public void setStatus(String status) {
        this.status = status;
    }

    /** @return one line of rooms.txt describing this room */
    public String toFileLine() {
        return roomId + "|" + name + "|" + location + "|" + capacity + "|" + status;
    }

    /**
     * Rebuilds a room from one line of rooms.txt.
     * Format: roomId|name|location|capacity|status
     * @param line the text line
     * @return the room
     * @throws InvalidInputException when the field count, capacity or status is wrong
     */
    public static StudyRoom fromFileLine(String line) throws InvalidInputException {
        String[] f = line.split("\\|", -1);
        if (f.length != 5) {
            throw new InvalidInputException("Bad room line (expected 5 fields): " + line);
        }
        if (f[0].trim().isEmpty() || f[1].trim().isEmpty()) {
            throw new InvalidInputException("Room ID and name are required: " + line);
        }
        int capacity;
        try {
            capacity = Integer.parseInt(f[3].trim());
        } catch (NumberFormatException e) {
            throw new InvalidInputException("Bad capacity in room line: " + line);
        }
        if (capacity < 1 || capacity > 100) {
            throw new InvalidInputException("Capacity must be 1-100 in room line: " + line);
        }
        String status = f[4].trim();
        if (!status.equals(OPEN) && !status.equals(CLOSED)) {
            throw new InvalidInputException("Bad status in room line: " + line);
        }
        return new StudyRoom(f[0].trim(), f[1].trim(), f[2].trim(), capacity, status);
    }

    /** @return a one-line summary of the room for lists and menus */
    @Override
    public String toString() {
        return roomId + " - " + name + " (" + location + ", capacity " + capacity + ", " + status + ")";
    }
}
