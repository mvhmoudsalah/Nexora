package social_network.model.messaging;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import social_network.database.DbUtil;

/** One row of conversation_members. PK = (conversation_id, user_id). */
public class ConversationMember {

    private final int conversationId;
    private final int userId;
    private final Date joinedAt;

    /** New member, joined now. */
    public ConversationMember(int conversationId, int userId) {
        this(conversationId, userId, new Date());
    }

    /** Use this one when loading a row from the database. */
    public ConversationMember(int conversationId, int userId, Date joinedAt) {
        if (conversationId <= 0) {
            throw new IllegalArgumentException("Conversation id must be positive.");
        }
        if (userId <= 0) {
            throw new IllegalArgumentException("User id must be positive.");
        }
        this.conversationId = conversationId;
        this.userId = userId;
        this.joinedAt = joinedAt == null ? new Date() : new Date(joinedAt.getTime());
    }

    // ---------- DB (used by Conversation and Group inside their transactions) ----------

    /** Adds the user to the conversation. Safe to call twice. */
    public static void add(Connection c, int conversationId, int userId) throws SQLException {
        DbUtil.execute(c, "INSERT INTO conversation_members (conversation_id, user_id) VALUES (?, ?) "
                + "ON DUPLICATE KEY UPDATE conversation_id = conversation_id", conversationId, userId);
    }

    public static boolean isMember(int conversationId, int userId) throws SQLException {
        return DbUtil.exists("SELECT 1 FROM conversation_members WHERE conversation_id = ? AND user_id = ?",
                conversationId, userId);
    }

    public static List<Integer> memberIds(Connection c, int conversationId) throws SQLException {
        List<Integer> ids = new ArrayList<>();
        try (PreparedStatement ps = c.prepareStatement("SELECT user_id FROM conversation_members "
                + "WHERE conversation_id = ? ORDER BY joined_at, user_id")) {
            ps.setInt(1, conversationId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    ids.add(rs.getInt(1));
                }
            }
        }
        return ids;
    }

    public int getConversationId() {
        return conversationId;
    }

    public int getUserId() {
        return userId;
    }

    /** Returns a copy, so callers cannot change the stored date. */
    public Date getJoinedAt() {
        return new Date(joinedAt.getTime());
    }

    // Same key as the database primary key: two objects with the same
    // conversation and user are the same member.
    @Override
    public boolean equals(Object o) {
        return o instanceof ConversationMember m
                && m.conversationId == conversationId
                && m.userId == userId;
    }

    @Override
    public int hashCode() {
        return 31 * Integer.hashCode(conversationId) + Integer.hashCode(userId);
    }
}
