package model.content;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntConsumer;
import java.util.function.ObjIntConsumer;

import database.ConnectDB;
import database.Sql;
import model.enums.PostVisibility;
import model.user.UserChecks;
import model.user.UserSettings;

public class Post {

    public static final int MAX_LENGTH = 10_000;
    private static final int DEFAULT_PAGE = 50;
    private static final int VIEWER_PARAMS = 5;
    private static final int NO_VIEWER = -1;

    private final int id;
    private final int authorId;
    private String content;
    private PostVisibility visibility;
    private final Date createdAt;
    private Date updatedAt;
    private final List<String> hashtags = new ArrayList<>();

    // Counters for the feed. Filled by readPosts() with a few batch queries (no N+1), so every post in the
    // JSON carries: likeCount, commentCount, shareCount, likedByMe, savedByMe, sharedByMe.
    private int likeCount;
    private int commentCount;
    private int shareCount;
    private boolean likedByMe;
    private boolean savedByMe;
    private boolean sharedByMe;

    public Post(int id, int authorId, String content, PostVisibility visibility,
                Date createdAt, Date updatedAt) {
        if (visibility == null) {
            throw new IllegalArgumentException("Visibility is required.");
        }
        this.id = id;
        this.authorId = authorId;
        this.content = content;
        this.visibility = visibility;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    // ================= Behaviour =================

    /** Only the author may edit. Saves content and rebuilds hashtags in one transaction. */
    public void edit(int editorId, String newContent) throws SQLException {
        requireAuthor(editorId);
        checkContent(newContent);
        save(newContent, visibility);
    }

    public void changeVisibility(int editorId, PostVisibility newVisibility) throws SQLException {
        requireAuthor(editorId);
        if (newVisibility == null) {
            throw new IllegalArgumentException("Visibility is required.");
        }
        save(content, newVisibility);
    }

    /** Uses the SAME rule as the list queries (one query, one connection). */
    public boolean canView(int viewerId) throws SQLException {
        if (viewerId == authorId) {
            return true;
        }
        try (Connection c = ConnectDB.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "SELECT 1 FROM posts p WHERE p.id = ? AND " + VISIBLE_TO_VIEWER)) {
            ps.setInt(1, id);
            bindViewer(ps, 2, viewerId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }


    /** The post if the viewer may see it, otherwise null (missing and hidden look the same). */
    public static Post findViewable(int postId, int viewerId) throws SQLException {
        try (Connection c = ConnectDB.getConnection();
             PreparedStatement ps = c.prepareStatement(SELECT_POST + "WHERE p.id = ? AND " + VISIBLE_TO_VIEWER)) {
            ps.setInt(1, postId);
            bindViewer(ps, 2, viewerId);
            List<Post> list = readPosts(c, ps, viewerId);
            return list.isEmpty() ? null : list.get(0);
        }
    }

    /** Same error for "does not exist" and "not allowed", so private ids cannot be probed. */
    public static Post requireViewable(int postId, int viewerId) throws SQLException {
        Post p = findViewable(postId, viewerId);
        if (p == null) {
            throw new IllegalArgumentException("Post not found.");
        }
        return p;
    }

    /** Only the author can delete. Comments, likes, etc. go with it (ON DELETE CASCADE). */
    public boolean delete(int requesterId) throws SQLException {
        requireAuthor(requesterId);
        try (Connection c = ConnectDB.getConnection();
             PreparedStatement ps = c.prepareStatement("DELETE FROM posts WHERE id = ? AND user_id = ?")) {
            ps.setInt(1, id);
            ps.setInt(2, requesterId);
            return ps.executeUpdate() > 0;
        }
    }

    // ================= Database: static operations =================
    /** Uses the author's default visibility from user_settings. */
    public static Post create(int authorId, String content) throws SQLException {
        UserSettings s = UserSettings.findByUserId(authorId);
            return create(authorId, content, s == null ? PostVisibility.PUBLIC : s.getPostVisibility());
    }
    
    public static Post create(int authorId, String content, PostVisibility visibility) throws SQLException {
        checkContent(content);
        if (visibility == null) {
            throw new IllegalArgumentException("Visibility is required.");
        }
        
        try {
            return Sql.inTransaction(c -> {
                UserChecks.requireActive(c, authorId);
                int newId;
                try (PreparedStatement ps = c.prepareStatement(
                        "INSERT INTO posts (user_id, content, visibility) VALUES (?, ?, ?)",
                        Statement.RETURN_GENERATED_KEYS)) {
                    ps.setInt(1, authorId);
                    ps.setString(2, content);
                    ps.setString(3, visibility.toDb());
                    ps.executeUpdate();
                    newId = Sql.generatedId(ps);
                }
                Hashtag.attach(c, newId, Hashtag.extract(content));
                return findById(c, newId);
            });
        } catch (SQLException e) {
            throw Sql.translate(e);
        }
    }

    /** Returns the post, or null. No visibility check (use findViewable / requireViewable for that). */
    public static Post findById(int id) throws SQLException {
        try (Connection c = ConnectDB.getConnection()) {
            return findById(c, id);
        }
    }

    public static List<Post> findByUser(int authorId, int viewerId) throws SQLException {
        return findByUser(authorId, viewerId, DEFAULT_PAGE, 0);
    }

    /** A user's posts, newest first, only those the viewer may see. */
    public static List<Post> findByUser(int authorId, int viewerId, int limit, int offset) throws SQLException {
        String sql = SELECT_POST + "WHERE p.user_id = ? AND " + VISIBLE_TO_VIEWER
                + " ORDER BY p.created_at DESC, p.id DESC LIMIT ? OFFSET ?";
        try (Connection c = ConnectDB.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, authorId);
            int i = bindViewer(ps, 2, viewerId);
            ps.setInt(i++, Sql.limit(limit));
            ps.setInt(i, Math.max(0, offset));
            return readPosts(c, ps, viewerId);
        }
    }

    public static List<Post> searchByHashtag(String tag, int viewerId) throws SQLException {
        return searchByHashtag(tag, viewerId, DEFAULT_PAGE, 0);
    }

    public static List<Post> searchByHashtag(String tag, int viewerId, int limit, int offset) throws SQLException {
        String clean = Hashtag.normalize(tag);
        String sql = SELECT_POST
                + "JOIN post_hashtags ph ON ph.post_id = p.id "
                + "JOIN hashtags h ON h.id = ph.hashtag_id "
                + "WHERE h.tag = ? AND " + VISIBLE_TO_VIEWER
                + " ORDER BY p.created_at DESC, p.id DESC LIMIT ? OFFSET ?";
        try (Connection c = ConnectDB.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, clean);
            int i = bindViewer(ps, 2, viewerId);
            ps.setInt(i++, Sql.limit(limit));
            ps.setInt(i, Math.max(0, offset));
            return readPosts(c, ps, viewerId);
        }
    }

