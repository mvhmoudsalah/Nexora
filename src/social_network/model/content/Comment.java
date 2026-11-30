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
import social_network.model.system.Notification;

/** OOP + DB in one class. Table: COMMENTS (id, post_id, user_id, content, created_at). */
public class Comment {

    public static final int MAX_LENGTH = 5_000;

    private int id;                 // 0 = not saved yet
    private boolean deleted;        // a deleted comment can never be saved again
    private final int postId;
    private final int authorId;
    private String content;
    private Date createdAt;

    public Comment(int postId, int authorId, String content) {
        checkContent(content);
        this.postId = postId;
        this.authorId = authorId;
        this.content = content;
    }

    private Comment(ResultSet rs) throws SQLException {
        this.id = rs.getInt("id");
        this.postId = rs.getInt("post_id");
        this.authorId = rs.getInt("user_id");
        this.content = rs.getString("content");
        this.createdAt = Sql.toDate(rs.getTimestamp("created_at"));
    }

    /** Only the author can edit. Call save() afterwards. */
    public void edit(int editorId, String newContent) {
        requireNotDeleted();
        if (editorId != authorId) {
            throw new SecurityException("Only the author can edit this comment.");
        }
        checkContent(newContent);
        this.content = newContent;
    }

    /**
     * New comment: checks that the author can see the post, inserts it and notifies the post
     * owner in ONE transaction. Existing comment: updates the content.
     */
    public void save() throws SQLException {
        requireNotDeleted();
        try {
            if (id == 0) {
                insertNew();
            } else {
                try (Connection con = ConnectDB.getConnection();
                     PreparedStatement ps = con.prepareStatement(
                             "UPDATE comments SET content = ? WHERE id = ? AND user_id = ?")) {
                    ps.setString(1, content);
                    ps.setInt(2, id);
                    ps.setInt(3, authorId);
                    if (ps.executeUpdate() == 0) {
                        throw new IllegalStateException("Comment no longer exists.");
                    }
                }
            }
        } catch (SQLException e) {
            throw Sql.translate(e);
        }
    }

    private void insertNew() throws SQLException {
        final Post post = Post.requireViewable(postId, authorId);
        final Date[] created = new Date[1];
        int newId = Sql.inTransaction(c -> {
            int generated;
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO comments (post_id, user_id, content) VALUES (?, ?, ?)",
                    Statement.RETURN_GENERATED_KEYS)) {
                ps.setInt(1, postId);
                ps.setInt(2, authorId);
                ps.setString(3, content);
                ps.executeUpdate();
                generated = Sql.generatedId(ps);
            }
            Notification.send(c, post.getAuthorId(), authorId, NotificationType.COMMENT, postId, generated);
            created[0] = Sql.readDate(c, "SELECT created_at FROM comments WHERE id = ?", generated);
            return generated;
        });
        // fields change only after the transaction committed
        this.id = newId;
        this.createdAt = created[0];
    }

   /** The comment author or the post owner can delete. */
public boolean delete(int requesterId) throws SQLException {
    if (deleted || id == 0) {
        return false;
    }

    try (Connection con = ConnectDB.getConnection();
         PreparedStatement ps = con.prepareStatement(
                 "DELETE FROM comments WHERE id = ? AND "
                 + "(user_id = ? OR EXISTS ("
                 + "SELECT 1 FROM posts WHERE posts.id = comments.post_id "
                 + "AND posts.user_id = ?))")) {

        ps.setInt(1, id);
        ps.setInt(2, requesterId);
        ps.setInt(3, requesterId);

        boolean ok = ps.executeUpdate() > 0;

        if (ok) {
            deleted = true;
        } else {
            if (requesterId != authorId && postOwner(postId) == requesterId) {
                return false;
            }

            if (requesterId != authorId) {
                throw new SecurityException(
                        "Only the comment author or the post owner can delete this.");
            }
        }

        return ok;
    } catch (SQLException e) {
        throw Sql.translate(e);
    }
}

    // ---------- finders ----------
    public static Comment findById(int id) throws SQLException {
        try (Connection con = ConnectDB.getConnection();
             PreparedStatement ps = con.prepareStatement("SELECT * FROM comments WHERE id = ?")) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? new Comment(rs) : null;
            }
        }
    }

    /**
     * Oldest first. Empty if the viewer cannot see the post. Hides comments from users who
     * blocked the viewer or were blocked by the viewer.
     */
    public static List<Comment> findByPost(int postId, int viewerId, int limit, int offset) throws SQLException {
        List<Comment> list = new ArrayList<>();
        if (Post.findViewable(postId, viewerId) == null) {
            return list;
        }
        String sql = "SELECT * FROM comments c WHERE c.post_id = ? AND NOT EXISTS ("
                + "SELECT 1 FROM blocked_users b WHERE (b.blocker_id = c.user_id AND b.blocked_id = ?) "
                + "OR (b.blocker_id = ? AND b.blocked_id = c.user_id)) "
                + "ORDER BY c.created_at ASC, c.id ASC LIMIT ? OFFSET ?";
        try (Connection con = ConnectDB.getConnection(); PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, postId);
            ps.setInt(2, viewerId);
            ps.setInt(3, viewerId);
            ps.setInt(4, Sql.limit(limit));
            ps.setInt(5, Math.max(0, offset));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(new Comment(rs));
                }
            }
        }
        return list;
    }

    public static int countByPost(int postId) throws SQLException {
        try (Connection con = ConnectDB.getConnection();
             PreparedStatement ps = con.prepareStatement("SELECT COUNT(*) FROM comments WHERE post_id = ?")) {
            ps.setInt(1, postId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    private static Integer postOwner(int postId) throws SQLException {
        try (Connection con = ConnectDB.getConnection();
             PreparedStatement ps = con.prepareStatement("SELECT user_id FROM posts WHERE id = ?")) {
            ps.setInt(1, postId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : null;
            }
        }
    }

    private void requireNotDeleted() {
        if (deleted) {
            throw new IllegalStateException("This comment was deleted.");
        }
    }

    private static void checkContent(String c) {
        if (c == null || c.isBlank()) {
            throw new IllegalArgumentException("Comment cannot be empty.");
        }
        if (c.length() > MAX_LENGTH) {
            throw new IllegalArgumentException("Comment is too long (" + MAX_LENGTH + " characters maximum).");
        }
    }

    public int getId() { return id; }
    public int getPostId() { return postId; }
    public int getAuthorId() { return authorId; }
    public String getContent() { return content; }
    public Date getCreatedAt() { return createdAt; }
}