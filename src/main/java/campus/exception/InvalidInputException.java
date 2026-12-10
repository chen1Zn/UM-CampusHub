package campus.exception;

/**
 * Thrown when input is empty, badly formatted, out of range, refers to a missing ID, or tries to act on someone else's record.
 */
public class InvalidInputException extends CampusException {
    /**
     * Creates the exception with a message that can be shown to the user.
     * @param message what went wrong, in plain English
     */
    public InvalidInputException(String message) {
        super(message);
    }
}
