package social_network.model.enums;

import java.util.Locale;

/** Matches the MySQL ENUM group_members.role. */
public enum GroupRole {
    OWNER, ADMIN, MEMBER;

    /** Value stored in the database (lowercase, independent of the computer language). */
    public String toDb() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** Reads the database value (case-insensitive, independent of the computer language). */
    public static GroupRole fromDb(String value) {
        if (value == null) {
            throw new IllegalArgumentException("GroupRole value is null");
        }
        return valueOf(value.trim().toUpperCase(Locale.ROOT));
    }
}