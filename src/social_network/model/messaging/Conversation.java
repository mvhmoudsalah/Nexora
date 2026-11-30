package social_network.model.messaging;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import social_network.database.ConnectDB;
import social_network.database.DbUtil;
import social_network.database.Sql;
import social_network.model.enums.WhoCanMessage;
import social_network.model.social.BlockedUser;
import social_network.model.social.Friendship;
import social_network.model.user.UserChecks;

/**
 * Table: CONVERSATIONS. A 1-to-1 chat has direct_key ("smallId:largeId", one per pair);
 * a group chat has group_id (created together with the group).
 */
public class Conversation {
    private final int id;
    private final Integer groupId;                  // null = 1-to-1 chat
    private final Date createdAt;
    private final Set<Integer> members = new LinkedHashSet<>();

    private Conversation(int id, Integer groupId, Date createdAt) {
        this.id = id;
        this.groupId = groupId;
        this.createdAt = createdAt;
    }

    // ================= open / create =================

    /**
     * Opens the 1-to-1 chat between two users (creates it if needed). Refused when either user blocked
     * the other, or when the other user's who_can_message setting does not allow this sender.
     */
    public static Conversation openDirect(int userId, int otherId) throws SQLException {
        if (userId == otherId) {
            throw new IllegalArgumentException("You cannot message yourself.");
        }
        final String key = Math.min(userId, otherId) + ":" + Math.max(userId, otherId);
        try {
            return Sql.inTransaction(c -> {
                UserChecks.requireActive(c, otherId);
                checkCanMessage(c, userId, otherId);
                Integer existing = idByDirectKey(c, key);
                int convId;
                if (existing != null) {
                    convId = existing;
                } else {
                    convId = insertConversation(c, key, null);
                    ConversationMember.add(c, convId, userId);
                    ConversationMember.add(c, convId, otherId);
                }
                return load(c, convId);
            });
        } catch (SQLException e) {
            if (Sql.isDuplicate(e)) {                       // both users opened it at the same moment
                try (Connection c = ConnectDB.getConnection()) {
                    return load(c, idByDirectKey(c, key));
                }
            }
            throw Sql.translate(e);
        }
    }

    /** Used by Group.create inside its transaction. Returns the new conversation id. */
    public static int createForGroup(Connection c, int groupId) throws SQLException {
        return insertConversation(c, null, groupId);
    }

    // ================= behaviour =================

    public Message send(int senderId, String content) throws SQLException {
        return Message.send(id, senderId, content);
    }

    /** Newest first; empty if the viewer is not a member. */
    public List<Message> getMessages(int viewerId, int limit, int offset) throws SQLException {
        return Message.findByConversation(id, viewerId, limit, offset);
    }

    /** Messages from other people after the user's last read position. */
    public int unreadCount(int userId) throws SQLException {
        return DbUtil.count("SELECT COUNT(*) FROM messages m JOIN conversation_members cm "
                + "ON cm.conversation_id = m.conversation_id AND cm.user_id = ? "
                + "WHERE m.conversation_id = ? AND m.id > cm.last_read_message_id AND m.sender_id <> ?",
                userId, id, userId);
    }

    /** Unread messages across ALL the user's conversations (for the inbox badge). */
    public static int unreadTotal(int userId) throws SQLException {
        return DbUtil.count("SELECT COUNT(*) FROM messages m JOIN conversation_members cm "
                + "ON cm.conversation_id = m.conversation_id AND cm.user_id = ? "
                + "WHERE m.id > cm.last_read_message_id AND m.sender_id <> ?", userId, userId);
    }

    /** Marks everything as read for this member. */
    public void markRead(int userId) throws SQLException {

    if (!ConversationMember.isMember(id, userId)) {
        throw new SecurityException("Only members can read this conversation.");
    }

    Sql.inTransaction(c -> {

        DbUtil.execute(c,
                "UPDATE conversation_members "
                + "SET last_read_message_id = "
                + "(SELECT COALESCE(MAX(id), 0) FROM messages WHERE conversation_id = ?) "
                + "WHERE conversation_id = ? AND user_id = ?",
                id, id, userId);

        return Boolean.TRUE;
    });
    }

    // ================= finders =================

    /** The conversation if the user is a member, otherwise null (missing and hidden look the same). */
    public static Conversation findForMember(int conversationId, int userId) throws SQLException {
        try (Connection c = ConnectDB.getConnection()) {
            Conversation conv = load(c, conversationId);
            return conv != null && conv.members.contains(userId) ? conv : null;
        }
    }

    /** The user's conversations, most recent activity first. */
    public static List<Conversation> findByUser(int userId, int limit, int offset) throws SQLException {
        List<Conversation> list = new ArrayList<>();
        String sql = "SELECT cm.conversation_id FROM conversation_members cm WHERE cm.user_id = ? "
                + "ORDER BY COALESCE((SELECT MAX(m.created_at) FROM messages m "
                + "WHERE m.conversation_id = cm.conversation_id), cm.joined_at) DESC, cm.conversation_id DESC "
                + "LIMIT ? OFFSET ?";
        try (Connection c = ConnectDB.getConnection()) {
            List<Integer> ids = new ArrayList<>();
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                ps.setInt(1, userId);
                ps.setInt(2, Sql.limit(limit));
                ps.setInt(3, Math.max(0, offset));
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        ids.add(rs.getInt(1));
                    }
                }
            }
            for (int convId : ids) {
                list.add(load(c, convId));
            }
        }
        return list;
    }

    // ================= package helpers =================

    /** Block + who_can_message rules, shared by openDirect and Message.send. */
    static void checkCanMessage(Connection c, int senderId, int recipientId) throws SQLException {
        if (BlockedUser.isBlockedEitherWay(c, senderId, recipientId)) {
            throw new IllegalArgumentException("You cannot message this user.");
        }
        WhoCanMessage rule = UserChecks.whoCanMessage(c, recipientId);
        if (rule == WhoCanMessage.NOBODY
                || (rule == WhoCanMessage.FRIENDS && !Friendship.areFriends(c, senderId, recipientId))) {
            throw new SecurityException("This user does not accept messages from you.");
        }
    }

    private static Integer idByDirectKey(Connection c, String key) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT id FROM conversations WHERE direct_key = ?")) {
            ps.setString(1, key);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : null;
            }
        }
    }

    private static int insertConversation(Connection c, String directKey, Integer groupId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "INSERT INTO conversations (direct_key, group_id) VALUES (?, ?)", Statement.RETURN_GENERATED_KEYS)) {
            Sql.setNullableString(ps, 1, directKey);
            Sql.setNullableInt(ps, 2, groupId);
            ps.executeUpdate();
            return Sql.generatedId(ps);
        }
    }

    private static Conversation load(Connection c, int id) throws SQLException {
        Conversation conv = null;
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT id, group_id, created_at FROM conversations WHERE id = ?")) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    conv = new Conversation(rs.getInt("id"), Sql.getNullableInt(rs, "group_id"),
                            Sql.toDate(rs.getTimestamp("created_at")));
                }
            }
        }
        if (conv != null) {
            conv.members.addAll(ConversationMember.memberIds(c, id));
        }
        return conv;
    }

    public boolean isMember(int userId) { return members.contains(userId); }
    public boolean isGroupChat() { return groupId != null; }
    public Integer getGroupId() { return groupId; }
    public Set<Integer> getMembers() { return Collections.unmodifiableSet(members); }
    public int getId() { return id; }
    public Date getCreatedAt() { return createdAt; }
}
