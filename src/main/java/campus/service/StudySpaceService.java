package campus.service;

import campus.exception.BookingConflictException;
import campus.exception.InvalidInputException;
import campus.exception.InvalidStatusException;
import campus.exception.RoomFullException;
import campus.model.Booking;
import campus.model.CampusRecord;
import campus.model.Student;
import campus.model.StudyRoom;
import campus.util.FileManager;
import campus.util.Validator;
import java.time.LocalDate;

/**
 * StudySpace module: study rooms, bookings, the waitlist and automatic promotion.
 * Rooms and bookings are kept in plain arrays with counters (no collection classes).
 * Bookings are never removed from the array; cancelling only changes the status,
 * so the array order is the time order and decides who is first on a waitlist.
 * The service only throws exceptions; it never prints or shows dialogs.
 */
public class StudySpaceService {
    /** Clock times of the fixed slots; slot number n is SLOT_TIMES[n - 1]. */
    public static final String[] SLOT_TIMES = {
        "08:00-10:00", "10:00-12:00", "12:00-14:00", "14:00-16:00",
        "16:00-18:00", "18:00-20:00", "20:00-22:00"};
    /** A student may hold at most this many BOOKED + WAITLISTED bookings on one day. */
    public static final int MAX_ACTIVE_PER_DAY = 2;
    /** Bookings are allowed from today up to today + this many days. */
    public static final int MAX_DAYS_AHEAD = 7;

    /** Room data file inside data/. */
    private static final String ROOM_FILE = "rooms.txt";
    /** Booking data file inside data/. */
    private static final String BOOKING_FILE = "bookings.txt";
    /** Smallest allowed room capacity. */
    private static final int MIN_CAPACITY = 1;
    /** Largest allowed room capacity. */
    private static final int MAX_CAPACITY = 100;

    private StudyRoom[] rooms = new StudyRoom[10];
    private int roomCount = 0;
    private Booking[] bookings = new Booking[50];
    private int bookingCount = 0;

    // ------------------------------------------------------------------ load / save

    /** Loads rooms.txt and bookings.txt; bad or duplicate lines are skipped with a warning. */
    public void load() {
        roomCount = 0;
        bookingCount = 0;
        String[] roomLines = FileManager.readLines(ROOM_FILE);
        for (int i = 0; i < roomLines.length; i++) {
            try {
                StudyRoom r = StudyRoom.fromFileLine(roomLines[i]);
                if (findRoom(r.getRoomId()) != null) {
                    throw new InvalidInputException("Duplicate room ID " + r.getRoomId());
                }
                addRoomToArray(r);
            } catch (InvalidInputException e) {
                System.err.println("Warning: skipped a line in " + ROOM_FILE + ": " + e.getMessage());
            }
        }
        String[] bookingLines = FileManager.readLines(BOOKING_FILE);
        for (int i = 0; i < bookingLines.length; i++) {
            try {
                Booking b = Booking.fromFileLine(bookingLines[i]);
                if (findBooking(b.getId()) != null) {
                    throw new InvalidInputException("Duplicate booking ID " + b.getId());
                }
                addBooking(b);
            } catch (InvalidInputException e) {
                System.err.println("Warning: skipped a line in " + BOOKING_FILE + ": " + e.getMessage());
            }
        }
    }

    /** Rewrites rooms.txt and bookings.txt (bookings keep their array order). */
    public void save() {
        String[] roomLines = new String[roomCount];
        for (int i = 0; i < roomCount; i++) {
            roomLines[i] = rooms[i].toFileLine();
        }
        FileManager.writeLines(ROOM_FILE, roomLines, roomCount);
        String[] bookingLines = new String[bookingCount];
        for (int i = 0; i < bookingCount; i++) {
            bookingLines[i] = bookings[i].toFileLine();
        }
        FileManager.writeLines(BOOKING_FILE, bookingLines, bookingCount);
    }

    // ------------------------------------------------------------------ queries

    /** @return a copy of every room, exactly as long as the number of rooms */
    public StudyRoom[] getRooms() {
        StudyRoom[] result = new StudyRoom[roomCount];
        for (int i = 0; i < roomCount; i++) {
            result[i] = rooms[i];
        }
        return result;
    }

