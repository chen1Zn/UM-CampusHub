package campus.model;

/**
 * An administrator account. Admins approve claims, manage rooms,
 * update repair tickets, maintain campus information and export reports.
 */
public class Admin extends User {
    /** Office the admin belongs to, e.g. "Student Affairs". */
    private String office;

    /**
     * Creates an admin.
     * @param id staff ID
     * @param name display name
     * @param password login password
     * @param office office name
     */
    public Admin(String id, String name, String password, String office) {
        super(id, name, password);
        this.office = office;
    }

    /** @return the admin's office */
    public String getOffice() {
        return office;
    }

    /** Overrides User.getRole(): this account is a admin. @return "ADMIN" */
    @Override
    public String getRole() {
        return "ADMIN";
    }

    /** Overrides User.getWelcomeMessage() with the admin's own greeting. @return greeting text */
    @Override
    public String getWelcomeMessage() {
        return "Admin console - " + name + " (" + office + ")";
    }

    /** Overrides User.toFileLine(). @return one users.txt line: ADMIN|id|name|password|office */
    @Override
    public String toFileLine() {
        return "ADMIN|" + id + "|" + name + "|" + password + "|" + office;
    }
}
