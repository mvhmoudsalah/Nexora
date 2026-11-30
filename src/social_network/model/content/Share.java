package social_network.model.content;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import social_network.database.ConnectDB;
import social_network.database.Sql;
import social_network.model.enums.NotificationType;
import social_network.model.enums.PostVisibility;
import social_network.model.system.Notification;

/** Table: SHARES (id, user_id, post_id, created_at). A user may share the same post more than once. */
public class Share {
    private final int id;
    private final int userId;
    private final int postId;
    private final Date createdAt;

    private Share(int id, int userId, int postId, Date createdAt) {
        this.id = id;
        this.userId = userId;
        this.postId = postId;
        this.createdAt = createdAt;
    }

    /** Only PUBLIC posts can be shared. Notifies the author. */
    public static Share share(int userId, int postId) throws SQLException {
        final Post post = Post.requireViewable(postId, userId);
        if (post.getVisibility() != PostVisibility.PUBLIC) {
            throw new SecurityException("Only public posts can be shared.");
        }
        try {
            return Sql.inTransaction(c -> {
                int newId;
                try (PreparedStatement ps = c.prepareStatement(
                        "INSERT INTO shares (user_id, post_id) VALUES (?, ?)", Statement.RETURN_GENERATED_KEYS)) {
                    ps.setInt(1, userId);
                    ps.setInt(2, postId);
                    ps.executeUpdate();
                    newId = Sql.generatedId(ps);
                }
                Notification.send(c, post.getAuthorId(), userId, NotificationType.SHARE, postId, null);
                Date created = Sql.readDate(c, "SELECT created_at FROM shares WHERE id = ?", newId);
                return new Share(newId, userId, postId, created);
            });
        } catch (SQLException e) {
            throw Sql.translate(e);
        }
    }

    public static int countByPost(int postId) throws SQLException {
        try (Connection c = ConnectDB.getConnection();
             PreparedStatement ps = c.prepareStatement("SELECT COUNT(*) FROM shares WHERE post_id = ?")) {
            ps.setInt(1, postId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    /** A user's shares, newest first (uses idx_shares_user). */
    public static List<Share> findByUser(int userId, int limit, int offset) throws SQLException {
        List<Share> list = new ArrayList<>();
        try (Connection c = ConnectDB.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "SELECT id, user_id, post_id, created_at FROM shares WHERE user_id = ? "
                     + "ORDER BY created_at DESC, id DESC LIMIT ? OFFSET ?")) {
            ps.setInt(1, userId);
            ps.setInt(2, Sql.limit(limit));
            ps.setInt(3, Math.max(0, offset));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(new Share(rs.getInt(1), rs.getInt(2), rs.getInt(3), Sql.toDate(rs.getTimestamp(4))));
                }
            }
        }
        return list;
    }

    /** Only the user who shared can remove the share. */
    public static boolean delete(int shareId, int requesterId) throws SQLException {
        try (Connection c = ConnectDB.getConnection();
             PreparedStatement ps = c.prepareStatement("DELETE FROM shares WHERE id = ? AND user_id = ?")) {
            ps.setInt(1, shareId);
            ps.setInt(2, requesterId);
            return ps.executeUpdate() > 0;
        }
    }

    public int getId() { return id; }
    public int getUserId() { return userId; }
    public int getPostId() { return postId; }
    public Date getCreatedAt() { return createdAt; }
}