    /** The user's bookmarks (newest saved first), already filtered by what they may still see. */
    public static List<Post> findSavedBy(int userId, int limit, int offset) throws SQLException {
        String sql = SELECT_POST
                + "JOIN saved_posts sp ON sp.post_id = p.id "
                + "WHERE sp.user_id = ? AND " + VISIBLE_TO_VIEWER
                + " ORDER BY sp.saved_at DESC, p.id DESC LIMIT ? OFFSET ?";
        try (Connection c = ConnectDB.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, userId);
            int i = bindViewer(ps, 2, userId);
            ps.setInt(i++, Sql.limit(limit));
            ps.setInt(i, Math.max(0, offset));
            return readPosts(c, ps, userId);
        }
    }

    // ================= private helpers =================

    private static final String SELECT_POST =
            "SELECT p.id, p.user_id, p.content, p.visibility, p.created_at, p.updated_at FROM posts p ";

    /**
     * Visible = own post, OR (author active AND no block either way AND
     * (public OR friends-only with a friendship)). Needs the viewer id 5 times (see bindViewer).
     */
    private static final String VISIBLE_TO_VIEWER =
            "(p.user_id = ? OR (EXISTS (SELECT 1 FROM users u WHERE u.id = p.user_id AND u.is_active = TRUE) "
            + "AND NOT EXISTS (SELECT 1 FROM blocked_users b WHERE (b.blocker_id = p.user_id AND b.blocked_id = ?) "
            + "OR (b.blocker_id = ? AND b.blocked_id = p.user_id)) "
            + "AND (p.visibility = 'public' OR (p.visibility = 'friends' AND EXISTS (SELECT 1 FROM friendships f "
            + "WHERE f.user_a = LEAST(p.user_id, ?) AND f.user_b = GREATEST(p.user_id, ?))))))";

    private static int bindViewer(PreparedStatement ps, int index, int viewerId) throws SQLException {
        for (int k = 0; k < VIEWER_PARAMS; k++) {
            ps.setInt(index++, viewerId);
        }
        return index;
    }

    /** Saves first, then updates the object, so a failed save leaves the object unchanged. */
    private void save(String newContent, PostVisibility newVisibility) throws SQLException {
        final List<String> tags = Hashtag.extract(newContent);
        try {
            Date updated = Sql.inTransaction(c -> {
                int rows;
                try (PreparedStatement ps = c.prepareStatement(
                    "UPDATE posts SET content = ?, visibility = ?, "
                    + "updated_at = CURRENT_TIMESTAMP WHERE id = ? AND user_id = ?")) {

                ps.setString(1, newContent);
                ps.setString(2, newVisibility.toDb());
                ps.setInt(3, id);
                ps.setInt(4, authorId);

                rows = ps.executeUpdate();
}
                if (rows == 0) {
                    throw new SQLException("Post " + id + " does not exist.");
                }
                Hashtag.detachAll(c, id);
                Hashtag.attach(c, id, tags);
                return Sql.readDate(c, "SELECT updated_at FROM posts WHERE id = ?", id);   // DB clock
            });
            this.content = newContent;
            this.visibility = newVisibility;
            this.updatedAt = updated;
            this.hashtags.clear();
            this.hashtags.addAll(tags);
        } catch (SQLException e) {
            throw Sql.translate(e);
        }
    }

    private void requireAuthor(int userId) {
        if (userId != authorId) {
            throw new SecurityException("Only the author can do this.");
        }
    }

    private static void checkContent(String content) {
        if (content == null || content.isBlank()) {
            throw new IllegalArgumentException("Post content cannot be empty.");
        }
        if (content.length() > MAX_LENGTH) {
            throw new IllegalArgumentException("Post is too long (" + MAX_LENGTH + " characters maximum).");
        }
    }

    private static Post findById(Connection c, int id) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(SELECT_POST + "WHERE p.id = ?")) {
            ps.setInt(1, id);
            List<Post> list = readPosts(c, ps, NO_VIEWER);
            return list.isEmpty() ? null : list.get(0);
        }
    }

    /** Reads posts, then loads ALL their hashtags with one extra query (no N+1). */
    private static List<Post> readPosts(Connection c, PreparedStatement ps, int viewerId) throws SQLException {
        List<Post> posts = new ArrayList<>();
        try (ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                posts.add(new Post(rs.getInt("id"), rs.getInt("user_id"), rs.getString("content"),
                        PostVisibility.fromDb(rs.getString("visibility")),
                        Sql.toDate(rs.getTimestamp("created_at")),
                        Sql.toDate(rs.getTimestamp("updated_at"))));
            }
        }
        if (posts.isEmpty()) {
            return posts;
        }
        Map<Integer, Post> byId = new HashMap<>();
        StringBuilder in = new StringBuilder();
        for (Post p : posts) {
            byId.put(p.id, p);
            in.append(in.length() == 0 ? "?" : ",?");
        }
        String sql = "SELECT ph.post_id, h.tag FROM post_hashtags ph JOIN hashtags h ON h.id = ph.hashtag_id "
                + "WHERE ph.post_id IN (" + in + ") ORDER BY h.tag";
        try (PreparedStatement tp = c.prepareStatement(sql)) {
            int i = 1;
            for (Post p : posts) {
                tp.setInt(i++, p.id);
            }
            try (ResultSet rs = tp.executeQuery()) {
                while (rs.next()) {
                    byId.get(rs.getInt(1)).hashtags.add(rs.getString(2));
                }
            }
        }
        loadCounters(c, posts, viewerId);
        return posts;
    }

    /** Counts + "did I like / save / share it" for a whole page of posts: 6 small queries. */
    private static void loadCounters(Connection c, List<Post> posts, int viewerId) throws SQLException {
        Map<Integer, Post> byId = new HashMap<>();
        for (Post p : posts) {
            byId.put(p.id, p);
        }
        counts(c, "likes", posts, (pid, n) -> byId.get(pid).likeCount = n);
        counts(c, "comments", posts, (pid, n) -> byId.get(pid).commentCount = n);
        counts(c, "shares", posts, (pid, n) -> byId.get(pid).shareCount = n);
        if (viewerId != NO_VIEWER) {
            flags(c, "likes", viewerId, posts, pid -> byId.get(pid).likedByMe = true);
            flags(c, "saved_posts", viewerId, posts, pid -> byId.get(pid).savedByMe = true);
            flags(c, "shares", viewerId, posts, pid -> byId.get(pid).sharedByMe = true);
        }
    }

    private static void counts(Connection c, String table, List<Post> posts, ObjIntConsumer<Integer> sink) throws SQLException {
        String in = String.join(",", Collections.nCopies(posts.size(), "?"));
        String sql = "SELECT post_id, COUNT(*) FROM " + table + " WHERE post_id IN (" + in + ") GROUP BY post_id";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            int i = 1;
            for (Post p : posts) {
                ps.setInt(i++, p.id);
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    sink.accept(rs.getInt(1), rs.getInt(2));
                }
            }
        }
    }

    private static void flags(Connection c, String table, int viewerId, List<Post> posts, IntConsumer sink) throws SQLException {
        String in = String.join(",", Collections.nCopies(posts.size(), "?"));
        String sql = "SELECT DISTINCT post_id FROM " + table + " WHERE user_id = ? AND post_id IN (" + in + ")";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            int i = 1;
            ps.setInt(i++, viewerId);
            for (Post p : posts) {
                ps.setInt(i++, p.id);
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    sink.accept(rs.getInt(1));
                }
            }
        }
    }

    /** Totals for many posts with ONE query. Only posts the viewer may see are returned. */
