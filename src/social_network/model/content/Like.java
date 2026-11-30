package social_network.model.content;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import social_network.database.ConnectDB;
import social_network.database.Sql;
import social_network.model.enums.NotificationType;
import social_network.model.system.Notification;

/** Table: LIKES (user_id, post_id, created_at). */
public class Like {
    private final int userId;
    private final int postId;
    private final Date createdAt;

    public Like(int userId, int postId, Date createdAt) {
        this.userId = userId;
        this.postId = postId;
        this.createdAt = createdAt;
    }

    /** Likes a post the user can see and notifies the author. Returns false if already liked. */
    public static boolean like(int userId, int postId) throws SQLException {
        final Post post = Post.requireViewable(postId, userId);
        try {
            Sql.inTransaction(c -> {
                try (PreparedStatement ps = c.prepareStatement(
                        "INSERT INTO likes (user_id, post_id) VALUES (?, ?)")) {
                    ps.setInt(1, userId);
                    ps.setInt(2, postId);
                    ps.executeUpdate();
                }
                Notification.send(c, post.getAuthorId(), userId, NotificationType.LIKE, postId, null);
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

/** Removes the like AND its notification, so like/unlike/like cannot spam the author. */
public static boolean unlike(int userId, int postId) throws SQLException {
    return Sql.inTransaction(c -> {
        boolean removed;

        try (PreparedStatement ps = c.prepareStatement(
                "DELETE FROM likes WHERE user_id = ? AND post_id = ?")) {
            ps.setInt(1, userId);
            ps.setInt(2, postId);
            removed = ps.executeUpdate() > 0;
        }

        if (removed) {
            try (PreparedStatement ps = c.prepareStatement(
                    "DELETE FROM notifications WHERE actor_id = ? AND post_id = ? "
                    + "AND type = 'like' AND user_id = "
                    + "(SELECT user_id FROM posts WHERE id = ?)")) {
                ps.setInt(1, userId);
                ps.setInt(2, postId);
                ps.setInt(3, postId);
                ps.executeUpdate();
            }
        }

        return removed;
    });
}

    public static boolean isLiked(int userId, int postId) throws SQLException {
        try (Connection c = ConnectDB.getConnection();
             PreparedStatement ps = c.prepareStatement("SELECT 1 FROM likes WHERE user_id = ? AND post_id = ?")) {
            ps.setInt(1, userId);
            ps.setInt(2, postId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    public static int countByPost(int postId) throws SQLException {
        try (Connection c = ConnectDB.getConnection();
             PreparedStatement ps = c.prepareStatement("SELECT COUNT(*) FROM likes WHERE post_id = ?")) {
            ps.setInt(1, postId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    /** Empty if the viewer cannot see the post. Hides likes from users who blocked / were blocked by the viewer. */
    public static List<Like> findByPost(int postId, int viewerId, int limit, int offset) throws SQLException {
        List<Like> list = new ArrayList<>();
        if (Post.findViewable(postId, viewerId) == null) {
            return list;
        }
        String sql = "SELECT l.user_id, l.post_id, l.created_at FROM likes l WHERE l.post_id = ? "
                + "AND NOT EXISTS (SELECT 1 FROM blocked_users b "
                + "WHERE (b.blocker_id = l.user_id AND b.blocked_id = ?) "
                + "OR (b.blocker_id = ? AND b.blocked_id = l.user_id)) "
                + "ORDER BY l.created_at DESC, l.user_id LIMIT ? OFFSET ?";
        try (Connection c = ConnectDB.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, postId);
            ps.setInt(2, viewerId);
            ps.setInt(3, viewerId);
            ps.setInt(4, Sql.limit(limit));
            ps.setInt(5, Math.max(0, offset));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(new Like(rs.getInt(1), rs.getInt(2), Sql.toDate(rs.getTimestamp(3))));
                }
            }
        }
        return list;
    }

    public int getUserId() { return userId; }
    public int getPostId() { return postId; }
    public Date getCreatedAt() { return createdAt; }
}