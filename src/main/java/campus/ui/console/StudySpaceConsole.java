package campus.ui.console;

import campus.CampusSystem;
import campus.exception.CampusException;
import campus.exception.InvalidInputException;
import campus.exception.RoomFullException;
import campus.model.Admin;
import campus.model.Booking;
import campus.model.Student;
import campus.model.StudyRoom;
import campus.model.User;
import campus.service.StudySpaceService;
import campus.util.FileManager;
import campus.util.Validator;
import java.util.Scanner;

/**
 * Text menu of the StudySpace module (study room booking).
 * Students list rooms and free seats, book (and join the waitlist when a slot is full),
 * view their bookings with waitlist positions and cancel. Admins manage rooms,
 * check the usage rate of a day and export the report.
 */
public class StudySpaceConsole {
    private final CampusSystem system;
    private final StudySpaceService study;
    private final Scanner sc;

    /**
     * @param system the shared backend
     * @param sc the one Scanner used by the whole text menu
     */
    public StudySpaceConsole(CampusSystem system, Scanner sc) {
        this.system = system;
        this.study = system.getStudy();
        this.sc = sc;
    }

    /**
     * Shows the student menu or the admin menu until the user chooses 0 = Back.
     * @param user the logged-in user
     */
    public void run(User user) {
        if (user instanceof Admin) {
            adminMenu();
        } else if (user instanceof Student) {
            studentMenu((Student) user);
        }
    }

    // ------------------------------------------------------------------ student

    /** Student menu loop. */
    private void studentMenu(Student s) {
        while (true) {
            ConsoleIO.title("StudySpace - Study Room Booking");
            System.out.println("1. List rooms & free seats per slot");
            System.out.println("2. Book a room");
            System.out.println("3. My bookings");
            System.out.println("4. Cancel a booking");
            System.out.println("0. Back");
            int choice = ConsoleIO.readMenuChoice(sc, "Choose: ", 0, 4);
            if (choice == 0) {
                return;
            }
            try {
                switch (choice) {
                    case 1:
                        listRoomsWithSlots(readDate("Date (yyyy-MM-dd, Enter = today): "));
                        break;
                    case 2:
                        bookRoom(s);
                        break;
                    case 3:
                        showMyBookings(s);
                        break;
                    default:
                        cancelBooking(s);
                        break;
                }
            } catch (CampusException e) {
                System.out.println("Error: " + e.getMessage());
            }
        }
    }

    /**
     * Books a seat: the student picks the date and the time slot, then chooses a room from a numbered
     * list that shows the free seats of every open room for that slot (no room IDs to remember).
     * When the chosen room is full, the waitlist is offered.
     */
    private void bookRoom(Student s) throws CampusException {
        StudyRoom[] all = study.getRooms();
        int open = 0;
        for (int i = 0; i < all.length; i++) {
            if (all[i].isOpen()) {
                open++;
            }
        }
        if (open == 0) {
            System.out.println("No study room is open for booking right now, so nothing can be booked.");
            return;
        }
        String date = askBookingDate();
        printSlots();
        int slot = askBookingSlot();

        StudyRoom[] rooms = new StudyRoom[open];
        String[] labels = new String[open];
        int n = 0;
        for (int i = 0; i < all.length; i++) {
            if (all[i].isOpen()) {
                StudyRoom r = all[i];
                int free = r.getCapacity() - study.countBooked(r.getRoomId(), date, slot);
                rooms[n] = r;
                labels[n] = r.getName() + " (" + r.getLocation() + ") - "
                        + (free > 0 ? free + " of " + r.getCapacity() + " seats free" : "FULL, waitlist only");
                n++;
            }
        }
        ConsoleIO.title("Rooms on " + date + " " + StudySpaceService.SLOT_TIMES[slot - 1]);
        int k = ConsoleIO.pick(sc, labels, "Choose a room");
        if (k < 0) {
            System.out.println("Nothing was booked.");
            return;
        }
        String roomId = rooms[k].getRoomId();
        try {
            Booking b = study.book(s, roomId, date, slot);
            System.out.println("Booked! " + b.getId() + ": " + rooms[k].getName() + ", " + date + " "
                    + b.getSlotTime());
        } catch (RoomFullException e) {
            System.out.println(rooms[k].getName() + " is full at that time.");
            if (ConsoleIO.confirm(sc, "Join the waitlist?")) {
                Booking w = study.joinWaitlist(s, roomId, date, slot);
                System.out.println("You joined the waitlist: " + w.getId() + ": " + w.getSummary());
                System.out.println("Your waitlist position: " + study.getWaitlistPosition(w.getId())
                        + ". You will get the seat automatically when someone cancels.");
            } else {
                System.out.println("Nothing was booked.");
            }
        }
    }

