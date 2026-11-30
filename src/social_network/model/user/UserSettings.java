package social_network.model.user;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Date;
import java.util.regex.Pattern;

import social_network.database.ConnectDB;
import social_network.database.Sql;
import social_network.model.enums.PostVisibility;
import social_network.model.enums.Theme;
import social_network.model.enums.WhoCanMessage;

/** OOP + DB in one class. Table: USER_SETTINGS (one row per user, PK = user_id). */
public class UserSettings {

    private static final Pattern LANGUAGE = Pattern.compile("^[A-Za-z]{2,3}(-[A-Za-z0-9]{2,8})?$");

    // Defaults match the database defaults.
    private final int userId;
    private boolean isPrivate = false;
    private PostVisibility postVisibility = PostVisibility.PUBLIC;
    private WhoCanMessage whoCanMessage = WhoCanMessage.EVERYONE;
    private boolean notifyEnabled = true;
    private String language = "en";
    private Theme theme = Theme.SYSTEM;
    private Date updatedAt;

    public UserSettings(int userId) { this.userId = userId; }

    /** Copies every setting from another object (does not touch the DB; call save() after). */
    public void update(UserSettings s) {
        this.isPrivate = s.isPrivate;
        this.postVisibility = s.postVisibility;
        this.whoCanMessage = s.whoCanMessage;
        this.notifyEnabled = s.notifyEnabled;
        this.language = s.language;
        this.theme = s.theme;
    }

    // ---------- DB ----------

    /** Insert or update in one statement (MySQL 8.0.19+ row alias, no deprecated VALUES()). */
    public void save() throws SQLException {
        try (Connection con = ConnectDB.getConnection()) {
            save(con);
        } catch (SQLException e) {
            throw Sql.translate(e);
        }
    }

    public void save(Connection con) throws SQLException {
        String sql = "INSERT INTO user_settings "
                + "(user_id, is_private, post_visibility, who_can_message, notify_enabled, language, theme) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?) AS new_row "
                + "ON DUPLICATE KEY UPDATE is_private = new_row.is_private, "
                + "post_visibility = new_row.post_visibility, who_can_message = new_row.who_can_message, "
                + "notify_enabled = new_row.notify_enabled, language = new_row.language, "
                + "theme = new_row.theme, updated_at = CURRENT_TIMESTAMP";
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, userId);
            ps.setBoolean(2, isPrivate);
            ps.setString(3, postVisibility.toDb());
            ps.setString(4, whoCanMessage.toDb());
            ps.setBoolean(5, notifyEnabled);
            ps.setString(6, language);
            ps.setString(7, theme.toDb());
            ps.executeUpdate();
        }
        updatedAt = Sql.readDate(con, "SELECT updated_at FROM user_settings WHERE user_id = ?", userId);
    }

    /** Call right after registration. Fails if the user does not exist (no silent INSERT IGNORE). */
    public static void createDefault(int userId) throws SQLException {
        try (Connection con = ConnectDB.getConnection()) {
            createDefault(con, userId);
        } catch (SQLException e) {
            throw Sql.translate(e);
        }
    }

    public static void createDefault(Connection con, int userId) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement(
                "INSERT INTO user_settings (user_id) VALUES (?) ON DUPLICATE KEY UPDATE user_id = user_id")) {
            ps.setInt(1, userId);
            ps.executeUpdate();
        }
    }

    /** Returns the user's settings, or null if there is no row. */
    public static UserSettings findByUserId(int userId) throws SQLException {
        try (Connection con = ConnectDB.getConnection()) {
            return findByUserId(con, userId);
        }
    }

    public static UserSettings findByUserId(Connection con, int userId) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement("SELECT * FROM user_settings WHERE user_id = ?")) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                UserSettings s = new UserSettings(userId);
                s.isPrivate = rs.getBoolean("is_private");
                s.postVisibility = PostVisibility.fromDb(rs.getString("post_visibility"));
                s.whoCanMessage = WhoCanMessage.fromDb(rs.getString("who_can_message"));
                s.notifyEnabled = rs.getBoolean("notify_enabled");
                s.language = rs.getString("language");
                s.theme = Theme.fromDb(rs.getString("theme"));
                s.updatedAt = Sql.toDate(rs.getTimestamp("updated_at"));
                return s;
            }
        }
    }

    // ---------- getters / setters ----------
    public int getUserId() { return userId; }
    public boolean isPrivate() { return isPrivate; }
    public void setPrivate(boolean p) { this.isPrivate = p; }
    public PostVisibility getPostVisibility() { return postVisibility; }
    public void setPostVisibility(PostVisibility v) {
        if (v == null) throw new IllegalArgumentException("Visibility is required.");
        this.postVisibility = v;
    }
    public WhoCanMessage getWhoCanMessage() { return whoCanMessage; }
    public void setWhoCanMessage(WhoCanMessage w) {
        if (w == null) throw new IllegalArgumentException("Value is required.");
        this.whoCanMessage = w;
    }
    public boolean isNotifyEnabled() { return notifyEnabled; }
    public void setNotifyEnabled(boolean n) { this.notifyEnabled = n; }
    public String getLanguage() { return language; }
    public void setLanguage(String l) {
        if (l == null || l.length() > 10 || !LANGUAGE.matcher(l).matches())
            throw new IllegalArgumentException("Language must look like 'en' or 'en-US'.");
        this.language = l;
    }
    public Theme getTheme() { return theme; }
    public void setTheme(Theme t) {
        if (t == null) throw new IllegalArgumentException("Theme is required.");
        this.theme = t;
    }
    public Date getUpdatedAt() { return updatedAt; }
}