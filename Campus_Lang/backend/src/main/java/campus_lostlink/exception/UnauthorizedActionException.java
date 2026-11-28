package campus_lostlink.exception;

/**
 * Exception thrown when a user attempts to edit or delete a report posted by someone else.
 */
public class UnauthorizedActionException extends RuntimeException {

    public UnauthorizedActionException(String message) {
        super(message);
    }
}
