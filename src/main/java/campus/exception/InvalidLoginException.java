package campus.exception;

/**
 * Thrown when an ID does not exist or the password is wrong.
 */
public class InvalidLoginException extends CampusException {
    /**
     * Creates the exception with a message that can be shown to the user.
     * @param message what went wrong, in plain English
     */
    public InvalidLoginException(String message) {
        super(message);
    }
}
