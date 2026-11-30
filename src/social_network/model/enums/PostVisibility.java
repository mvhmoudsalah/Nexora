package social_network.model.enums;

import java.util.Locale;

/** Matches the MySQL ENUM posts.visibility and user_settings.post_visibility. */
public enum PostVisibility {
    PUBLIC, FRIENDS, PRIVATE;

    /** Value stored in the database (lowercase, independent of the computer language). */
    public String toDb() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** Reads the database value (case-insensitive, independent of the computer language). */
    public static PostVisibility fromDb(String value) {
        if (value == null) {
            throw new IllegalArgumentException("PostVisibility value is null");
        }
        return valueOf(value.trim().toUpperCase(Locale.ROOT));
    }
}