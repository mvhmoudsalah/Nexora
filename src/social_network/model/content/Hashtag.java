package social_network.model.content;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import social_network.database.ConnectDB;
import social_network.database.Sql;

/** A hashtag. One rule (letters, digits, marks, underscore; 1 to 100) is used everywhere. */
public class Hashtag {

    private static final String CH = "[\\p{L}\\p{N}\\p{M}_]";
    /** '#tag' inside text: not glued to a word or a URL, and never cut at 100 characters. */
    private static final Pattern IN_TEXT =
            Pattern.compile("(?<![\\p{L}\\p{N}\\p{M}_/&])#(" + CH + "{1,100})(?!" + CH + ")");
    private static final Pattern VALID = Pattern.compile(CH + "{1,100}");

    private final int id;
    private final String tag;
    private final Date createdAt;

    public Hashtag(int id, String tag, Date createdAt) {
        this.id = id;
        this.tag = normalize(tag);
        this.createdAt = createdAt;
    }

    /** Lowercase, no '#', NFC-normalized, same rule as the text scanner. */
    public static String normalize(String raw) {
        if (raw == null) {
            throw new IllegalArgumentException("Hashtag cannot be empty.");
        }
        String t = raw.trim();
        if (t.startsWith("#")) {
            t = t.substring(1);
        }
        t = Normalizer.normalize(t, Normalizer.Form.NFC).toLowerCase(Locale.ROOT);
        if (!VALID.matcher(t).matches()) {
            throw new IllegalArgumentException(
                    "Hashtag must be 1 to 100 letters, digits or underscores (no spaces or symbols).");
        }
        return t;
    }

    /** All hashtags in a text, in order of first appearance, no duplicates. */
    public static List<String> extract(String content) {
        if (content == null || content.isEmpty()) {
            return new ArrayList<>();
}
        Set<String> tags = new LinkedHashSet<>();
        Matcher m = IN_TEXT.matcher(content);
        while (m.find()) {
            tags.add(Normalizer.normalize(m.group(1), Normalizer.Form.NFC).toLowerCase(Locale.ROOT));
        }
        return new ArrayList<>(tags);
    }

    // ---------- DB (used by Post, inside its transaction) ----------

static void attach(Connection c, int postId, List<String> tags) throws SQLException {
    Set<String> normalizedTags = new TreeSet<>();

    for (String tag : tags) {
        normalizedTags.add(normalize(tag));
    }

    for (String tag : normalizedTags) {
        try (PreparedStatement ps = c.prepareStatement(
                "INSERT IGNORE INTO hashtags (tag) VALUES (?)")) {
            ps.setString(1, tag);
            ps.executeUpdate();
        }

        try (PreparedStatement ps = c.prepareStatement(
                "INSERT IGNORE INTO post_hashtags (post_id, hashtag_id) "
                + "SELECT ?, id FROM hashtags WHERE tag = ?")) {
            ps.setInt(1, postId);
            ps.setString(2, tag);
            ps.executeUpdate();
        }
    }
}

    static void detachAll(Connection c, int postId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("DELETE FROM post_hashtags WHERE post_id = ?")) {
            ps.setInt(1, postId);
            ps.executeUpdate();
        }
    }

    public static Hashtag findByTag(String tag) throws SQLException {
        try (Connection c = ConnectDB.getConnection();
             PreparedStatement ps = c.prepareStatement("SELECT id, tag, created_at FROM hashtags WHERE tag = ?")) {
            ps.setString(1, normalize(tag));
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? new Hashtag(rs.getInt(1), rs.getString(2), Sql.toDate(rs.getTimestamp(3))) : null;
            }
        }
    }

    /** Most used hashtags on PUBLIC posts only (private posts never leak into trends). */
    public static List<Hashtag> trending(int limit) throws SQLException {
         String sql = "SELECT h.id, h.tag, h.created_at, COUNT(*) AS uses FROM post_hashtags ph "
        + "JOIN hashtags h ON h.id = ph.hashtag_id "
        + "JOIN posts p ON p.id = ph.post_id AND p.visibility = 'public' "
        + "JOIN users u ON u.id = p.user_id AND u.is_active = TRUE "
        + "GROUP BY h.id, h.tag, h.created_at ORDER BY uses DESC, h.tag LIMIT ?";
        List<Hashtag> list = new ArrayList<>();
        try (Connection c = ConnectDB.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, Sql.limit(limit));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(new Hashtag(rs.getInt(1), rs.getString(2), Sql.toDate(rs.getTimestamp(3))));
                }
            }
        }
        return list;
    }

    public int getId() { return id; }
    public String getTag() { return tag; }
    public Date getCreatedAt() { return createdAt; }

    @Override
    public String toString() { return "#" + tag; }
}