public static Map<Integer, PostStats> statsFor(java.util.Collection<Integer> postIds, int viewerId) throws SQLException {
    Map<Integer, PostStats> result = new HashMap<>();
    if (postIds == null || postIds.isEmpty()) {
        return result;
    }
    String in = String.join(",", Collections.nCopies(postIds.size(), "?"));
    String sql = "SELECT p.id, "
            + "(SELECT COUNT(*) FROM likes l WHERE l.post_id = p.id), "
            + "(SELECT COUNT(*) FROM comments c WHERE c.post_id = p.id), "
            + "(SELECT COUNT(*) FROM shares s WHERE s.post_id = p.id), "
            + "EXISTS (SELECT 1 FROM likes l2 WHERE l2.post_id = p.id AND l2.user_id = ?), "
            + "EXISTS (SELECT 1 FROM saved_posts sp WHERE sp.post_id = p.id AND sp.user_id = ?) "
            + "FROM posts p WHERE p.id IN (" + in + ") AND " + VISIBLE_TO_VIEWER;
    try (Connection c = ConnectDB.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
        int i = 1;
        ps.setInt(i++, viewerId);
        ps.setInt(i++, viewerId);
        for (int id : postIds) {
            ps.setInt(i++, id);
        }
        bindViewer(ps, i, viewerId);
        try (ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                result.put(rs.getInt(1), new PostStats(rs.getInt(2), rs.getInt(3), rs.getInt(4),
                        rs.getBoolean(5), rs.getBoolean(6)));
            }
        }
    }
    return result;
}

