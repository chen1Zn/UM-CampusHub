package campus.exception;

/**
 * Thrown by AIHelper when the AI service cannot be used (no API key, no internet, bad reply).
 */
public class AIServiceException extends CampusException {
    /**
     * Creates the exception with a message that can be shown to the user.
     * @param message what went wrong, in plain English
     */
    public AIServiceException(String message) {
        super(message);
    }
}
