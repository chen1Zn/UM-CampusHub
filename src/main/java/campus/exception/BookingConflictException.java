package campus.exception;

/**
 * Thrown when a student already holds a booking in the same slot or has reached the daily booking limit.
 */
public class BookingConflictException extends CampusException {
    /**
     * Creates the exception with a message that can be shown to the user.
     * @param message what went wrong, in plain English
     */
    public BookingConflictException(String message) {
        super(message);
    }
}