    /**
     * Reads the booking date, re-asking the same prompt on invalid input instead of
     * aborting the booking flow. An empty line means today.
     * @return a valid yyyy-MM-dd date
     */
    private String askBookingDate() {
        while (true) {
            String text = ConsoleIO.readLine(sc, "Date (yyyy-MM-dd, Enter = today, up to "
                    + StudySpaceService.MAX_DAYS_AHEAD + " days ahead): ");
            try {
                return text.isEmpty() ? FileManager.today() : Validator.requireDate(text, "Date");
            } catch (InvalidInputException e) {
                System.out.println("Error: " + e.getMessage());
            }
        }
    }

    /**
     * Reads the booking slot number, re-asking the same prompt on invalid input
     * instead of aborting the booking flow.
     * @return the slot number (1-7)
     */
    private int askBookingSlot() {
        while (true) {
            String text = ConsoleIO.readLine(sc, "Slot (1-7): ");
            try {
                return Validator.requireInt(text, 1, StudySpaceService.SLOT_TIMES.length, "Slot");
            } catch (InvalidInputException e) {
                System.out.println("Error: " + e.getMessage());
            }
        }
    }

    /** Prints the student's bookings with the waitlist position of WAITLISTED ones. */
    private void showMyBookings(Student s) {
        ConsoleIO.title("My Bookings");
        Booking[] mine = study.getBookingsOf(s.getId());
        if (mine.length == 0) {
            System.out.println("You have no bookings yet.");
            return;
        }
        System.out.printf("%-6s %-5s %-10s %-4s %-11s %-10s %s%n",
                "ID", "Room", "Date", "Slot", "Time", "Status", "Waitlist");
        for (int i = 0; i < mine.length; i++) {
            Booking b = mine[i];
            int pos = study.getWaitlistPosition(b.getId());
            System.out.printf("%-6s %-5s %-10s %-4d %-11s %-10s %s%n",
                    b.getId(), b.getRoomId(), b.getDate(), b.getSlot(), b.getSlotTime(), b.getStatus(),
                    pos > 0 ? "#" + pos : "-");
        }
    }

    /**
     * Cancels one of the student's current bookings, chosen from a numbered list, and reports any
     * automatic promotion. When the student has nothing to cancel, no ID is asked.
     */
    private void cancelBooking(Student s) throws CampusException {
        Booking[] mine = study.getBookingsOf(s.getId());
        String today = FileManager.today();
        int count = 0;
        for (int i = 0; i < mine.length; i++) {
            if (mine[i].isActive() && mine[i].getDate().compareTo(today) >= 0) {
                count++;
            }
        }
        if (count == 0) {
            System.out.println("You have no bookings or waitlist places to cancel.");
            return;
        }
        Booking[] active = new Booking[count];
        String[] labels = new String[count];
        int n = 0;
        for (int i = 0; i < mine.length; i++) {
            Booking b = mine[i];
            if (b.isActive() && b.getDate().compareTo(today) >= 0) {
                active[n] = b;
                StudyRoom r = findRoom(b.getRoomId());
                labels[n] = (r == null ? b.getRoomId() : r.getName()) + ", " + b.getDate() + " " + b.getSlotTime()
                        + " (" + b.getStatus() + ")";
                n++;
            }
        }
        ConsoleIO.title("Cancel a booking");
        int k = ConsoleIO.pick(sc, labels, "Booking to cancel");
        if (k < 0) {
            System.out.println("Nothing was changed.");
            return;
        }
        String id = active[k].getId();
        if (!ConsoleIO.confirm(sc, "Cancel " + labels[k] + "?")) {
            System.out.println("Nothing was changed.");
            return;
        }
        Booking promoted = study.cancel(s, id);
        System.out.println("Booking " + id.toUpperCase() + " cancelled.");
        if (promoted != null) {
            System.out.println("The seat went to the first student on the waitlist: "
                    + describeStudent(promoted.getOwnerId()) + " (" + promoted.getId() + " is now BOOKED).");
        }
    }

