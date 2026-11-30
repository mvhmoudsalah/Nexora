package social_network.model.enums;

import java.util.Locale;

/** Matches the MySQL ENUM notifications.type. */
public enum NotificationType {
    LIKE, COMMENT, FRIEND_REQUEST, FRIEND_ACCEPT, FOLLOW, SHARE, MESSAGE;

    /** Value stored in the database (lowercase, independent of the computer language). */
    public String toDb() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** Reads the database value (case-insensitive, independent of the computer language). */
    public static NotificationType fromDb(String value) {
        if (value == null) {
            throw new IllegalArgumentException("NotificationType value is null");
        }
        return valueOf(value.trim().toUpperCase(Locale.ROOT));
    }
}