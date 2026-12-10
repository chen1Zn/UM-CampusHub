package campus.exception;

/**
 * Base class of every custom exception in the Campus Service Platform.
 * The user interfaces catch this type to show one clear error message.
 */
public class CampusException extends Exception {
    /**
     * Creates the exception with a message that can be shown to the user.
     * @param message what went wrong, in plain English
     */
    public CampusException(String message) {
        super(message);
    }
}
