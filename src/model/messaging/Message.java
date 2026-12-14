package model.messaging;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import database.ConnectDB;
import database.DbUtil;
import database.Sql;
import model.enums.NotificationType;
import model.system.Notification;
import model.user.UserChecks;
import security.MessageCrypto;

/** Table: MESSAGES. Sending checks membership, blocks and the receiver's who_can_message setting. */
public class Message {

    public static final int MAX_LENGTH = 5_000;

    private final int id, conversationId, senderId;
    private final String content;
    private Date createdAt;
    private boolean isRead;

    public Message(int id, int conversationId, int senderId, String content) {
        this(id, conversationId, senderId, checkContent(content), new Date(), false);
    }

    private Message(int id, int conversationId, int senderId, String content, Date createdAt, boolean isRead) {
        this.id = id;
        this.conversationId = conversationId;
        this.senderId = senderId;
        this.content = content;
        this.createdAt = createdAt;
        this.isRead = isRead;
    }

    /**
     * Saves a message (encrypted) and notifies the other members in ONE transaction. A member who still has an
     * unread message notification from this sender is not notified again (no spam).
     */
    public static Message send(int conversationId, int senderId, String content) throws SQLException {
        final String text = checkContent(content);
        try {
            return Sql.inTransaction(c -> {
                boolean found = false;
                boolean isGroup = false;
                try (PreparedStatement ps = c.prepareStatement("SELECT group_id FROM conversations WHERE id = ?")) {
                    ps.setInt(1, conversationId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) {
                            found = true;
                            isGroup = rs.getObject(1) != null;
                        }
                    }
                }
                if (!found) {
                    throw new IllegalArgumentException("Conversation not found.");
                }
                List<Integer> members = ConversationMember.memberIds(c, conversationId);
                if (!members.contains(senderId)) {
                    throw new SecurityException("Only members can send messages.");
                }
                if (!isGroup) {
                    for (int other : members) {
                        if (other != senderId) {
                            UserChecks.requireActive(c, other);
                            Conversation.checkCanMessage(c, senderId, other);
                        }
                    }
                }
                int newId;
                try (PreparedStatement ps = c.prepareStatement(
                        "INSERT INTO messages (conversation_id, sender_id, content) VALUES (?, ?, ?)",
                        Statement.RETURN_GENERATED_KEYS)) {
                    ps.setInt(1, conversationId);
                    ps.setInt(2, senderId);
                    ps.setString(3, MessageCrypto.encrypt(text, conversationId, senderId));
                    ps.executeUpdate();
                    newId = Sql.generatedId(ps);
                }
                for (int member : members) {
                    if (member != senderId && !DbUtil.exists(c, "SELECT 1 FROM notifications WHERE user_id = ? "
                            + "AND actor_id = ? AND type = 'message' AND is_read = FALSE", member, senderId)) {
                        Notification.send(c, member, senderId, NotificationType.MESSAGE, null, null);
                    }
                }
                Date created = Sql.readDate(c, "SELECT created_at FROM messages WHERE id = ?", newId);
                return new Message(newId, conversationId, senderId, text, created, false);
            });
        } catch (SQLException e) {
            throw Sql.translate(e);
        }
    }

    /**
     * Newest first. Empty if the viewer is not a member. Hides messages from users who blocked the
     * viewer or were blocked by the viewer.
     */
    public static List<Message> findByConversation(int conversationId, int viewerId, int limit, int offset)
            throws SQLException {
        List<Message> list = new ArrayList<>();
        if (!ConversationMember.isMember(conversationId, viewerId)) {
            return list;
        }
        String sql = "SELECT m.id, m.conversation_id, m.sender_id, m.content, m.created_at, m.is_read "
                + "FROM messages m WHERE m.conversation_id = ? AND (m.sender_id = ? OR NOT EXISTS ("
                + "SELECT 1 FROM blocked_users b WHERE (b.blocker_id = m.sender_id AND b.blocked_id = ?) "
                + "OR (b.blocker_id = ? AND b.blocked_id = m.sender_id))) "
                + "ORDER BY m.created_at DESC, m.id DESC LIMIT ? OFFSET ?";
        try (Connection c = ConnectDB.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, conversationId);
            ps.setInt(2, viewerId);
            ps.setInt(3, viewerId);
            ps.setInt(4, viewerId);
            ps.setInt(5, Sql.limit(limit));
            ps.setInt(6, Math.max(0, offset));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    int sender = rs.getInt(3);
                    String plain = MessageCrypto.decrypt(rs.getString(4), rs.getInt(2), sender);
                    list.add(new Message(rs.getInt(1), rs.getInt(2), sender, plain,
                            Sql.toDate(rs.getTimestamp(5)), rs.getBoolean(6)));
                }
            }
        }
        return list;
    }

    /** Marks this message as read for the specified member. */
    public void markAsRead(int readerId) throws SQLException {

        if (!ConversationMember.isMember(conversationId, readerId)) {
            throw new SecurityException("Only members can read this message.");
        }

        if (readerId == senderId) {
            return;
        }

        try (Connection c = ConnectDB.getConnection()) {

            DbUtil.execute(c,
                    "UPDATE conversation_members "
                    + "SET last_read_message_id = GREATEST(last_read_message_id, ?) "
                    + "WHERE conversation_id = ? AND user_id = ?",
                    id, conversationId, readerId);
        }
    }

    private static String checkContent(String content) {
        if (content == null || content.isBlank()) {
            throw new IllegalArgumentException("Message cannot be empty.");
        }
        if (content.length() > MAX_LENGTH) {
            throw new IllegalArgumentException("Message is too long (" + MAX_LENGTH + " characters maximum).");
        }
        return content.trim();
    }

    public int getId() { return id; }
    public int getConversationId() { return conversationId; }
    public int getSenderId() { return senderId; }
    public String getContent() { return content; }
    public Date getCreatedAt() { return createdAt; }
    public boolean isRead() { return isRead; }
}