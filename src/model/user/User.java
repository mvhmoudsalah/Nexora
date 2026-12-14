package model.user;

import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import org.mindrot.jbcrypt.BCrypt;
import database.ConnectDB;
import database.DuplicateEntryException;
import database.Sql;

public class User {

    private static final Pattern USERNAME = Pattern.compile("^[\\p{L}\\p{N}_.]{3,30}$");
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    // MySQL 8: "... for key 'users.email'"   MySQL 5.7: "... for key 'email'"
    private static final Pattern DUP_EMAIL = Pattern.compile("for key '(users\\.)?email'");
    private static final int MIN_PASSWORD = 8;
    private static final int MAX_PASSWORD_BYTES = 72;
    private static final int BCRYPT_COST = 12;
    private static final String DUMMY_HASH = BCrypt.hashpw("not-a-real-password", BCrypt.gensalt(BCRYPT_COST));

    private final int id;
    private String username;
    private String email;
    private String passwordHash;
    private String displayName;
    private String avatarUrl;
    private String bio;
    private boolean isActive;
    private Date lastLoginAt;
    private Date createdAt;
    private Date updatedAt;
    private boolean isVerified;
    private boolean isOwner;

    private User(int id, String username, String email, String passwordHash) {
        this.id = id;
        this.username = username;
        this.email = email;
        this.passwordHash = passwordHash;
        this.isActive = true;
    }

    // ---------- register / login ----------

    /** Creates the account and its default settings row in ONE transaction. */
    public static User register(String username, String email, String password) throws SQLException {
        final String u = cleanUsername(username);
        final String mail = cleanEmail(email);
        checkPasswordRules(password);
        final String hash = BCrypt.hashpw(password, BCrypt.gensalt(BCRYPT_COST));
        try {
            int newId = Sql.inTransaction(c -> {
                int generated;
                try (PreparedStatement ps = c.prepareStatement(
                        "INSERT INTO users (username, email, password_hash) VALUES (?, ?, ?)",
                        Statement.RETURN_GENERATED_KEYS)) {
                    ps.setString(1, u);
                    ps.setString(2, mail);
                    ps.setString(3, hash);
                    ps.executeUpdate();
                    generated = Sql.generatedId(ps);
                }
                UserSettings.createDefault(c, generated);
                return generated;
            });
            return getUserById(newId);
        } catch (SQLException ex) {
            throw duplicateOrSame(ex, "Email is already registered.", "Username is already taken.");
        }
    }

    /** Login with username OR email. Returns null if details are wrong or the account is inactive. */
    public static User login(String usernameOrEmail, String password) throws SQLException {
        if (usernameOrEmail == null || password == null) {
            return null;
        }
        String ident = usernameOrEmail.trim();
        User user;
        try (Connection con = ConnectDB.getConnection()) {
            try (PreparedStatement ps = con.prepareStatement(
                    "SELECT * FROM users WHERE username = ? OR email = ?")) {
                ps.setString(1, ident);
                ps.setString(2, ident.toLowerCase(Locale.ROOT));
                try (ResultSet rs = ps.executeQuery()) {
                    user = rs.next() ? mapUser(rs) : null;
                }
            }
            if (user == null) {
                BCrypt.checkpw(password, DUMMY_HASH);   // same timing as a real check
                return null;
            }
            if (!user.checkPassword(password) || !user.isActive) {
                return null;
            }
            user.recordLogin(con);
            return user;
        }
    }

    public boolean checkPassword(String password) {
        if (password == null || passwordHash == null) {
            return false;
        }
        return BCrypt.checkpw(password, passwordHash);
    }

    public void changePassword(String oldPassword, String newPassword) throws SQLException {
        if (!checkPassword(oldPassword)) {
            throw new SecurityException("Current password is wrong.");
        }
        checkPasswordRules(newPassword);
        if (newPassword.equals(oldPassword)) {
            throw new IllegalArgumentException("New password must be different from the current one.");
        }
        String hash = BCrypt.hashpw(newPassword, BCrypt.gensalt(BCRYPT_COST));
        try (Connection con = ConnectDB.getConnection();
             PreparedStatement ps = con.prepareStatement(
            "UPDATE users SET password_hash = ?,updated_at = CURRENT_TIMESTAMP WHERE id = ?")) {
            ps.setString(1, hash);
            ps.setInt(2, id);
            if (ps.executeUpdate() == 0) {
                throw new IllegalStateException("User no longer exists.");
            }
            this.passwordHash = hash;
        }
    }

