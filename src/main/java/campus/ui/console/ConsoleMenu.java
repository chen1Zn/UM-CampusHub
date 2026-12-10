package campus.ui.console;

import campus.CampusSystem;
import campus.exception.CampusException;
import campus.model.Admin;
import campus.model.CampusRecord;
import campus.model.User;
import java.util.Scanner;

/**
 * Text-menu front end (Scanner). Handles login and registration, then shows
 * the student menu or the admin menu and hands each module to its own console class.
 */
public class ConsoleMenu {
    private final CampusSystem system;
    private final Scanner sc;

    /**
     * @param system the shared backend
     * @param sc the one Scanner used by the whole text menu
     */
    public ConsoleMenu(CampusSystem system, Scanner sc) {
        this.system = system;
        this.sc = sc;
    }

    /** Runs the main menu until the user chooses Exit. */
    public void run() {
        while (true) {
            ConsoleIO.title("UM Campus Service Platform");
            System.out.println("1. Login");
            System.out.println("2. Register (student)");
            System.out.println("0. Exit");
            int choice = ConsoleIO.readMenuChoice(sc, "Choose: ", 0, 2);
            if (choice == 0) {
                System.out.println("Goodbye!");
                return;
            }
            try {
                if (choice == 1) {
                    String id = ConsoleIO.readLine(sc, "Matric number / staff ID: ");
                    String pw = ConsoleIO.readLine(sc, "Password: ");
                    User user = system.getAuth().login(id, pw);
                    System.out.println(user.getWelcomeMessage());
                    if (user instanceof Admin) {
                        adminMenu(user);
                    } else {
                        studentMenu(user);
                    }
                } else {
                    String id = ConsoleIO.readLine(sc, "Matric number (8 digits): ");
                    String name = ConsoleIO.readLine(sc, "Full name: ");
                    String pw = ConsoleIO.readLine(sc, "Password (at least 4 characters): ");
                    String hostel = ConsoleIO.readLine(sc, "Residential college KK1-KK13, or OFF-CAMPUS: ");
                    system.getAuth().registerStudent(id, name, pw, hostel);
                    System.out.println("Registered. You can log in now.");
                }
            } catch (CampusException e) {
                System.out.println("Error: " + e.getMessage());
            }
        }
    }

    /** Menu for a logged-in student. */
    private void studentMenu(User user) {
        while (true) {
            ConsoleIO.title("Student Menu - " + user.getName());
            System.out.println("1. CampusFind (lost and found)");
            System.out.println("2. StudySpace (study room booking)");
            System.out.println("3. CampusFix (hostel repairs)");
            System.out.println("4. CampusDesk (places, routes, guides, AI assistant)");
            System.out.println("5. My Records");
            System.out.println("0. Logout");
            int choice = ConsoleIO.readMenuChoice(sc, "Choose: ", 0, 5);
            switch (choice) {
                case 1:
                    new CampusFindConsole(system, sc).run(user);
                    break;
                case 2:
                    new StudySpaceConsole(system, sc).run(user);
                    break;
                case 3:
                    new CampusFixConsole(system, sc).run(user);
                    break;
                case 4:
                    new CampusDeskConsole(system, sc).run(user);
                    break;
                case 5:
                    // F07 (spec 8.2): keep the menu alive if record listing throws.
                    try {
                        showMyRecords(user);
                    } catch (CampusException e) {
                        System.out.println("Error: " + e.getMessage());
                    }
                    break;
                default:
                    System.out.println("Logged out.");
                    return;
            }
        }
    }

    /** Menu for a logged-in admin. */
    private void adminMenu(User user) {
        while (true) {
            ConsoleIO.title("Admin Menu - " + user.getName());
            System.out.println("1. CampusFind (lost and found)");
            System.out.println("2. StudySpace (study rooms)");
            System.out.println("3. CampusFix (repair tickets)");
            System.out.println("4. CampusDesk (campus information)");
            System.out.println("5. Export all reports");
            System.out.println("0. Logout");
            int choice = ConsoleIO.readMenuChoice(sc, "Choose: ", 0, 5);
            switch (choice) {
                case 1:
                    new CampusFindConsole(system, sc).run(user);
                    break;
                case 2:
                    new StudySpaceConsole(system, sc).run(user);
                    break;
                case 3:
                    new CampusFixConsole(system, sc).run(user);
                    break;
                case 4:
                    new CampusDeskConsole(system, sc).run(user);
                    break;
                case 5:
                    // F07 (spec 8.2): keep the menu alive if report export throws.
                    try {
                        exportAllReports();
                    } catch (CampusException e) {
                        System.out.println("Error: " + e.getMessage());
                    }
                    break;
                default:
                    System.out.println("Logged out.");
                    return;
            }
        }
    }

    /**
     * Lists every record of the student from all modules. Each element is printed
     * through CampusRecord.toString(), which calls the subclass's own getSummary().
     * Declared to throw CampusException so the caller (spec 8.2) can catch it.
     *
     * @param user the logged-in student
     * @throws CampusException if any module fails to collect its records
     */
    private void showMyRecords(User user) throws CampusException {
        ConsoleIO.title("My Records");
        CampusRecord[] records = system.getRecordsOf(user.getId());
        if (records.length == 0) {
            System.out.println("You have no records yet.");
            return;
        }
        for (int i = 0; i < records.length; i++) {
            System.out.println((i + 1) + ". " + records[i]);
        }
    }

    /**
     * Writes one report file per module and prints the paths. Declared to throw
     * CampusException so the caller (spec 8.2) can catch it.
     *
     * @throws CampusException if the backend fails to write the reports
     */
    private void exportAllReports() throws CampusException {
        String[] paths = system.exportAllReports();
        System.out.println("Reports written:");
        for (int i = 0; i < paths.length; i++) {
            System.out.println("  " + paths[i]);
        }
    }
}