    /**
     * Counts the BOOKED seats of a room in one slot.
     * @param roomId room ID
     * @param date date (yyyy-MM-dd)
     * @param slot slot number 1-7
     * @return number of BOOKED bookings (waitlist entries are not counted)
     */
    public int countBooked(String roomId, String date, int slot) {
        int n = 0;
        for (int i = 0; i < bookingCount; i++) {
            Booking b = bookings[i];
            if (b.getStatus().equals(Booking.BOOKED) && b.getRoomId().equals(roomId)
                    && b.getDate().equals(date) && b.getSlot() == slot) {
                n++;
            }
        }
        return n;
    }

    /**
     * Gives a student a seat. Checks, in this order:
     * 1) room exists and is OPEN, date is valid and within today..today+7, slot is 1-7;
     * 2) the student has no BOOKED/WAITLISTED booking in the same date and slot;
     * 3) the student has fewer than 2 BOOKED/WAITLISTED bookings on that day;
     * 4) the room still has a free seat in that slot.
     * Nothing is saved when a check fails.
     * @param s the student
     * @param roomId room ID
     * @param date date of use (yyyy-MM-dd)
     * @param slot slot number 1-7
     * @return the new BOOKED booking
     * @throws InvalidInputException when check 1 fails
     * @throws BookingConflictException when check 2 or 3 fails
     * @throws RoomFullException when the slot is full (the UI may then offer the waitlist)
     */
    public Booking book(Student s, String roomId, String date, int slot)
            throws InvalidInputException, BookingConflictException, RoomFullException {
        StudyRoom room = checkRoomDateSlot(s, roomId, date, slot);
        String cleanDate = Validator.requireDate(date, "Date");
        checkStudentConflicts(s, cleanDate, slot);
        if (countBooked(room.getRoomId(), cleanDate, slot) >= room.getCapacity()) {
            throw new RoomFullException(room.getRoomId() + " is full on " + cleanDate + " "
                    + SLOT_TIMES[slot - 1] + " (" + room.getCapacity() + " of " + room.getCapacity()
                    + " seats taken).");
        }
        Booking b = new Booking(nextBookingId(), s.getId(), FileManager.today(),
                room.getRoomId(), cleanDate, slot, Booking.BOOKED);
        addBooking(b);
        save();
        return b;
    }

    /**
     * Puts a student on the waitlist of a full slot. Runs checks 1-3 of book(), then adds a
     * WAITLISTED booking at the end of the array (= the end of the queue) and saves.
     * As a safety guard it refuses to waitlist a slot that still has a free seat.
     * @param s the student
     * @param roomId room ID
     * @param date date of use (yyyy-MM-dd)
     * @param slot slot number 1-7
     * @return the new WAITLISTED booking
     * @throws InvalidInputException when check 1 fails or the slot still has a free seat
     * @throws BookingConflictException when check 2 or 3 fails
     */
    public Booking joinWaitlist(Student s, String roomId, String date, int slot)
            throws InvalidInputException, BookingConflictException {
        StudyRoom room = checkRoomDateSlot(s, roomId, date, slot);
        String cleanDate = Validator.requireDate(date, "Date");
        checkStudentConflicts(s, cleanDate, slot);
        if (countBooked(room.getRoomId(), cleanDate, slot) < room.getCapacity()) {
            throw new InvalidInputException(room.getRoomId() + " still has a free seat in this slot. Please book it directly.");
        }
        Booking b = new Booking(nextBookingId(), s.getId(), FileManager.today(),
                room.getRoomId(), cleanDate, slot, Booking.WAITLISTED);
        addBooking(b);
        save();
        return b;
    }

