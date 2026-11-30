package social_network.service;

import java.sql.SQLException;
import java.util.List;

import social_network.model.messaging.Conversation;
import social_network.model.messaging.Message;

/**
 * 1-to-1 chats and reading/sending messages. Group chats are created and filled by GroupService
 * (Group.create / join / leave), so there is no createConversation(memberIds) here.
 */
public class MessagingService {

    /** Opens (or creates) the chat between two users. Blocks and who_can_message are checked. */
    public Conversation openDirectChat(int userId, int otherId) throws SQLException {
        return Conversation.openDirect(userId, otherId);
    }

    /** Null if the user is not a member (missing and hidden look the same). */
    public Conversation getConversation(int conversationId, int userId) throws SQLException {
        return Conversation.findForMember(conversationId, userId);
    }

    public List<Conversation> getConversations(int userId, int limit, int offset) throws SQLException {
        return Conversation.findByUser(userId, limit, offset);
    }

    public Message sendMessage(int conversationId, int senderId, String content) throws SQLException {
        return Message.send(conversationId, senderId, content);
    }

    /** Newest first. Empty if the viewer is not a member. */
    public List<Message> getMessages(int conversationId, int viewerId, int limit, int offset) throws SQLException {
        return Message.findByConversation(conversationId, viewerId, limit, offset);
    }

    /** Marks everything in the conversation as read for this member. */
    public void markConversationRead(int conversationId, int userId) throws SQLException {
        Conversation conversation = Conversation.findForMember(conversationId, userId);
        if (conversation == null) {
            throw new SecurityException("Only members can read this conversation.");
        }
        conversation.markRead(userId);
    }

    public int getUnreadCount(int conversationId, int userId) throws SQLException {
        Conversation conversation = Conversation.findForMember(conversationId, userId);
        return conversation == null ? 0 : conversation.unreadCount(userId);
    }

    /** For the inbox badge. */
    public int getUnreadTotal(int userId) throws SQLException {
        return Conversation.unreadTotal(userId);
    }
}
