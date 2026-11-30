
package social_network.model.enums;

import java.util.Locale;


public enum UserStatus {
    ACTIVE,
    INACTIVE,
    BLOCKED;
    /** Value stored in the database (lowercase, independent of the computer language). */
    public String toDb() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** Reads the database value (case-insensitive, independent of the computer language). */
    public static UserStatus fromDb(String value) {
        if (value == null) {
            throw new IllegalArgumentException("ReportStatus value is null");
        }
        return valueOf(value.trim().toUpperCase(Locale.ROOT));
    }
}
