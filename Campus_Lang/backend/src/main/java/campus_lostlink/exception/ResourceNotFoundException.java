package campus_lostlink.exception;

/**
 * Exception thrown when a requested item report cannot be found in the database.
 */
public class ResourceNotFoundException extends RuntimeException {

    public ResourceNotFoundException(String message) {
        super(message);
    }
}