    // ------------------------------------------------------------------ admin

    /** Admin menu loop. */
    private void adminMenu() {
        while (true) {
            ConsoleIO.title("StudySpace - Room Management");
            System.out.println("1. List rooms");
            System.out.println("2. Add room");
            System.out.println("3. Update room");
            System.out.println("4. Delete room");
            System.out.println("5. Usage rate of a day");
            System.out.println("6. Export report");
            System.out.println("0. Back");
            int choice = ConsoleIO.readMenuChoice(sc, "Choose: ", 0, 6);
            if (choice == 0) {
                return;
            }
            try {
                switch (choice) {
                    case 1:
                        printRooms();
                        break;
                    case 2:
                        addRoom();
                        break;
                    case 3:
                        updateRoom();
                        break;
                    case 4:
                        deleteRoom();
                        break;
                    case 5:
                        listRoomsWithSlots(readDate("Date (yyyy-MM-dd, Enter = today): "));
                        break;
                    default:
                        exportReport();
                        break;
                }
            } catch (CampusException e) {
                System.out.println("Error: " + e.getMessage());
            }
        }
    }

    /** Asks for the fields of a new room and adds it. */
    private void addRoom() throws CampusException {
        String name = ConsoleIO.readLine(sc, "Room name: ");
        String location = ConsoleIO.readLine(sc, "Location: ");
        int capacity = Validator.requireInt(ConsoleIO.readLine(sc, "Capacity (1-100): "), 1, 100, "Capacity");
        StudyRoom r = study.addRoom(name, location, capacity);
        System.out.println("Room added: " + r);
    }

    /** Updates a room; pressing Enter keeps the current value of a field. */
    private void updateRoom() throws CampusException {
        printRooms();
        String id = ConsoleIO.readLine(sc, "Room ID to update: ");
        StudyRoom room = findRoom(id);
        if (room == null) {
            System.out.println("Error: Room " + id + " does not exist.");
            return;
        }
        System.out.println("Press Enter to keep the current value.");
        String name = ConsoleIO.readLine(sc, "Name [" + room.getName() + "]: ");
        String location = ConsoleIO.readLine(sc, "Location [" + room.getLocation() + "]: ");
        String cap = ConsoleIO.readLine(sc, "Capacity 1-100 [" + room.getCapacity() + "]: ");
        String status = ConsoleIO.readLine(sc, "Status OPEN/CLOSED [" + room.getStatus() + "]: ");
        int capacity = cap.isEmpty() ? room.getCapacity() : Validator.requireInt(cap, 1, 100, "Capacity");
        study.updateRoom(room.getRoomId(),
                name.isEmpty() ? room.getName() : name,
                location.isEmpty() ? room.getLocation() : location,
                capacity,
                status.isEmpty() ? room.getStatus() : status);
        System.out.println("Room updated: " + room);
    }

