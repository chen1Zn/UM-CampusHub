package campus.exception;

/**
 * Thrown when an action is not allowed in the record's current status (for example moving a repair ticket backwards).
 */
public class InvalidStatusException extends CampusException {
    /**
     * Creates the exception with a message that can be shown to the user.
     * @param message what went wrong, in plain English
     */
    public InvalidStatusException(String message) {
        super(message);
    }
}
