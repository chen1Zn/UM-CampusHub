package campus.web;

/**
 * Thrown by the web layer when a request cannot be served, together with the HTTP status code
 * to send back (401 not logged in, 403 wrong role, 404 unknown address, 413 request too large).
 * Business-rule problems use the CampusException family instead and are sent as 400.
 */
public class ApiException extends Exception {

    private static final long serialVersionUID = 1L;
    private final int status;

    /**
     * @param status HTTP status code
     * @param message message shown to the user
     */
    public ApiException(int status, String message) {
        super(message);
        this.status = status;
    }

    /** @return the HTTP status code */
    public int getStatus() {
        return status;
    }
}
