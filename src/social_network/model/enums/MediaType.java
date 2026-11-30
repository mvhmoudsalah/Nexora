package social_network.model.enums;

import java.util.Locale;

/** Matches the MySQL ENUM post_media.media_type. */
public enum MediaType {
    IMAGE, VIDEO;

    /** Value stored in the database (lowercase, independent of the computer language). */
    public String toDb() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** Reads the database value (case-insensitive, independent of the computer language). */
    public static MediaType fromDb(String value) {
        if (value == null) {
            throw new IllegalArgumentException("MediaType value is null");
        }
        return valueOf(value.trim().toUpperCase(Locale.ROOT));
    }
}