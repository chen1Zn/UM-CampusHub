package campus.model;

/**
 * A student account. Students create records in all four modules.
 */
public class Student extends User {
    /** Residential college or hostel, e.g. "KK8"; used as the default for repair tickets. */
    private String hostel;

    /**
     * Creates a student.
     * @param id matric number
     * @param name display name
     * @param password login password
     * @param hostel residential college or hostel
     */
    public Student(String id, String name, String password, String hostel) {
        super(id, name, password);
        this.hostel = hostel;
    }

    /** @return the student's hostel */
    public String getHostel() {
        return hostel;
    }

    /** Overrides User.getRole(): this account is a student. @return "STUDENT" */
    @Override
    public String getRole() {
        return "STUDENT";
    }

    /** Overrides User.getWelcomeMessage() with the student's own greeting. @return greeting text */
    @Override
    public String getWelcomeMessage() {
        return "Welcome, " + name + "! How can campus services help you today?";
    }

    /** Overrides User.toFileLine(). @return one users.txt line: STUDENT|id|name|password|hostel */
    @Override
    public String toFileLine() {
        return "STUDENT|" + id + "|" + name + "|" + password + "|" + hostel;
    }
}
