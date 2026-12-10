package campus.exception;

/**
 * Thrown when a found item is already claimed or has a claim waiting for approval.
 */
public class AlreadyClaimedException extends CampusException {
    /**
     * Creates the exception with a message that can be shown to the user.
     * @param message what went wrong, in plain English
     */
    public AlreadyClaimedException(String message) {
        super(message);
    }
}
