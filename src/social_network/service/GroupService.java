package social_network.service;

import java.sql.SQLException;
import java.util.List;

import social_network.model.enums.GroupRole;
import social_network.model.group.Group;
import social_network.model.group.GroupMember;
import social_network.model.messaging.Conversation;
import social_network.model.social.BlockedUser;

/** Groups, roles and the group chat. The model keeps group_members and conversation_members in sync. */
public class GroupService {

    public Group createGroup(int creatorId, String name, String description) throws SQLException {
        return Group.create(creatorId, name, description);
    }

    /** Owner only. */
    public boolean deleteGroup(int groupId, int requesterId) throws SQLException {
        return Group.delete(groupId, requesterId);
    }

    /** Returns false if already a member. */
    public boolean joinGroup(int groupId, int userId) throws SQLException {
        return Group.join(groupId, userId);
    }

    public boolean leaveGroup(int groupId, int userId) throws SQLException {
        return Group.leave(groupId, userId);
    }

    public boolean removeMember(int groupId, int requesterId, int targetId) throws SQLException {
        return Group.removeMember(groupId, requesterId, targetId);
    }

    /** Owner only. Role must be ADMIN or MEMBER. */
    public void changeRole(int groupId, int requesterId, int targetId, GroupRole role) throws SQLException {
        Group.changeRole(groupId, requesterId, targetId, role);
    }

    public void transferOwnership(int groupId, int ownerId, int newOwnerId) throws SQLException {
        Group.transferOwnership(groupId, ownerId, newOwnerId);
    }

    /** Null if the group does not exist, or the creator and the viewer blocked each other (and the viewer is not a member). */
    public Group getGroup(int groupId, int viewerId) throws SQLException {
        Group group = Group.findById(groupId);
        if (group == null) {
            return null;
        }
        if (!group.isMember(viewerId) && BlockedUser.isBlockedEitherWay(group.getCreatedBy(), viewerId)) {
            return null;
        }
        return group;
    }

    public List<Group> getGroupsOf(int userId) throws SQLException {
        return Group.findByUser(userId);
    }

    /** Owner first, then admins, then members. Members only. */
    public List<GroupMember> getMembers(int groupId, int requesterId) throws SQLException {
        Group group = requireGroup(groupId);
        if (!group.isMember(requesterId)) {
            throw new SecurityException("Only members can see the member list.");
        }
        return group.loadMembers();
    }

    /** The group chat, for members only. */
    public Conversation openGroupChat(int groupId, int userId) throws SQLException {
        Group group = requireGroup(groupId);
        Conversation chat = Conversation.findForMember(group.getChatId(), userId);
        if (chat == null) {
            throw new SecurityException("Only members can open the group chat.");
        }
        return chat;
    }

    private Group requireGroup(int groupId) throws SQLException {
        Group group = Group.findById(groupId);
        if (group == null) {
            throw new IllegalArgumentException("Group not found.");
        }
        return group;
    }
}