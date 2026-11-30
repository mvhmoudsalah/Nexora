package social_network.database;

/** Thrown when a UNIQUE or PRIMARY KEY rule is hit (for example a username that is already taken). */
public class DuplicateEntryException extends RuntimeException {
    public DuplicateEntryException(String message, Throwable cause) {
        super(message, cause);
    }
}