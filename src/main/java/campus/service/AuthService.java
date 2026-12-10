package campus.service;

import campus.exception.DuplicateIdException;
import campus.exception.InvalidInputException;
import campus.exception.InvalidLoginException;
import campus.model.CampusRecord;
import campus.model.Student;
import campus.model.User;
import campus.util.FileManager;
import campus.util.Validator;

/**
 * Keeps every account (students and admins) in a plain array with a counter,
 * handles login and student registration, and saves users.txt.
 */
public class AuthService {
    /** Data file name inside data/. */
    private static final String FILE = "users.txt";

    private User[] users = new User[20];
    private int userCount = 0;

    /** Loads users.txt; bad lines are skipped with a warning. */
    public void load() {
        userCount = 0;
        String[] lines = FileManager.readLines(FILE);
        for (int i = 0; i < lines.length; i++) {
            try {
                addUser(User.fromFileLine(lines[i]));
            } catch (InvalidInputException e) {
                System.err.println("Warning: skipped a line in " + FILE + ": " + e.getMessage());
            }
        }
    }

    /** Rewrites users.txt with every account. */
    public void save() {
        String[] lines = new String[userCount];
        for (int i = 0; i < userCount; i++) {
            lines[i] = users[i].toFileLine();
        }
        FileManager.writeLines(FILE, lines, userCount);
    }

    /**
     * Logs a user in.
     * @param id matric number or staff ID
     * @param password typed password
     * @return the Student or Admin that logged in
     * @throws InvalidLoginException when the ID does not exist or the password is wrong
     */
    public User login(String id, String password) throws InvalidLoginException {
        User u = findById(FileManager.clean(id));
        if (u == null || password == null || !u.checkPassword(password)) {
            throw new InvalidLoginException("Wrong ID or password.");
        }
        return u;
    }

    /**
     * Registers a new student and saves the file.
     * Rules: matric number is exactly 8 digits, hostel is KK1-KK13 or OFF-CAMPUS, password has at least 4 characters (no | and no
     * spaces at the start or end),
     * name and hostel are required. Admins cannot register.
     * @param id matric number
     * @param name display name
     * @param password password
     * @param hostel residential college or hostel
     * @return the new student
     * @throws DuplicateIdException when the matric number is already registered
     * @throws InvalidInputException when a field breaks the rules above
     */
    public Student registerStudent(String id, String name, String password, String hostel)
            throws DuplicateIdException, InvalidInputException {
        String cleanId = Validator.requireMatric(id);
        String cleanName = Validator.requireText(name, "Name");
        // The password is stored exactly as typed, so it is checked instead of cleaned.
        String cleanPassword = (password == null) ? "" : password;
        if (cleanPassword.length() < 4) {
            throw new InvalidInputException("Password must have at least 4 characters.");
        }
        if (!cleanPassword.equals(cleanPassword.trim())) {
            throw new InvalidInputException("Password cannot start or end with a space.");
        }
        if (cleanPassword.contains("|")) {
            throw new InvalidInputException("Password cannot contain the character |.");
        }
        String cleanHostel = Validator.requireHostel(hostel, true);
        if (findById(cleanId) != null) {
            throw new DuplicateIdException("Matric number " + cleanId + " is already registered.");
        }
        Student s = new Student(cleanId, cleanName, cleanPassword, cleanHostel);
        addUser(s);
        save();
        return s;
    }

    /**
     * Finds an account by ID with a linear search.
     * @param id the ID
     * @return the user, or null when not found
     */
    public User findById(String id) {
        for (int i = 0; i < userCount; i++) {
            if (users[i].getId().equals(id)) {
                return users[i];
            }
        }
        return null;
    }

    /** @return how many accounts exist */
    public int getUserCount() {
        return userCount;
    }

    /**
     * Accounts are not campus records, so a user never owns any record.
     * @param studentId the student ID
     * @return an empty record array
     */
    public CampusRecord[] getRecordsOf(String studentId) {
        return new CampusRecord[0];
    }

    /**
     * Builds a short one-line report counting the loaded accounts.
     * @return the report text, e.g. "Users: 2 (students: 1, admins: 1)"
     */
    public String buildReport() {
        int students = 0;
        int admins = 0;
        for (int i = 0; i < userCount; i++) {
            if (users[i] instanceof Student) {
                students++;
            } else {
                admins++;
            }
        }
        return "Users: " + userCount + " (students: " + students + ", admins: " + admins + ")";
    }

    /** Adds a user, doubling the array when it is full. */
    private void addUser(User u) {
        if (userCount == users.length) {
            User[] bigger = new User[users.length * 2];
            for (int i = 0; i < userCount; i++) {
                bigger[i] = users[i];
            }
            users = bigger;
        }
        users[userCount] = u;
        userCount++;
    }
}