    /**
     * Finds a booking's place in its waitlist. The queue is the WAITLISTED bookings of the same
     * room, date and slot in array order.
     * @param bookingId booking ID
     * @return 1 for the first in line, 2 for the second, ...; 0 when the booking is not WAITLISTED
     */
    public int getWaitlistPosition(String bookingId) {
        int index = indexOfBooking(FileManager.clean(bookingId).toUpperCase());
        if (index < 0 || !bookings[index].getStatus().equals(Booking.WAITLISTED)) {
            return 0;
        }
        Booking target = bookings[index];
        int position = 1;
        for (int i = 0; i < index; i++) {
            if (bookings[i].getStatus().equals(Booking.WAITLISTED) && sameSlot(bookings[i], target)) {
                position++;
            }
        }
        return position;
    }

    /**
     * Cancels one of the student's own BOOKED or WAITLISTED bookings (the record stays, only the
     * status changes). When a BOOKED seat is freed, the first WAITLISTED booking of the same room,
     * date and slot (array order) becomes BOOKED automatically.
     * @param s the student
     * @param bookingId booking ID
     * @return the booking that was promoted from the waitlist, or null when nobody was promoted
     * @throws InvalidInputException when the booking does not exist or belongs to someone else
     * @throws InvalidStatusException when the booking is already CANCELLED
     */
    public Booking cancel(Student s, String bookingId) throws InvalidInputException, InvalidStatusException {
        if (s == null) {
            throw new InvalidInputException("Only a logged-in student can cancel a booking.");
        }
        String id = Validator.requireText(bookingId, "Booking ID").toUpperCase();
        Booking b = findBooking(id);
        if (b == null) {
            throw new InvalidInputException("Booking " + id + " does not exist.");
        }
        if (!b.getOwnerId().equals(s.getId())) {
            throw new InvalidInputException("Booking " + id + " is not yours, so you cannot cancel it.");
        }
        if (!b.isActive()) {
            throw new InvalidStatusException("Booking " + id + " is already " + b.getStatus() + ".");
        }
        boolean wasBooked = b.getStatus().equals(Booking.BOOKED);
        b.setStatus(Booking.CANCELLED);
        Booking promoted = null;
        if (wasBooked) {
            promoted = promoteWaitlist(b.getRoomId(), b.getDate(), b.getSlot());
        }
        save();
        return promoted;
    }

    /**
     * Fills free seats of one room/date/slot from its waitlist, first come first served
     * (array order = joining order). Does not save; the caller saves.
     * @param roomId room ID
     * @param date booking date (yyyy-MM-dd)
     * @param slot slot number 1-7
     * @return the first booking that was promoted, or null when nobody was promoted
     */
    private Booking promoteWaitlist(String roomId, String date, int slot) {
        StudyRoom room = findRoom(roomId);
        Booking first = null;
        for (int i = 0; i < bookingCount; i++) {
            Booking w = bookings[i];
            boolean seatFree = room == null || countBooked(roomId, date, slot) < room.getCapacity();
            if (!seatFree) {
                break;
            }
            if (w.getStatus().equals(Booking.WAITLISTED) && w.getRoomId().equals(roomId)
                    && w.getDate().equals(date) && w.getSlot() == slot) {
                w.setStatus(Booking.BOOKED);
                if (first == null) {
                    first = w;
                }
            }
        }
        return first;
    }

    /**
     * @param studentId matric number
     * @return every booking of that student (all statuses) in the order they were made
     */
    public Booking[] getBookingsOf(String studentId) {
        int n = 0;
        for (int i = 0; i < bookingCount; i++) {
            if (bookings[i].getOwnerId().equals(studentId)) {
                n++;
            }
        }
        Booking[] result = new Booking[n];
        int k = 0;
        for (int i = 0; i < bookingCount; i++) {
            if (bookings[i].getOwnerId().equals(studentId)) {
                result[k++] = bookings[i];
            }
        }
        return result;
    }

    /**
     * Usage rate of a room on one day = BOOKED bookings that day / (capacity x 7 slots).
     * @param roomId room ID
     * @param date date (yyyy-MM-dd)
     * @return a number from 0.0 to 1.0 (0 when the room does not exist)
     */
    public double getUsageRate(String roomId, String date) {
        StudyRoom room = findRoom(roomId);
        if (room == null || room.getCapacity() <= 0) {
            return 0;
        }
        int booked = 0;
        for (int i = 0; i < bookingCount; i++) {
            Booking b = bookings[i];
            if (b.getStatus().equals(Booking.BOOKED) && b.getRoomId().equals(room.getRoomId())
                    && b.getDate().equals(date)) {
                booked++;
            }
        }
        return (double) booked / (room.getCapacity() * SLOT_TIMES.length);
    }

