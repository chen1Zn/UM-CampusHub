package campus.ui.console;

import campus.CampusSystem;
import campus.exception.CampusException;
import campus.exception.InvalidInputException;
import campus.model.Admin;
import campus.model.RepairTicket;
import campus.model.Student;
import campus.model.User;
import campus.service.CampusFixService;
import campus.util.FileManager;
import campus.util.Validator;
import java.util.Scanner;

/**
 * Text menu of the CampusFix (hostel repair) module.
 * Students submit tickets, view their tickets and rate finished repairs;
 * admins list and filter tickets, move them forward and export a report.
 */
public class CampusFixConsole {
    private final CampusSystem system;
    private final Scanner sc;

    /**
     * @param system the shared backend
     * @param sc the one Scanner used by the whole text menu
     */
    public CampusFixConsole(CampusSystem system, Scanner sc) {
        this.system = system;
        this.sc = sc;
    }

    /**
     * Shows the student menu or the admin menu until the user chooses 0 (Back).
     * @param user the logged-in user
     */
    public void run(User user) {
        if (user instanceof Admin) {
            adminMenu();
        } else if (user instanceof Student) {
            studentMenu((Student) user);
        }
    }

    /** Menu for students: Submit / My tickets / Rate a ticket. */
    private void studentMenu(Student s) {
        CampusFixService fix = system.getFix();
        while (true) {
            ConsoleIO.title("CampusFix - Hostel Repairs");
            System.out.println("1. Submit a repair ticket");
            System.out.println("2. My tickets");
            System.out.println("3. Rate a finished ticket");
            System.out.println("0. Back");
            int choice = ConsoleIO.readMenuChoice(sc, "Choose: ", 0, 3);
            if (choice == 0) {
                return;
            }
            try {
                if (choice == 1) {
                    submit(s);
                } else if (choice == 2) {
                    ConsoleIO.title("My Repair Tickets");
                    printTickets(fix.getTicketsOf(s.getId()), false);
                } else {
                    rateTicket(s);
                }
            } catch (CampusException e) {
                System.out.println("Error: " + e.getMessage());
            }
        }
    }

    /** Menu for admins: List all / Filter by status / Update status / Export report. */
    private void adminMenu() {
        CampusFixService fix = system.getFix();
        while (true) {
            ConsoleIO.title("CampusFix - Repair Tickets (Admin)");
            System.out.println("1. List all tickets");
            System.out.println("2. Filter by status");
            System.out.println("3. Update status");
            System.out.println("4. Export report");
            System.out.println("0. Back");
            int choice = ConsoleIO.readMenuChoice(sc, "Choose: ", 0, 4);
            if (choice == 0) {
                return;
            }
            try {
                if (choice == 1) {
                    ConsoleIO.title("All Repair Tickets");
                    printTickets(fix.getAllTickets(), true);
                } else if (choice == 2) {
                    filterByStatus();
                } else if (choice == 3) {
                    updateTicket();
                } else {
                    String path = FileManager.writeReport("campusfix", fix.buildReport());
                    if (path == null) {
                        System.out.println("Error: the report could not be written.");
                    } else {
                        System.out.println("Report written to " + path);
                        System.out.println(fix.buildReport());
                    }
                }
            } catch (CampusException e) {
                System.out.println("Error: " + e.getMessage());
            }
        }
    }

    /** Lets the student rate one of their finished, not yet rated tickets, chosen from a numbered list. */
    private void rateTicket(Student s) throws CampusException {
        RepairTicket[] mine = system.getFix().getTicketsOf(s.getId());
        RepairTicket[] done = new RepairTicket[mine.length];
        String[] labels = new String[mine.length];
        int n = 0;
        for (int i = 0; i < mine.length; i++) {
            if ("DONE".equals(mine[i].getStatus()) && !mine[i].isRated()) {
                done[n] = mine[i];
                labels[n] = mine[i].getCategory() + " at " + mine[i].getHostel() + " " + mine[i].getRoomNo()
                        + ": " + mine[i].getDescription();
                n++;
            }
        }
        if (n == 0) {
            System.out.println("You have no finished repairs waiting for a rating.");
            return;
        }
        String[] shown = new String[n];
        for (int i = 0; i < n; i++) {
            shown[i] = labels[i];
        }
        ConsoleIO.title("Finished repairs to rate");
        int k = ConsoleIO.pick(sc, shown, "Repair to rate");
        if (k < 0) {
            return;
        }
        String value = ConsoleIO.readLine(sc, "Rating (1-5): ");
        system.getFix().rate(s, done[k].getId(), parseRating(value));
        System.out.println("Thank you! Your rating has been saved.");
    }

