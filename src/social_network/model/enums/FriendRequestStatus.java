package social_network.model.enums;

import java.util.Locale;

/** Matches the MySQL ENUM friend_requests.status. */
public enum FriendRequestStatus {
    PENDING, ACCEPTED, REJECTED;

    /** Value stored in the database (lowercase, independent of the computer language). */
    public String toDb() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** Reads the database value (case-insensitive, independent of the computer language). */
    public static FriendRequestStatus fromDb(String value) {
        if (value == null) {
            throw new IllegalArgumentException("FriendRequestStatus value is null");
        }
        return valueOf(value.trim().toUpperCase(Locale.ROOT));
    }
}