    // ------------------------------------------------------------------ admin

    /**
     * Adds a new OPEN room with the next free ID (R01, R02, ...) and saves.
     * @param name room name
     * @param location building and level
     * @param capacity seats per slot, 1-100
     * @return the new room
     * @throws InvalidInputException when a field is empty or the capacity is out of range
     */
    public StudyRoom addRoom(String name, String location, int capacity) throws InvalidInputException {
        String cleanName = Validator.requireText(name, "Name");
        String cleanLocation = Validator.requireText(location, "Location");
        checkCapacity(capacity);
        // Also count room IDs used by old bookings, so a deleted room's ID is never reused.
        int max = 0;
        for (int i = 0; i < roomCount; i++) {
            int n = FileManager.numberPart(rooms[i].getRoomId());
            if (n > max) {
                max = n;
            }
        }
        for (int i = 0; i < bookingCount; i++) {
            int n = FileManager.numberPart(bookings[i].getRoomId());
            if (n > max) {
                max = n;
            }
        }
        StudyRoom r = new StudyRoom(FileManager.formatId("R", max + 1, 2), cleanName, cleanLocation,
                capacity, StudyRoom.OPEN);
        addRoomToArray(r);
        save();
        return r;
    }

    /**
     * Changes every field of a room and saves.
     * @param roomId room ID
     * @param name new name
     * @param location new location
     * @param capacity new capacity, 1-100
     * @param status OPEN or CLOSED (any letter case)
     * @throws InvalidInputException when the room does not exist or a field is invalid
     */
    public void updateRoom(String roomId, String name, String location, int capacity, String status)
            throws InvalidInputException {
        StudyRoom room = requireRoom(roomId);
        String cleanName = Validator.requireText(name, "Name");
        String cleanLocation = Validator.requireText(location, "Location");
        checkCapacity(capacity);
        String cleanStatus = Validator.requireOneOf(status, StudyRoom.STATUSES, "Status");
        room.setName(cleanName);
        room.setLocation(cleanLocation);
        room.setCapacity(capacity);
        room.setStatus(cleanStatus);
        // A larger capacity frees seats: give them to the waitlist first, for today and later.
        LocalDate today = LocalDate.parse(FileManager.today());
        for (int i = 0; i < bookingCount; i++) {
            Booking w = bookings[i];
            if (w.getStatus().equals(Booking.WAITLISTED) && w.getRoomId().equals(room.getRoomId())
                    && !LocalDate.parse(w.getDate()).isBefore(today)) {
                promoteWaitlist(w.getRoomId(), w.getDate(), w.getSlot());
            }
        }
        save();
    }

    /**
     * Deletes a room and saves. A room with BOOKED or WAITLISTED bookings dated today or later
     * cannot be deleted (it can be set to CLOSED instead). Old bookings keep the room ID.
     * @param roomId room ID
     * @throws InvalidInputException when the room does not exist
     * @throws InvalidStatusException when the room still has current or future bookings
     */
    public void deleteRoom(String roomId) throws InvalidInputException, InvalidStatusException {
        StudyRoom room = requireRoom(roomId);
        LocalDate today = LocalDate.parse(FileManager.today());
        int future = 0;
        for (int i = 0; i < bookingCount; i++) {
            Booking b = bookings[i];
            if (b.isActive() && b.getRoomId().equals(room.getRoomId())
                    && !LocalDate.parse(b.getDate()).isBefore(today)) {
                future++;
            }
        }
        if (future > 0) {
            throw new InvalidStatusException(room.getRoomId() + " still has " + future
                    + " booking(s) or waitlist entries from today onwards. Set it to CLOSED instead.");
        }
        for (int i = 0; i < roomCount; i++) {
            if (rooms[i] == room) {
                removeRoomAt(i);
                break;
            }
        }
        save();
    }

