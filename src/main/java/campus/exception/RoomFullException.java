package campus.exception;

/**
 * Thrown when a study room time slot has no free seats left (the user may then join the waitlist).
 */
public class RoomFullException extends CampusException {
    /**
     * Creates the exception with a message that can be shown to the user.
     * @param message what went wrong, in plain English
     */
    public RoomFullException(String message) {
        super(message);
    }
}
