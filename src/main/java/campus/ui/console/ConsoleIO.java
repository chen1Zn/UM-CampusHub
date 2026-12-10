package campus.ui.console;

import java.util.Scanner;

/**
 * Small Scanner helpers shared by every text-menu class, so that empty lines,
 * letters in number fields and end of input never crash the program.
 */
public class ConsoleIO {

    /**
     * Prints a prompt and reads one trimmed line. Ends the program cleanly when input runs out.
     * @param sc the shared Scanner
     * @param prompt text shown before reading
     * @return the line without leading or trailing spaces (may be empty)
     */
    public static String readLine(Scanner sc, String prompt) {
        System.out.print(prompt);
        if (!sc.hasNextLine()) {
            System.out.println();
            System.out.println("Input ended. Goodbye!");
            System.exit(0);
        }
        return sc.nextLine().trim();
    }

    /**
     * Reads a menu choice, asking again until it is a whole number inside [min, max].
     * @param sc the shared Scanner
     * @param prompt text shown before reading
     * @param min smallest valid choice
     * @param max largest valid choice
     * @return the valid choice
     */
    public static int readMenuChoice(Scanner sc, String prompt, int min, int max) {
        while (true) {
            String line = readLine(sc, prompt);
            try {
                int n = Integer.parseInt(line);
                if (n >= min && n <= max) {
                    return n;
                }
            } catch (NumberFormatException e) {
                // fall through to the message below
            }
            System.out.println("Please enter a number from " + min + " to " + max + ".");
        }
    }

    /**
     * Asks a yes/no question, repeating until the answer is y or n.
     * @param sc the shared Scanner
     * @param prompt question text
     * @return true for yes
     */
    public static boolean confirm(Scanner sc, String prompt) {
        while (true) {
            String line = readLine(sc, prompt + " (y/n): ").toLowerCase();
            if (line.equals("y") || line.equals("yes")) {
                return true;
            }
            if (line.equals("n") || line.equals("no")) {
                return false;
            }
            System.out.println("Please answer y or n.");
        }
    }

    /**
     * Prints a numbered list and lets the user pick one entry, so nobody has to know or type IDs.
     * The user can type the number, or part of the text (e.g. "library"); 0 cancels.
     * When the typed text matches several entries, the matching ones are shown and the question is asked again.
     * @param sc the Scanner
     * @param labels one line of text per entry
     * @param prompt question shown after the list, e.g. "Choose a room"
     * @return the index of the chosen entry (0-based), or -1 when the user chose 0 or the list is empty
     */
    public static int pick(Scanner sc, String[] labels, String prompt) {
        if (labels.length == 0) {
            return -1;
        }
        for (int i = 0; i < labels.length; i++) {
            System.out.println("  " + (i + 1) + ". " + labels[i]);
        }
        System.out.println("  0. Cancel");
        while (true) {
            String line = readLine(sc, prompt + " (number or name): ");
            if (line.isEmpty()) {
                System.out.println("Please type a number from the list, or 0 to cancel.");
                continue;
            }
            try {
                int n = Integer.parseInt(line);
                if (n == 0) {
                    return -1;
                }
                if (n >= 1 && n <= labels.length) {
                    return n - 1;
                }
                System.out.println("Please enter a number from 0 to " + labels.length + ".");
                continue;
            } catch (NumberFormatException e) {
                // not a number: search the text below
            }
            String text = line.toLowerCase();
            int found = -1;
            int matches = 0;
            for (int i = 0; i < labels.length; i++) {
                if (labels[i].toLowerCase().contains(text)) {
                    matches++;
                    found = i;
                }
            }
            if (matches == 1) {
                System.out.println("-> " + labels[found]);
                return found;
            }
            if (matches == 0) {
                System.out.println("Nothing in the list matches \"" + line + "\". Type a number, or 0 to cancel.");
            } else {
                System.out.println(matches + " entries match \"" + line + "\". Type the number of the one you mean:");
                for (int i = 0; i < labels.length; i++) {
                    if (labels[i].toLowerCase().contains(text)) {
                        System.out.println("  " + (i + 1) + ". " + labels[i]);
                    }
                }
            }
        }
    }

    /** Prints a section title. */
    public static void title(String text) {
        System.out.println();
        System.out.println("---------- " + text + " ----------");
    }
}
