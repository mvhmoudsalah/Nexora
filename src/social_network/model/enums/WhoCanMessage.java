package social_network.model.enums;

import java.util.Locale;

/** Matches the MySQL ENUM user_settings.who_can_message. */
public enum WhoCanMessage {
    EVERYONE, FRIENDS, NOBODY;

    /** Value stored in the database (lowercase, independent of the computer language). */
    public String toDb() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** Reads the database value (case-insensitive, independent of the computer language). */
    public static WhoCanMessage fromDb(String value) {
        if (value == null) {
            throw new IllegalArgumentException("WhoCanMessage value is null");
        }
        return valueOf(value.trim().toUpperCase(Locale.ROOT));
    }
}