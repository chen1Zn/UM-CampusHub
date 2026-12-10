package campus.exception;

/**
 * Thrown when a new record or account would reuse an ID that already exists.
 */
public class DuplicateIdException extends CampusException {
    /**
     * Creates the exception with a message that can be shown to the user.
     * @param message what went wrong, in plain English
     */
    public DuplicateIdException(String message) {
        super(message);
    }
}
