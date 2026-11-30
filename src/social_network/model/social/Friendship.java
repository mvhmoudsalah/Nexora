package social_network.model.social;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import social_network.database.ConnectDB;
import social_network.database.DbUtil;
import social_network.database.Sql;

/** Table: FRIENDSHIPS (undirected edge, stored once with user_a < user_b). */
public class Friendship {
    private static final String PAIR = "user_a = LEAST(?, ?) AND user_b = GREATEST(?, ?)";

    private final int userA, userB;
    private final Date since;

    public Friendship(int x, int y) { this(x, y, new Date()); }

    public Friendship(int x, int y, Date since) {
        if (x == y) throw new IllegalArgumentException("A user cannot be friends with themselves.");
        this.userA = Math.min(x, y);
        this.userB = Math.max(x, y);
        this.since = since == null ? new Date() : since;
    }

    public boolean involves(int userId) { return userId == userA || userId == userB; }

    public int getOtherUser(int userId) {
        if (userId == userA) return userB;
        if (userId == userB) return userA;
        throw new IllegalArgumentException("User is not part of this friendship");
    }

    // ---------- DB ----------

    /** Used by FriendRequest when a request is accepted. Safe to call twice. */
    public static void create(Connection c, int x, int y) throws SQLException {
        if (x == y) throw new IllegalArgumentException("A user cannot be friends with themselves.");
        DbUtil.execute(c, "INSERT INTO friendships (user_a, user_b) VALUES (LEAST(?, ?), GREATEST(?, ?)) "
                + "ON DUPLICATE KEY UPDATE since = since", x, y, x, y);
    }

    public static Friendship find(Connection c, int x, int y) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT since FROM friendships WHERE " + PAIR)) {
            ps.setInt(1, x);
            ps.setInt(2, y);
            ps.setInt(3, x);
            ps.setInt(4, y);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? new Friendship(x, y, Sql.toDate(rs.getTimestamp(1))) : null;
            }
        }
    }

    public static boolean areFriends(Connection c, int x, int y) throws SQLException {
        return x != y && DbUtil.exists(c, "SELECT 1 FROM friendships WHERE " + PAIR, x, y, x, y);
    }

    public static boolean areFriends(int x, int y) throws SQLException {
        try (Connection c = ConnectDB.getConnection()) {
            return areFriends(c, x, y);
        }
    }

    /** Ends the friendship and deletes old requests between the two, so they can ask again later. */
    public static boolean remove(int x, int y) throws SQLException {
        return Sql.inTransaction(c -> {
            int rows = DbUtil.execute(c, "DELETE FROM friendships WHERE " + PAIR, x, y, x, y);
            DbUtil.execute(c, "DELETE FROM friend_requests WHERE (from_id = ? AND to_id = ?) "
                    + "OR (from_id = ? AND to_id = ?)", x, y, y, x);
            return rows > 0;
        });
    }

    /** Active friends of a user. */
    public static List<Integer> friendIds(int userId) throws SQLException {
        return DbUtil.queryIds(
                "SELECT f.user_b FROM friendships f JOIN users u ON u.id = f.user_b AND u.is_active = TRUE "
                + "WHERE f.user_a = ? UNION ALL "
                + "SELECT f.user_a FROM friendships f JOIN users u ON u.id = f.user_a AND u.is_active = TRUE "
                + "WHERE f.user_b = ? ORDER BY 1", userId, userId);
    }

    public static List<Integer> mutualFriendIds(int a, int b) throws SQLException {
        Set<Integer> common = new LinkedHashSet<>(friendIds(a));
        common.retainAll(new HashSet<>(friendIds(b)));
        return new ArrayList<>(common);
    }

    /** Every edge between two active users (loads the SocialGraph). */
    public static List<Friendship> findAll() throws SQLException {
        List<Friendship> list = new ArrayList<>();
        try (Connection c = ConnectDB.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "SELECT f.user_a, f.user_b, f.since FROM friendships f "
                     + "JOIN users ua ON ua.id = f.user_a AND ua.is_active = TRUE "
                     + "JOIN users ub ON ub.id = f.user_b AND ub.is_active = TRUE");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                list.add(new Friendship(rs.getInt(1), rs.getInt(2), Sql.toDate(rs.getTimestamp(3))));
            }
        }
        return list;
    }

    public int getUserA() { return userA; }
    public int getUserB() { return userB; }
    public Date getSince() { return since; }
}
