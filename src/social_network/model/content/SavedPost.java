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

/** Table: SAVED_POSTS (user_id, post_id, saved_at). */
public class SavedPost {
    private final int userId;
    private final int postId;
    private final Date savedAt;

    public SavedPost(int userId, int postId, Date savedAt) {
        this.userId = userId;
        this.postId = postId;
        this.savedAt = savedAt;
    }

    /** Bookmarks a post the user can see. Returns false if it was already saved. */
    public static boolean save(int userId, int postId) throws SQLException {
        Post.requireViewable(postId, userId);
        try (Connection c = ConnectDB.getConnection();
             PreparedStatement ps = c.prepareStatement("INSERT INTO saved_posts (user_id, post_id) VALUES (?, ?)")) {
            ps.setInt(1, userId);
            ps.setInt(2, postId);
            ps.executeUpdate();
            return true;
        } catch (SQLException e) {
            if (Sql.isDuplicate(e)) {
                return false;
            }
            throw Sql.translate(e);
        }
    }

    public static boolean unsave(int userId, int postId) throws SQLException {
        try (Connection c = ConnectDB.getConnection();
             PreparedStatement ps = c.prepareStatement("DELETE FROM saved_posts WHERE user_id = ? AND post_id = ?")) {
            ps.setInt(1, userId);
            ps.setInt(2, postId);
            return ps.executeUpdate() > 0;
        }
    }

    public static boolean isSaved(int userId, int postId) throws SQLException {
        try (Connection c = ConnectDB.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "SELECT 1 FROM saved_posts WHERE user_id = ? AND post_id = ?")) {
            ps.setInt(1, userId);
            ps.setInt(2, postId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    /** Newest first. Posts that are no longer visible to the user (blocked, made private) are skipped by the caller via Post.canView. */
    public static List<SavedPost> findByUser(int userId, int limit, int offset) throws SQLException {
        List<SavedPost> list = new ArrayList<>();
        try (Connection c = ConnectDB.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "SELECT user_id, post_id, saved_at FROM saved_posts WHERE user_id = ? "
                     + "ORDER BY saved_at DESC LIMIT ? OFFSET ?")) {
            ps.setInt(1, userId);
            ps.setInt(2, Sql.limit(limit));
            ps.setInt(3, Math.max(0, offset));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(new SavedPost(rs.getInt(1), rs.getInt(2), Sql.toDate(rs.getTimestamp(3))));
                }
            }
        }
        return list;
    }

    public int getUserId() { return userId; }
    public int getPostId() { return postId; }
    public Date getSavedAt() { return savedAt; }
}