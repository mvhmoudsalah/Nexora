package social_network.model.system;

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

/** Table: NOTIFICATIONS. Rows are created only through send(). */
public class Notification {

    private final int id;
    private final int userId;           // recipient
    private final int actorId;          // who triggered it
    private final NotificationType type;
    private final Integer postId;
    private final Integer commentId;
    private boolean isRead;
    private final Date createdAt;

    private Notification(ResultSet rs) throws SQLException {
        this.id = rs.getInt("id");
        this.userId = rs.getInt("user_id");
        this.actorId = rs.getInt("actor_id");
        this.type = NotificationType.fromDb(rs.getString("type"));
        this.postId = Sql.getNullableInt(rs, "post_id");
        this.commentId = Sql.getNullableInt(rs, "comment_id");
        this.isRead = rs.getBoolean("is_read");
        this.createdAt = Sql.toDate(rs.getTimestamp("created_at"));
    }

    // ================= create =================

    /**
     * Creates a notification inside the caller's transaction. Returns false (and writes nothing) if:
     * the actor is the recipient, the recipient is inactive or turned notifications off,
     * or either user blocked the other.
     */
    public static boolean send(Connection c, int recipientId, int actorId, NotificationType type,
                               Integer postId, Integer commentId) throws SQLException {
        if (type == null) {
            throw new IllegalArgumentException("Notification type is required.");
        }
        if (recipientId == actorId) {
            return false;
        }
        String sql = "INSERT INTO notifications (user_id, actor_id, type, post_id, comment_id) "
                + "SELECT u.id, ?, ?, ?, ? FROM users u "
                + "LEFT JOIN user_settings s ON s.user_id = u.id "
                + "WHERE u.id = ? AND u.is_active = TRUE AND COALESCE(s.notify_enabled, TRUE) = TRUE "
                + "AND NOT EXISTS (SELECT 1 FROM blocked_users b "
                + "WHERE (b.blocker_id = u.id AND b.blocked_id = ?) "
                + "OR (b.blocker_id = ? AND b.blocked_id = u.id))";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, actorId);
            ps.setString(2, type.toDb());
            Sql.setNullableInt(ps, 3, postId);
            Sql.setNullableInt(ps, 4, commentId);
            ps.setInt(5, recipientId);
            ps.setInt(6, actorId);
            ps.setInt(7, actorId);
            return ps.executeUpdate() > 0;
        }
    }

    /** Same rules, own connection (for follow, friend request, message, etc.). */
    public static boolean send(int recipientId, int actorId, NotificationType type,
                               Integer postId, Integer commentId) throws SQLException {
        try (Connection c = ConnectDB.getConnection()) {
            return send(c, recipientId, actorId, type, postId, commentId);
        } catch (SQLException e) {
            throw Sql.translate(e);
        }
    }

    // ================= update / delete (owner only) =================

    /** Marks one of the user's own notifications as read. False if it is not theirs or is missing. */
    public static boolean markAsRead(int notificationId, int requesterId) throws SQLException {
        try (Connection c = ConnectDB.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "UPDATE notifications SET is_read = TRUE WHERE id = ? AND user_id = ?")) {
            ps.setInt(1, notificationId);
            ps.setInt(2, requesterId);
            return ps.executeUpdate() > 0;
        }
    }

    /** Saves first, then changes the object. */
    public void markAsRead(int requesterId) throws SQLException {
        if (requesterId != userId) {
            throw new SecurityException("This notification belongs to another user.");
        }
        if (markAsRead(id, requesterId)) {
            this.isRead = true;
        }
    }

    public static int markAllAsRead(int userId) throws SQLException {
        try (Connection c = ConnectDB.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "UPDATE notifications SET is_read = TRUE WHERE user_id = ? AND is_read = FALSE")) {
            ps.setInt(1, userId);
            return ps.executeUpdate();
        }
    }

    public static boolean delete(int notificationId, int requesterId) throws SQLException {
        try (Connection c = ConnectDB.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "DELETE FROM notifications WHERE id = ? AND user_id = ?")) {
            ps.setInt(1, notificationId);
            ps.setInt(2, requesterId);
            return ps.executeUpdate() > 0;
        }
    }

    // ================= finders =================

    public static List<Notification> findByUser(int userId, boolean unreadOnly) throws SQLException {
        return findByUser(userId, unreadOnly, 50, 0);
    }

    /** Newest first (uses idx_notif_user). */
    public static List<Notification> findByUser(int userId, boolean unreadOnly, int limit, int offset)
            throws SQLException {
        String sql = "SELECT * FROM notifications WHERE user_id = ? "
                + (unreadOnly ? "AND is_read = FALSE " : "")
                + "ORDER BY created_at DESC, id DESC LIMIT ? OFFSET ?";
        List<Notification> list = new ArrayList<>();
        try (Connection c = ConnectDB.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, userId);
            ps.setInt(2, Sql.limit(limit));
            ps.setInt(3, Math.max(0, offset));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(new Notification(rs));
                }
            }
        }
        return list;
    }

    public static int countUnread(int userId) throws SQLException {
        try (Connection c = ConnectDB.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "SELECT COUNT(*) FROM notifications WHERE user_id = ? AND is_read = FALSE")) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    // ================= getters =================
    public int getId() { return id; }
    public int getUserId() { return userId; }
    public int getActorId() { return actorId; }
    public NotificationType getType() { return type; }
    public Integer getPostId() { return postId; }
    public Integer getCommentId() { return commentId; }
    public boolean isRead() { return isRead; }
    public Date getCreatedAt() { return createdAt; }
}