    // ---------- profile ----------

    /** Validates every field, then saves the profile. Object fields change only if the save succeeds. */
    public void updateProfile() throws SQLException {
        String u = cleanUsername(username);
        String mail = cleanEmail(email);
        String dn = blankToNull(displayName);
        if (dn != null && dn.length() > 60) {
            throw new IllegalArgumentException("Display name can have 60 characters at most.");
        }
        String av = blankToNull(avatarUrl);
        if (av != null && !Sql.isHttpUrl(av, 500)) {
            throw new IllegalArgumentException("Avatar must be an http or https link (500 characters at most).");
        }
        String b = blankToNull(bio);

        try (Connection con = ConnectDB.getConnection();
             PreparedStatement ps = con.prepareStatement(
                     "UPDATE users SET username = ?, email = ?, display_name = ?, avatar_url = ?, bio = ?, "
                     + "updated_at = CURRENT_TIMESTAMP WHERE id = ?")) {
            ps.setString(1, u);
            ps.setString(2, mail);
            Sql.setNullableString(ps, 3, dn);
            Sql.setNullableString(ps, 4, av);
            Sql.setNullableString(ps, 5, b);
            ps.setInt(6, id);
            if (ps.executeUpdate() == 0) {
                throw new IllegalStateException("User no longer exists.");
            }
            this.username = u;
            this.email = mail;
            this.displayName = dn;
            this.avatarUrl = av;
            this.bio = b;
            this.updatedAt = Sql.readDate(con, "SELECT updated_at FROM users WHERE id = ?", id);
        } catch (SQLException ex) {
            throw duplicateOrSame(ex, "Email is already taken.", "Username is already taken.");
        }
    }

    public void deactivate() throws SQLException {
        setActive(false);
    }

    public void reactivate() throws SQLException {
        setActive(true);
    }

    private void setActive(boolean active) throws SQLException {
        try (Connection con = ConnectDB.getConnection();
             PreparedStatement ps = con.prepareStatement(
                     "UPDATE users SET is_active = ?, updated_at = CURRENT_TIMESTAMP WHERE id = ?")) {
            ps.setBoolean(1, active);
            ps.setInt(2, id);
            if (ps.executeUpdate() > 0) {
                this.isActive = active;
                this.updatedAt = new Date();
            }
        }
    }

    /**
     * Permanently deletes the account. ON DELETE CASCADE removes posts, comments, messages, etc.
     * Requires the password so a stolen session cannot wipe the account.
     */
    public void delete(String password) throws SQLException {
        if (!checkPassword(password)) {
            throw new SecurityException("Password is wrong.");
        }
        try (Connection con = ConnectDB.getConnection();
             PreparedStatement ps = con.prepareStatement("DELETE FROM users WHERE id = ?")) {
            ps.setInt(1, id);
            ps.executeUpdate();
        }
    }

    public void recordLogin() throws SQLException {
        try (Connection con = ConnectDB.getConnection()) {
            recordLogin(con);
        }
    }

