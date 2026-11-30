package social_network.model.enums;

import java.util.Locale;

/** Matches the MySQL ENUM user_settings.theme. */
public enum Theme {
    LIGHT, DARK, SYSTEM;

    /** Value stored in the database (lowercase, independent of the computer language). */
    public String toDb() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** Reads the database value (case-insensitive, independent of the computer language). */
    public static Theme fromDb(String value) {
        if (value == null) {
            throw new IllegalArgumentException("Theme value is null");
        }
        return valueOf(value.trim().toUpperCase(Locale.ROOT));
    }
}