package campus_lostlink.exception;

/**
 * Exception thrown when a request attempts to edit, update status, or delete
 * a report without providing the valid private report owner key.
 */
public class ForbiddenOperationException extends RuntimeException {

    public ForbiddenOperationException(String message) {
        super(message);
    }
}
