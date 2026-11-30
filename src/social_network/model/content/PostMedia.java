package social_network.model.content;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

import social_network.database.ConnectDB;
import social_network.database.Sql;
import social_network.model.enums.MediaType;

/** Table: POST_MEDIA (id, post_id, media_url, media_type). */
public class PostMedia {

    public static final int MAX_PER_POST = 10;

    private final int id;
    private final int postId;
    private final String mediaUrl;
    private final MediaType mediaType;

    public PostMedia(int id, int postId, String mediaUrl, MediaType mediaType) {
        if (!Sql.isHttpUrl(mediaUrl, 500)) {
            throw new IllegalArgumentException("Media URL must be an http or https link (500 characters at most).");
        }
        if (mediaType == null) {
            throw new IllegalArgumentException("Media type is required.");
        }
        this.id = id;
        this.postId = postId;
        this.mediaUrl = mediaUrl.trim();
        this.mediaType = mediaType;
    }

/** Only the post author can attach media. At most 10 files per post. */
public static PostMedia add(int editorId, int postId, String mediaUrl, MediaType mediaType) throws SQLException {
    new PostMedia(0, postId, mediaUrl, mediaType);       // validates the input first
    final String url = mediaUrl.trim();
    try {
        return Sql.inTransaction(c -> {
            // Lock the post row: one add at a time per post, and owner check is race-free.
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT user_id FROM posts WHERE id = ? FOR UPDATE")) {
                ps.setInt(1, postId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        throw new IllegalArgumentException("Post does not exist.");
                    }
                    if (rs.getInt(1) != editorId) {
                        throw new SecurityException("Only the author can add media to this post.");
                    }
                }
            }
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT COUNT(*) FROM post_media WHERE post_id = ?")) {
                ps.setInt(1, postId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next() && rs.getInt(1) >= MAX_PER_POST) {
                        throw new IllegalStateException("A post can have " + MAX_PER_POST + " media files at most.");
                    }
                }
            }
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO post_media (post_id, media_url, media_type) VALUES (?, ?, ?)",
                    Statement.RETURN_GENERATED_KEYS)) {
                ps.setInt(1, postId);
                ps.setString(2, url);
                ps.setString(3, mediaType.toDb());
                ps.executeUpdate();
                return new PostMedia(Sql.generatedId(ps), postId, url, mediaType);
            }
        });
    } catch (SQLException e) {
        throw Sql.translate(e);
    }
}

public static List<PostMedia> findByPost(int postId, int viewerId) throws SQLException {
    List<PostMedia> list = new ArrayList<>();
    if (Post.findViewable(postId, viewerId) == null) {
        return list;
    }
    // ... the rest of the method stays exactly as it was
        try (Connection c = ConnectDB.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "SELECT id, post_id, media_url, media_type FROM post_media WHERE post_id = ? ORDER BY id")) {
            ps.setInt(1, postId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(new PostMedia(rs.getInt(1), rs.getInt(2), rs.getString(3),
                            MediaType.fromDb(rs.getString(4))));
                }
            }
        }
        return list;
    }

    /** Only the post author can delete media. */
    public static boolean delete(int mediaId, int requesterId) throws SQLException {
        try (Connection c = ConnectDB.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "DELETE pm FROM post_media pm JOIN posts p ON p.id = pm.post_id "
                     + "WHERE pm.id = ? AND p.user_id = ?")) {
            ps.setInt(1, mediaId);
            ps.setInt(2, requesterId);
            return ps.executeUpdate() > 0;
        }
    }

    public int getId() { return id; }
    public int getPostId() { return postId; }
    public String getMediaUrl() { return mediaUrl; }
    public MediaType getMediaType() { return mediaType; }
}