    // ------------------------------------------------------------------ records / report

    /**
     * @param studentId matric number
     * @return the student's bookings as CampusRecord objects (used by My Records)
     */
    public CampusRecord[] getRecordsOf(String studentId) {
        Booking[] mine = getBookingsOf(studentId);
        CampusRecord[] result = new CampusRecord[mine.length];
        for (int i = 0; i < mine.length; i++) {
            result[i] = mine[i];
        }
        return result;
    }

    /**
     * Builds the StudySpace report: BOOKED / WAITLISTED / CANCELLED counts of every room
     * and today's usage rate.
     * @return the report text
     */
    public String buildReport() {
        String today = FileManager.today();
        StringBuilder sb = new StringBuilder();
        sb.append("StudySpace report (usage rate = BOOKED seats today / (capacity x 7 slots))\n");
        sb.append("Rooms: ").append(roomCount).append(", bookings on record: ").append(bookingCount).append('\n');
        sb.append('\n');
        sb.append(String.format("%-5s %-36s %-8s %6s %10s %9s %12s%n",
                "Room", "Name", "Status", "BOOKED", "WAITLISTED", "CANCELLED", "Usage today"));
        int totalBooked = 0;
        int totalWait = 0;
        int totalCancelled = 0;
        for (int r = 0; r < roomCount; r++) {
            StudyRoom room = rooms[r];
            int booked = 0;
            int wait = 0;
            int cancelled = 0;
            for (int i = 0; i < bookingCount; i++) {
                if (!bookings[i].getRoomId().equals(room.getRoomId())) {
                    continue;
                }
                String st = bookings[i].getStatus();
                if (st.equals(Booking.BOOKED)) {
                    booked++;
                } else if (st.equals(Booking.WAITLISTED)) {
                    wait++;
                } else {
                    cancelled++;
                }
            }
            totalBooked += booked;
            totalWait += wait;
            totalCancelled += cancelled;
            sb.append(String.format("%-5s %-36s %-8s %6d %10d %9d %11.1f%%%n",
                    room.getRoomId(), room.getName(), room.getStatus(), booked, wait, cancelled,
                    getUsageRate(room.getRoomId(), today) * 100));
        }
        sb.append(String.format("%-5s %-36s %-8s %6d %10d %9d%n",
                "All", "(rooms listed above)", "", totalBooked, totalWait, totalCancelled));
        sb.append("Today is ").append(today).append('.');
        return sb.toString();
    }

    // ------------------------------------------------------------------ private helpers

    /**
     * Check 1 of book(): student present, room exists and is OPEN, date valid and within
     * today..today+MAX_DAYS_AHEAD, slot 1-7.
     * @return the room
     */
    private StudyRoom checkRoomDateSlot(Student s, String roomId, String date, int slot) throws InvalidInputException {
        if (s == null) {
            throw new InvalidInputException("Only a logged-in student can book a room.");
        }
        StudyRoom room = requireRoom(roomId);
        if (!room.isOpen()) {
            throw new InvalidInputException(room.getRoomId() + " is CLOSED and cannot be booked.");
        }
        String cleanDate = Validator.requireDate(date, "Date");
        LocalDate d = LocalDate.parse(cleanDate);
        LocalDate today = LocalDate.parse(FileManager.today());
        LocalDate last = today.plusDays(MAX_DAYS_AHEAD);
        if (d.isBefore(today)) {
            throw new InvalidInputException("Date " + cleanDate + " is in the past. Choose a date from "
                    + today + " to " + last + ".");
        }
        if (d.isAfter(last)) {
            throw new InvalidInputException("Date " + cleanDate + " is too far ahead. You can book up to "
                    + MAX_DAYS_AHEAD + " days ahead (until " + last + ").");
        }
        if (slot < 1 || slot > SLOT_TIMES.length) {
            throw new InvalidInputException("Slot must be between 1 and " + SLOT_TIMES.length + ".");
        }
        return room;
    }