    /** Deletes a room after confirmation. */
    private void deleteRoom() throws CampusException {
        printRooms();
        String id = ConsoleIO.readLine(sc, "Room ID to delete: ");
        boolean exists = false;
        StudyRoom[] all = study.getRooms();
        for (int i = 0; i < all.length; i++) {
            if (all[i].getRoomId().equalsIgnoreCase(id.trim())) {
                exists = true;
            }
        }
        if (!exists) {
            System.out.println("Error: Room " + id + " does not exist.");
            return;
        }
        if (!ConsoleIO.confirm(sc, "Delete room " + id + "?")) {
            System.out.println("Nothing was changed.");
            return;
        }
        study.deleteRoom(id);
        System.out.println("Room " + id.toUpperCase() + " deleted.");
    }

    /** Writes reports/report_studyspace_<today>.txt and prints the report. */
    private void exportReport() {
        String report = study.buildReport();
        String path = FileManager.writeReport("studyspace", report);
        System.out.println(report);
        if (path == null) {
            System.out.println("Error: the report file could not be written.");
        } else {
            System.out.println("Report saved to " + path);
        }
    }

    // ------------------------------------------------------------------ shared helpers

    /** Prints every room in one line each. */
    private void printRooms() {
        StudyRoom[] rooms = study.getRooms();
        ConsoleIO.title("Study Rooms");
        if (rooms.length == 0) {
            System.out.println("No rooms yet.");
            return;
        }
        System.out.printf("%-4s %-36s %-26s %-4s %s%n", "ID", "Name", "Location", "Cap", "Status");
        for (int i = 0; i < rooms.length; i++) {
            StudyRoom r = rooms[i];
            System.out.printf("%-4s %-36s %-26s %-4d %s%n",
                    r.getRoomId(), r.getName(), r.getLocation(), r.getCapacity(), r.getStatus());
        }
    }

    /** Prints the slot numbers with their times. */
    private void printSlots() {
        String line = "Slots:";
        for (int i = 0; i < StudySpaceService.SLOT_TIMES.length; i++) {
            line += "  " + (i + 1) + "=" + StudySpaceService.SLOT_TIMES[i];
        }
        System.out.println(line);
    }

    /**
     * Prints, for every room, the free seats in each slot of a date and the usage rate of that day.
     * @param date a valid yyyy-MM-dd date
     */
    private void listRoomsWithSlots(String date) {
        StudyRoom[] rooms = study.getRooms();
        ConsoleIO.title("Rooms on " + date + " (free seats / capacity per slot)");
        if (rooms.length == 0) {
            System.out.println("No rooms yet.");
            return;
        }
        String header = String.format("%-4s %-36s %-7s", "ID", "Name", "Status");
        for (int k = 1; k <= StudySpaceService.SLOT_TIMES.length; k++) {
            header += String.format(" %-7s", "S" + k + " " + StudySpaceService.SLOT_TIMES[k - 1].substring(0, 2));
        }
        System.out.println(header + "  Usage");
        for (int i = 0; i < rooms.length; i++) {
            StudyRoom r = rooms[i];
            String line = String.format("%-4s %-36s %-7s", r.getRoomId(), r.getName(), r.getStatus());
            for (int k = 1; k <= StudySpaceService.SLOT_TIMES.length; k++) {
                int free = r.getCapacity() - study.countBooked(r.getRoomId(), date, k);
                if (free < 0) {
                    free = 0;
                }
                line += String.format(" %-7s", free + "/" + r.getCapacity());
            }
            line += String.format("  %.1f%%", study.getUsageRate(r.getRoomId(), date) * 100);
            System.out.println(line);
        }
        printSlots();
    }

    /**
     * Reads a date, using today when the line is empty.
     * @return a valid yyyy-MM-dd date
     */
    private String readDate(String prompt) throws CampusException {
        String text = ConsoleIO.readLine(sc, prompt);
        if (text.isEmpty()) {
            return FileManager.today();
        }
        return Validator.requireDate(text, "Date");
    }

    /** @return the room with this ID (any letter case), or null */
    private StudyRoom findRoom(String id) {
        StudyRoom[] rooms = study.getRooms();
        for (int i = 0; i < rooms.length; i++) {
            if (rooms[i].getRoomId().equalsIgnoreCase(id.trim())) {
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
