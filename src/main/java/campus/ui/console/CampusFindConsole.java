package campus.ui.console;

import campus.CampusSystem;
import campus.exception.CampusException;
import campus.model.Admin;
import campus.model.LostItem;
import campus.model.Student;
import campus.model.User;
import campus.service.CampusFindService;
import campus.util.FileManager;
import java.util.Scanner;

/**
 * Text menu (Scanner) for the CampusFind lost-and-found module.
 * Students post, search and claim items; admins review claims, delete items and export the report.
 * Every action is wrapped in try/catch so an error is printed and the menu continues.
 */
public class CampusFindConsole {
    private final CampusSystem system;
    private final Scanner sc;

    /**
     * @param system the shared backend
     * @param sc the one Scanner used by the whole text menu
     */
    public CampusFindConsole(CampusSystem system, Scanner sc) {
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

    // ------------------------------------------------------------------ student

    /** Student menu loop. */
    private void studentMenu(Student s) {
        CampusFindService find = system.getFind();
        while (true) {
            ConsoleIO.title("CampusFind - Lost and Found");
            System.out.println("1. Post a lost or found item");
            System.out.println("2. Search items");
            System.out.println("3. List all items");
            System.out.println("4. Claim a found item");
            System.out.println("5. Mark my lost item as resolved");
            System.out.println("6. My posts and claims");
            System.out.println("0. Back");
            int choice = ConsoleIO.readMenuChoice(sc, "Choose: ", 0, 6);
            if (choice == 0) {
                return;
            }
            try {
                switch (choice) {
                    case 1:
                        postItem(s);
                        break;
                    case 2:
                        String keyword = ConsoleIO.readLine(sc, "Keyword (name, description or place; Enter for all): ");
                        printItems(find.search(keyword), false);
                        break;
                    case 3:
                        printItems(find.getAllItems(), false);
                        break;
                    case 4:
                        claimItem(s);
                        break;
                    case 5:
                        resolveItem(s);
                        break;
                    default:
                        showMine(s);
                        break;
                }
            } catch (CampusException e) {
                System.out.println("Error: " + e.getMessage());
            }
        }
    }

    /**
     * Lets the student claim a FOUND item chosen from a numbered list of open found items
     * posted by other students, then asks for the proof of ownership.
     */
    private void claimItem(Student s) throws CampusException {
        CampusFindService find = system.getFind();
        LostItem[] all = find.getAllItems();
        LostItem[] open = new LostItem[all.length];
        String[] labels = new String[all.length];
        int n = 0;
        for (int i = 0; i < all.length; i++) {
            LostItem it = all[i];
            if (it.isFound() && LostItem.STATUS_OPEN.equals(it.getStatus()) && !it.getOwnerId().equals(s.getId())) {
                open[n] = it;
                labels[n] = it.getItemName() + " - found at " + it.getLocation() + " on " + it.getEventDate();
                n++;
            }
        }
        if (n == 0) {
            System.out.println("There are no found items waiting for their owner right now.");
            return;
        }
        String[] shown = new String[n];
        for (int i = 0; i < n; i++) {
            shown[i] = labels[i];
        }
        ConsoleIO.title("Found items you can claim");
        int k = ConsoleIO.pick(sc, shown, "Item that is yours");
        if (k < 0) {
            return;
        }
        String proof = ConsoleIO.readLine(sc, "Describe the item to prove it is yours (colour, marks, contents...): ");
        find.submitClaim(s, open[k].getId(), proof);
        System.out.println("Claim submitted. Status is now CLAIM_PENDING; an admin will review it.");
    }

    /** Lets the student mark one of their own LOST posts as found, chosen from a numbered list. */
    private void resolveItem(Student s) throws CampusException {
        CampusFindService find = system.getFind();
        LostItem[] all = find.getAllItems();
        LostItem[] mine = new LostItem[all.length];
        String[] labels = new String[all.length];
        int n = 0;
        for (int i = 0; i < all.length; i++) {
            LostItem it = all[i];
            if (!it.isFound() && it.getOwnerId().equals(s.getId())
                    && !LostItem.STATUS_RESOLVED.equals(it.getStatus())) {
                mine[n] = it;
                labels[n] = it.getItemName() + " - lost at " + it.getLocation() + " on " + it.getEventDate();
                n++;
            }
        }
        if (n == 0) {
            System.out.println("You have no open LOST posts.");
            return;
        }
        String[] shown = new String[n];
        for (int i = 0; i < n; i++) {
            shown[i] = labels[i];
        }
        ConsoleIO.title("Your LOST posts");
        int k = ConsoleIO.pick(sc, shown, "Item you found again");
        if (k < 0) {
            return;
        }
        find.markResolved(s, mine[k].getId());
        System.out.println("Marked as RESOLVED. Glad you found it!");
    }

    /** Asks for the fields of a new post and saves it. */
    private void postItem(Student s) throws CampusException {
        System.out.println("LOST  = you lost something");
        System.out.println("FOUND = you found something that belongs to someone else");
        String kind = ConsoleIO.readLine(sc, "Kind (LOST/FOUND): ");
        String name = ConsoleIO.readLine(sc, "Item name: ");
        String description = ConsoleIO.readLine(sc, "Description (optional): ");
        String location = ConsoleIO.readLine(sc, "Location (e.g. FSKTM Lab 3): ");
        String date = ConsoleIO.readLine(sc, "Date lost/found (yyyy-MM-dd, Enter for today): ");
        if (date.isEmpty()) {
            date = FileManager.today();
        }
        LostItem item = system.getFind().postItem(s, kind, name, description, location, date);
        System.out.println("Posted: " + item);
    }

    /** Lists the student's own posts and the items the student has claimed. */
    private void showMine(Student s) {
        LostItem[] all = system.getFind().getAllItems();
        ConsoleIO.title("My posts");
        int posts = 0;
        for (int i = 0; i < all.length; i++) {
            if (all[i].getOwnerId().equals(s.getId())) {
                System.out.println("  " + all[i]);
                posts++;
            }
        }
        if (posts == 0) {
            System.out.println("  (none)");
        }
        ConsoleIO.title("My claims");
        int claims = 0;
        for (int i = 0; i < all.length; i++) {
            if (all[i].getClaimantId().equals(s.getId())) {
                System.out.println("  " + all[i]);
                claims++;
            }
        }
        if (claims == 0) {
            System.out.println("  (none)");
        }
    }

    // ------------------------------------------------------------------ admin

    /** Admin menu loop. */
    private void adminMenu() {
        CampusFindService find = system.getFind();
        while (true) {
            ConsoleIO.title("CampusFind - Admin");
            System.out.println("1. List all items");
            System.out.println("2. List pending claims");
            System.out.println("3. Approve a claim");
            System.out.println("4. Reject a claim");
            System.out.println("5. Delete an item");
            System.out.println("6. Export report");
            System.out.println("0. Back");
            int choice = ConsoleIO.readMenuChoice(sc, "Choose: ", 0, 6);
            if (choice == 0) {
                return;
            }
            try {
                switch (choice) {
                    case 1:
                        printItems(find.getAllItems(), true);
                        break;
                    case 2:
                        printItems(find.getPendingClaims(), true);
                        break;
                    case 3:
                        String approveId = ConsoleIO.readLine(sc, "Item ID to approve: ");
                        find.approveClaim(approveId);
                        System.out.println("Claim approved. Item is now CLAIMED.");
                        break;
                    case 4:
                        String rejectId = ConsoleIO.readLine(sc, "Item ID to reject: ");
                        find.rejectClaim(rejectId);
                        System.out.println("Claim rejected. Item is OPEN again.");
                        break;
                    case 5:
                        String deleteId = ConsoleIO.readLine(sc, "Item ID to delete: ");
                        if (!itemExists(deleteId)) {
                            System.out.println("Error: Item " + deleteId + " does not exist.");
                        } else if (ConsoleIO.confirm(sc, "Really delete item " + deleteId + "?")) {
                            find.deleteItem(deleteId);
                            System.out.println("Item deleted.");
                        } else {
                            System.out.println("Cancelled.");
                        }
                        break;
                    default:
                        String path = FileManager.writeReport("campusfind", find.buildReport());
                        if (path == null) {
                            System.out.println("Error: the report could not be written.");
                        } else {
                            System.out.println("Report written to " + path);
                        }
                        break;
                }
            } catch (CampusException e) {
                System.out.println("Error: " + e.getMessage());
            }
        }
    }

    // ------------------------------------------------------------------ shared

    /**
     * Prints items as a table.
     * @param list the items
     * @param showClaim true to add claimant and proof lines (admin view only, proofs are private)
     */
    private void printItems(LostItem[] list, boolean showClaim) {
        if (list.length == 0) {
            System.out.println("No items to show.");
            return;
        }
        System.out.printf("%-5s %-6s %-22s %-20s %-10s %-13s %-9s%n",
                "ID", "Kind", "Item", "Location", "Date", "Status", "Posted by");
        for (int i = 0; i < list.length; i++) {
            LostItem it = list[i];
            System.out.printf("%-5s %-6s %-22s %-20s %-10s %-13s %-9s%n",
                    it.getId(), it.getKind(), cut(it.getItemName(), 22), cut(it.getLocation(), 20),
                    it.getEventDate(), it.getStatus(), it.getOwnerId());
            if (!it.getDescription().isEmpty()) {
                System.out.println("      Description: " + it.getDescription());
            }
            if (showClaim && !it.getClaimantId().isEmpty()) {
                System.out.println("      Claimant: " + it.getClaimantId() + "  Proof: " + it.getClaimProof());
            }
        }
        System.out.println(list.length + " item(s).");
    }

    /** Shortens text so the table columns stay aligned. */
    private static String cut(String text, int width) {
        return text.length() <= width ? text : text.substring(0, width - 3) + "...";
    }

    /**
     * Checks whether an item ID exists before asking for delete confirmation.
     * @param itemId ID typed by the admin
     * @return true when an item with that ID exists (any letter case)
     */
    private boolean itemExists(String itemId) {
        LostItem[] all = system.getFind().getAllItems();
        for (int i = 0; i < all.length; i++) {
            if (all[i].getId().equalsIgnoreCase(itemId.trim())) {
                return true;
            }
        }
        return false;
    }
}