    /**
     * Admin: chooses an unfinished ticket from a numbered list and moves it one step forward
     * (PENDING -> IN_PROGRESS -> DONE), with an optional note for the student.
     * This is how a student's ticket reaches the hostel office.
     */
    private void updateTicket() throws CampusException {
        CampusFixService fix = system.getFix();
        RepairTicket[] all = fix.getAllTickets();
        RepairTicket[] open = new RepairTicket[all.length];
        String[] labels = new String[all.length];
        int n = 0;
        for (int i = 0; i < all.length; i++) {
            if (!"DONE".equals(all[i].getStatus())) {
                open[n] = all[i];
                labels[n] = "[" + all[i].getStatus() + "] " + all[i].getCategory() + " at " + all[i].getHostel() + " "
                        + all[i].getRoomNo() + " (student " + all[i].getOwnerId() + "): " + all[i].getDescription();
                n++;
            }
        }
        if (n == 0) {
            System.out.println("Every ticket is DONE. Nothing to update.");
            return;
        }
        String[] shown = new String[n];
        for (int i = 0; i < n; i++) {
            shown[i] = labels[i];
        }
        ConsoleIO.title("Unfinished repair tickets");
        int k = ConsoleIO.pick(sc, shown, "Ticket to update");
        if (k < 0) {
            return;
        }
        RepairTicket t = open[k];
        String next = "PENDING".equals(t.getStatus()) ? "IN_PROGRESS" : "DONE";
        if (!ConsoleIO.confirm(sc, "Move " + t.getId() + " from " + t.getStatus() + " to " + next + "?")) {
            System.out.println("Nothing was changed.");
            return;
        }
        String note = ConsoleIO.readLine(sc, "Note for the student (Enter to keep the current note): ");
        fix.updateStatus(t.getId(), next, note);
        System.out.println("Ticket " + t.getId() + " is now " + next + ".");
    }

    /** Asks for the ticket fields and submits the ticket. */
    private void submit(Student s) throws CampusException {
        ConsoleIO.title("Submit a Repair Ticket");
        boolean hasCollege = !s.getHostel().equals(Validator.OFF_CAMPUS);
        String hostel = ConsoleIO.readLine(sc, "Residential college KK1-KK13"
                + (hasCollege ? " (Enter = " + s.getHostel() + ")" : "") + ": ");
        String room = ConsoleIO.readLine(sc, "Room number (e.g. B-203): ");
        String[] cats = CampusFixService.CATEGORIES;
        int c = ConsoleIO.pick(sc, cats, "Category");
        if (c < 0) {
            System.out.println("Nothing was submitted.");
            return;
        }
        String category = cats[c];
        String description = ConsoleIO.readLine(sc, "Describe the problem: ");
        RepairTicket t = system.getFix().submit(s, hostel, room, category, description);
        System.out.println("Ticket " + t.getId() + " submitted: " + t.getSummary());
    }

    /** Lets the admin choose a status and lists only those tickets. */
    private void filterByStatus() {
        String[] statuses = CampusFixService.STATUSES;
        for (int i = 0; i < statuses.length; i++) {
            System.out.println((i + 1) + ". " + statuses[i]);
        }
        int n = ConsoleIO.readMenuChoice(sc, "Status: ", 1, statuses.length);
        ConsoleIO.title("Tickets with status " + statuses[n - 1]);
        printTickets(system.getFix().getTicketsByStatus(statuses[n - 1]), true);
    }

    /**
     * Turns the typed rating into a number; the service checks the 1-5 range.
     * @throws InvalidInputException when the text is not a whole number
     */
    private int parseRating(String value) throws InvalidInputException {
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            throw new InvalidInputException("Rating must be a whole number from 1 to 5.");
        }
    }

    /**
     * Prints tickets as a simple table, followed by the description and admin note.
     * @param list tickets to print
     * @param showOwner true to include the owner's matric number (admin view)
     */
    private void printTickets(RepairTicket[] list, boolean showOwner) {
        if (list.length == 0) {
            System.out.println("No tickets found.");
            return;
        }
        for (int i = 0; i < list.length; i++) {
            RepairTicket t = list[i];
            String rating = t.isRated() ? t.getRating() + "/5" : "-";
            String owner = showOwner ? String.format("%-10s ", t.getOwnerId()) : "";
            System.out.printf("%-5s %s%-11s %-6s %-8s %-11s %-12s rating %s%n",
                    t.getId(), owner, t.getCreatedDate(), t.getHostel(), t.getRoomNo(),
                    t.getCategory(), t.getStatus(), rating);
            System.out.println("      Problem: " + t.getDescription());
            System.out.println("      Admin note: " + t.getAdminNote());
        }
    }
}
