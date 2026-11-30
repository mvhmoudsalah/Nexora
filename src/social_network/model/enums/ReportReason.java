package social_network.model.enums;

import java.util.Locale;

/** Matches the MySQL ENUM reports.reason. */
public enum ReportReason {
    SPAM, HARASSMENT, HATE_SPEECH, VIOLENCE, NUDITY, OTHER;

    /** Value stored in the database (lowercase, independent of the computer language). */
    public String toDb() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** Reads the database value (case-insensitive, independent of the computer language). */
    public static ReportReason fromDb(String value) {
        if (value == null) {
            throw new IllegalArgumentException("ReportReason value is null");
        }
        return valueOf(value.trim().toUpperCase(Locale.ROOT));
    }
}