    /** Checks 2 and 3 of book(): same-slot clash and the daily limit. */
    private void checkStudentConflicts(Student s, String date, int slot) throws BookingConflictException {
        int activeThatDay = 0;
        for (int i = 0; i < bookingCount; i++) {
            Booking b = bookings[i];
            if (b.isActive() && b.getOwnerId().equals(s.getId()) && b.getDate().equals(date)
                    && b.getSlot() == slot) {
                throw new BookingConflictException("You already have booking " + b.getId()
                        + " in this time slot: " + b.getSummary() + ".");
            }
        }
        for (int i = 0; i < bookingCount; i++) {
            Booking b = bookings[i];
            if (b.isActive() && b.getOwnerId().equals(s.getId()) && b.getDate().equals(date)) {
                activeThatDay++;
            }
        }
        if (activeThatDay >= MAX_ACTIVE_PER_DAY) {
            throw new BookingConflictException("You already have " + activeThatDay
                    + " bookings/waitlist entries on " + date + " (limit " + MAX_ACTIVE_PER_DAY + " per day).");
        }
    }

    /** @return true when two bookings are for the same room, date and slot */
    private boolean sameSlot(Booking a, Booking b) {
        return a.getRoomId().equals(b.getRoomId()) && a.getDate().equals(b.getDate()) && a.getSlot() == b.getSlot();
    }

    /** Throws InvalidInputException when the capacity is outside 1-100. */
    private void checkCapacity(int capacity) throws InvalidInputException {
        if (capacity < MIN_CAPACITY || capacity > MAX_CAPACITY) {
            throw new InvalidInputException("Capacity must be between " + MIN_CAPACITY + " and " + MAX_CAPACITY + ".");
        }
    }

    /** @return the room with this ID (case-insensitive input), never null */
    private StudyRoom requireRoom(String roomId) throws InvalidInputException {
        String id = Validator.requireText(roomId, "Room ID").toUpperCase();
        StudyRoom room = findRoom(id);
        if (room == null) {
            throw new InvalidInputException("Room " + id + " does not exist.");
        }
        return room;
    }

    /** @return the room with exactly this ID, or null */
    private StudyRoom findRoom(String roomId) {
        for (int i = 0; i < roomCount; i++) {
            if (rooms[i].getRoomId().equals(roomId)) {
                return rooms[i];
            }
        }
        return null;
    }

    /** @return the index of the booking with this ID, or -1 */
    private int indexOfBooking(String bookingId) {
        for (int i = 0; i < bookingCount; i++) {
            if (bookings[i].getId().equals(bookingId)) {
                return i;
            }
        }
        return -1;
    }

    /** @return the booking with this ID, or null */
    private Booking findBooking(String bookingId) {
        int i = indexOfBooking(bookingId);
        return i < 0 ? null : bookings[i];
    }

    /** @return the next booking ID: highest existing number + 1, e.g. B007 */
    private String nextBookingId() {
        int max = 0;
        for (int i = 0; i < bookingCount; i++) {
            int n = FileManager.numberPart(bookings[i].getId());
            if (n > max) {
                max = n;
            }
        }
        return FileManager.formatId("B", max + 1, 3);
    }

    /** Adds a booking at the end, doubling the array when it is full. */
    private void addBooking(Booking b) {
        if (bookingCount == bookings.length) {
            Booking[] bigger = new Booking[bookings.length * 2];
            for (int i = 0; i < bookingCount; i++) {
                bigger[i] = bookings[i];
            }
            bookings = bigger;
        }
        bookings[bookingCount] = b;
        bookingCount++;
    }

    /** Adds a room at the end, doubling the array when it is full. */
    private void addRoomToArray(StudyRoom r) {
        if (roomCount == rooms.length) {
            StudyRoom[] bigger = new StudyRoom[rooms.length * 2];
            for (int i = 0; i < roomCount; i++) {
                bigger[i] = rooms[i];
            }
            rooms = bigger;
        }
        rooms[roomCount] = r;
        roomCount++;
    }

    /** Removes the room at index by shifting the rest to the left. */
    private void removeRoomAt(int index) {
        for (int i = index; i < roomCount - 1; i++) {
            rooms[i] = rooms[i + 1];
        }
        rooms[roomCount - 1] = null;
        roomCount--;
    }
}
