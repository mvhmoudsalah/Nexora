package model.user;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

import database.DbUtil;
import model.enums.WhoCanMessage;

/** Small shared checks about users and their settings, so every feature uses the same rules. */
public final class UserChecks {

    private UserChecks() { }

    /** Throws "User not found." unless the account exists and is active. */
    public static void requireActive(Connection c, int userId) throws SQLException {
        if (!DbUtil.exists(c, "SELECT 1 FROM users WHERE id = ? AND is_active = TRUE", userId)) {
            throw new IllegalArgumentException("User not found.");
        }
    }

    /** user_settings.is_private. A missing settings row means public. */
    public static boolean isPrivateAccount(Connection c, int userId) throws SQLException {
        return DbUtil.exists(c, "SELECT 1 FROM user_settings WHERE user_id = ? AND is_private = TRUE", userId);
    }

    /** user_settings.who_can_message. A missing settings row means EVERYONE. */
    public static WhoCanMessage whoCanMessage(Connection c, int userId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT who_can_message FROM user_settings WHERE user_id = ?")) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? WhoCanMessage.fromDb(rs.getString(1)) : WhoCanMessage.EVERYONE;
            }
        }
    }

    public static boolean isModerator(int userId) throws SQLException {
        return DbUtil.exists("SELECT 1 FROM users WHERE id = ? AND is_active = TRUE AND is_moderator = TRUE", userId);
    }

    public static void requireModerator(int userId) throws SQLException {
        if (!isModerator(userId)) {
            throw new SecurityException("Moderator access is required.");
        }
    }
    public static void requireOwner(int userId) throws SQLException {
    if (!DbUtil.exists("SELECT 1 FROM users WHERE id = ? AND is_active = TRUE AND is_owner = TRUE", userId)) {
        throw new SecurityException("Only the owner of Nexora can do this.");
    }
}
}
