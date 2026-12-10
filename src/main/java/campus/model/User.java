package campus.model;

import campus.exception.InvalidInputException;

/**
 * Abstract parent of every account in the system.
 * Student and Admin override the abstract methods to behave differently.
 */
public abstract class User {
    /** Matric number for students (e.g. 25000001) or staff ID for admins (e.g. A001). */
    protected String id;
    /** Display name. */
    protected String name;
    /** Password, stored as plain text (acceptable for this course project). */
    protected String password;

    /**
     * Creates a user.
     * @param id unique ID
     * @param name display name
     * @param password login password
     */
    public User(String id, String name, String password) {
        this.id = id;
        this.name = name;
        this.password = password;
    }

    /** @return the unique ID */
    public String getId() {
        return id;
    }

    /** @return the display name */
    public String getName() {
        return name;
    }

    /**
     * Checks a password typed by the user.
     * @param input the typed password
     * @return true when it matches
     */
    public boolean checkPassword(String input) {
        return password.equals(input);
    }

    /** @return "STUDENT" or "ADMIN" */
    public abstract String getRole();

    /** @return a greeting that differs by role */
    public abstract String getWelcomeMessage();

    /** @return one line of users.txt describing this user */
    public abstract String toFileLine();

    /**
     * Rebuilds a Student or Admin from one line of users.txt.
     * Format: ROLE|id|name|password|hostel-or-office
     * @param line the text line
     * @return the matching subclass object
     * @throws InvalidInputException when the line is badly formatted
     */
    public static User fromFileLine(String line) throws InvalidInputException {
        String[] f = line.split("\\|", -1);
        if (f.length != 5) {
            throw new InvalidInputException("Bad user line: " + line);
        }
        if (f[0].equals("STUDENT")) {
            return new Student(f[1], f[2], f[3], f[4]);
        } else if (f[0].equals("ADMIN")) {
            return new Admin(f[1], f[2], f[3], f[4]);
        }
        throw new InvalidInputException("Unknown role in line: " + line);
    }

    /** @return "ROLE id (name)" for display in the console menu */
    @Override
    public String toString() {
        return getRole() + " " + id + " (" + name + ")";
    }
}