    private void recordLogin(Connection con) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement(
                "UPDATE users SET last_login_at = CURRENT_TIMESTAMP, updated_at = CURRENT_TIMESTAMP WHERE id = ?")) {
            ps.setInt(1, id);
            ps.executeUpdate();
        }
        this.lastLoginAt = Sql.readDate(con, "SELECT last_login_at FROM users WHERE id = ?", id);
    }

    // ---------- settings ----------

    /** Loads this user's settings (null only if the row is missing). */
    public UserSettings getSettings() throws SQLException {
        return UserSettings.findByUserId(id);
    }

    // ---------- finders ----------

    public static User getUserById(int userId) throws SQLException {
        try (Connection con = ConnectDB.getConnection();
             PreparedStatement ps = con.prepareStatement("SELECT * FROM users WHERE id = ?")) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapUser(rs) : null;
            }
        }
    }

    public static User findByUsername(String username) throws SQLException {
        if (username == null) return null;
        return findOne("SELECT * FROM users WHERE username = ?", username.trim());
    }

    public static User findByEmail(String email) throws SQLException {
        if (email == null) return null;
        return findOne("SELECT * FROM users WHERE email = ?", email.trim().toLowerCase(Locale.ROOT));
    }

    /** Active users whose username starts with the given text (for search boxes). */
    public static List<User> searchByUsername(String prefix, int limit) throws SQLException {
        String p = prefix == null ? "" : prefix.trim();
        if (p.isEmpty()) return new ArrayList<>();
        String escaped = p.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        try (Connection con = ConnectDB.getConnection();
             PreparedStatement ps = con.prepareStatement(
                     "SELECT * FROM users WHERE is_active = TRUE AND username LIKE ? ORDER BY username LIMIT ?")) {
            ps.setString(1, escaped + "%");
            ps.setInt(2, Sql.limit(limit));
            List<User> result = new ArrayList<>();
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) result.add(mapUser(rs));
            }
            return result;
        }
    }

    /** True if the account exists and is active. */
    public static boolean isActive(int userId) throws SQLException {
        try (Connection con = ConnectDB.getConnection();
             PreparedStatement ps = con.prepareStatement("SELECT is_active FROM users WHERE id = ?")) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() && rs.getBoolean(1);
            }
        }
    }

    private static User findOne(String sql, String param) throws SQLException {
        try (Connection con = ConnectDB.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, param);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapUser(rs) : null;
            }
        }
    }

    private static User mapUser(ResultSet rs) throws SQLException {
        User user = new User(rs.getInt("id"), rs.getString("username"),
                rs.getString("email"), rs.getString("password_hash"));
        user.displayName = rs.getString("display_name");
        user.avatarUrl = rs.getString("avatar_url");
        user.bio = rs.getString("bio");
        user.isActive = rs.getBoolean("is_active");
        user.isVerified = rs.getBoolean("is_verified");
        user.isOwner = rs.getBoolean("is_owner");
        user.lastLoginAt = Sql.toDate(rs.getTimestamp("last_login_at"));
        user.createdAt = Sql.toDate(rs.getTimestamp("created_at"));
        user.updatedAt = Sql.toDate(rs.getTimestamp("updated_at"));
        return user;
    }

    // ---------- helpers ----------

    /** Duplicate key -> DuplicateEntryException naming the RIGHT column; anything else is rethrown. */
    private static SQLException duplicateOrSame(SQLException ex, String emailMsg, String usernameMsg) {
        if (Sql.isDuplicate(ex)) {
            String m = ex.getMessage() == null ? "" : ex.getMessage().toLowerCase(Locale.ROOT);
            throw new DuplicateEntryException(DUP_EMAIL.matcher(m).find() ? emailMsg : usernameMsg, ex);
        }
        return ex;
    }

    private static String cleanUsername(String username) {
        String u = username == null ? "" : username.trim();
        if (!USERNAME.matcher(u).matches()) {
            throw new IllegalArgumentException(
                    "Username must be 3 to 30 characters: letters, digits, '_' or '.'.");
        }
        return u;
    }

    private static String cleanEmail(String email) {
        String e = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
        if (e.length() > 255 || !EMAIL.matcher(e).matches()) {
            throw new IllegalArgumentException("Email address is not valid.");
        }
        return e;
    }

    private static void checkPasswordRules(String p) {
        if (p == null || p.length() < MIN_PASSWORD) {
            throw new IllegalArgumentException("Password must have at least " + MIN_PASSWORD + " characters.");
        }
        if (p.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
            throw new IllegalArgumentException("Password is too long (72 bytes maximum).");
        }
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    
    // ---------- getters / setters (validated in updateProfile) ----------
    public int getId() { return id; }
    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getDisplayName() { return displayName; }
    public void setDisplayName(String displayName) { this.displayName = displayName; }
    public String getAvatarUrl() { return avatarUrl; }
    public void setAvatarUrl(String avatarUrl) { this.avatarUrl = avatarUrl; }
    public String getBio() { return bio; }
    public void setBio(String bio) { this.bio = bio; }
    public boolean isActive() { return isActive; }
    public Date getLastLoginAt() { return lastLoginAt; }
    public Date getCreatedAt() { return createdAt; }
    public Date getUpdatedAt() { return updatedAt; }
    public boolean isVerified() { return isVerified; }
public boolean isOwner() { return isOwner; }

public static void setVerified(int userId, boolean verified) throws SQLException {
    try (Connection con = ConnectDB.getConnection();
         PreparedStatement ps = con.prepareStatement(
                 "UPDATE users SET is_verified = ? WHERE id = ? AND is_active = TRUE")) {
        ps.setBoolean(1, verified);
        ps.setInt(2, userId);
        if (ps.executeUpdate() == 0) throw new IllegalArgumentException("User not found.");
    }
}
}