/** Posts this user shared, newest share first, only those the viewer may see. */
public static List<Post> findSharedBy(int sharerId, int viewerId, int limit, int offset) throws SQLException {
    String sql = SELECT_POST
            + "JOIN (SELECT post_id, MAX(created_at) AS shared_at FROM shares WHERE user_id = ? GROUP BY post_id) sh "
            + "ON sh.post_id = p.id WHERE " + VISIBLE_TO_VIEWER
            + " ORDER BY sh.shared_at DESC, p.id DESC LIMIT ? OFFSET ?";
    try (Connection c = ConnectDB.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
        ps.setInt(1, sharerId);
        int i = bindViewer(ps, 2, viewerId);
        ps.setInt(i++, Sql.limit(limit));
        ps.setInt(i, Math.max(0, offset));
        return readPosts(c, ps, viewerId);
    }
}

    // ================= Getters =================
    public int getId() { return id; }
    public int getAuthorId() { return authorId; }
    public String getContent() { return content; }
    public PostVisibility getVisibility() { return visibility; }
    public Date getCreatedAt() { return createdAt; }
    public Date getUpdatedAt() { return updatedAt; }
    public List<String> getHashtags() { return new ArrayList<>(hashtags); }
    public int getLikeCount() { return likeCount; }
    public int getCommentCount() { return commentCount; }
    public int getShareCount() { return shareCount; }
    public boolean isLikedByMe() { return likedByMe; }
    public boolean isSavedByMe() { return savedByMe; }
    public boolean isSharedByMe() { return sharedByMe; }
}