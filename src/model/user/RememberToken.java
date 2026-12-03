package model.user;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Base64;
import java.util.HexFormat;
import model.user.RememberToken;

import database.ConnectDB;
import database.DbUtil;

public final class RememberToken {
    public static final int DAYS = 30;
    private static final SecureRandom RNG = new SecureRandom();

    private RememberToken() { }

    public static String create(int userId) throws SQLException {
        byte[] bytes = new byte[32];
        RNG.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        DbUtil.execute("INSERT INTO remember_tokens (token_hash, user_id, expires_at) "
                + "VALUES (?, ?, DATE_ADD(UTC_TIMESTAMP(), INTERVAL ? DAY))", hash(token), userId, DAYS);
        return token;
    }

    /** User id if the token is valid and the account is active, otherwise null. */
    public static Integer validate(String token) throws SQLException {
        if (token == null || token.length() < 20 || token.length() > 100) return null;
        try (Connection c = ConnectDB.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "SELECT t.user_id FROM remember_tokens t JOIN users u ON u.id = t.user_id AND u.is_active = TRUE "
                     + "WHERE t.token_hash = ? AND t.expires_at > UTC_TIMESTAMP()")) {
            ps.setString(1, hash(token));
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : null;
            }
        }
    }

    public static void delete(String token) throws SQLException {
        if (token != null) DbUtil.execute("DELETE FROM remember_tokens WHERE token_hash = ?", hash(token));
    }

    private static String hash(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}