package social_network.model.social;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import social_network.database.ConnectDB;
import social_network.database.DbUtil;
import social_network.database.Sql;
import social_network.model.enums.NotificationType;
import social_network.model.system.Notification;
import social_network.model.user.UserChecks;

/** Table: FOLLOWS (directed: follower -> following). */
public class Follow {
    private final int followerId, followingId;
    private final Date createdAt;

    public Follow(int followerId, int followingId) { this(followerId, followingId, new Date()); }

    public Follow(int followerId, int followingId, Date createdAt) {
        if (followerId == followingId) throw new IllegalArgumentException("A user cannot follow themselves.");
        this.followerId = followerId;
        this.followingId = followingId;
        this.createdAt = createdAt == null ? new Date() : createdAt;
    }

    /**
     * Follows an active user and notifies them. Refused when either user blocked the other, or when
     * the target account is private and the two are not friends (they must send a friend request).
     * Returns false if already following.
     */
    public static boolean follow(int followerId, int followingId) throws SQLException {
        if (followerId == followingId) throw new IllegalArgumentException("A user cannot follow themselves.");
        try {
            Sql.inTransaction(c -> {
                UserChecks.requireActive(c, followerId);
                UserChecks.requireActive(c, followingId);
                if (BlockedUser.isBlockedEitherWay(c, followerId, followingId)) {
                     throw new IllegalArgumentException("You cannot follow this user.");
                }
                if (UserChecks.isPrivateAccount(c, followingId)
                        && !Friendship.areFriends(c, followerId, followingId)) {
                    throw new IllegalStateException("This account is private. Send a friend request instead.");
                }
                DbUtil.execute(c, "INSERT INTO follows (follower_id, following_id) VALUES (?, ?)",
                        followerId, followingId);
                Notification.send(c, followingId, followerId, NotificationType.FOLLOW, null, null);
                return Boolean.TRUE;
            });
            return true;
        } catch (SQLException e) {
            if (Sql.isDuplicate(e)) {
                return false;
            }
            throw Sql.translate(e);
        }
    }

    /** Removes the follow AND its notification, so follow/unfollow/follow cannot spam the user. */
    public static boolean unfollow(int followerId, int followingId) throws SQLException {
        return Sql.inTransaction(c -> {
            boolean removed = DbUtil.execute(c, "DELETE FROM follows WHERE follower_id = ? AND following_id = ?",
                    followerId, followingId) > 0;
            if (removed) {
                DbUtil.execute(c, "DELETE FROM notifications WHERE user_id = ? AND actor_id = ? AND type = 'follow'",
                        followingId, followerId);
            }
            return removed;
        });
    }

    public static boolean isFollowing(int followerId, int followingId) throws SQLException {
        return DbUtil.exists("SELECT 1 FROM follows WHERE follower_id = ? AND following_id = ?",
                followerId, followingId);
    }

    /** Active users who follow this user. */
    public static List<Integer> followerIds(int userId) throws SQLException {
        return DbUtil.queryIds("SELECT f.follower_id FROM follows f "
                + "JOIN users u ON u.id = f.follower_id AND u.is_active = TRUE "
                + "WHERE f.following_id = ? ORDER BY f.created_at DESC", userId);
    }

    /** Active users this user follows. */
    public static List<Integer> followingIds(int userId) throws SQLException {
        return DbUtil.queryIds("SELECT f.following_id FROM follows f "
                + "JOIN users u ON u.id = f.following_id AND u.is_active = TRUE "
                + "WHERE f.follower_id = ? ORDER BY f.created_at DESC", userId);
    }

    public static int countFollowers(int userId) throws SQLException {
        return DbUtil.count("SELECT COUNT(*) FROM follows WHERE following_id = ?", userId);
    }

    public static int countFollowing(int userId) throws SQLException {
        return DbUtil.count("SELECT COUNT(*) FROM follows WHERE follower_id = ?", userId);
    }

    /** Every follow between two active users (loads the SocialGraph). */
    public static List<Follow> findAll() throws SQLException {
        List<Follow> list = new ArrayList<>();
        try (Connection c = ConnectDB.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "SELECT f.follower_id, f.following_id, f.created_at FROM follows f "
                     + "JOIN users ua ON ua.id = f.follower_id AND ua.is_active = TRUE "
                     + "JOIN users ub ON ub.id = f.following_id AND ub.is_active = TRUE");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                list.add(new Follow(rs.getInt(1), rs.getInt(2), Sql.toDate(rs.getTimestamp(3))));
            }
        }
        return list;
    }

    public int getFollowerId() { return followerId; }
    public int getFollowingId() { return followingId; }
    public Date getCreatedAt() { return createdAt; }
}
