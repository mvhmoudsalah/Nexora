package social_network.model.group;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import social_network.database.ConnectDB;
import social_network.database.DbUtil;
import social_network.database.Sql;
import social_network.model.enums.GroupRole;
import social_network.model.messaging.ConversationMember;
import social_network.model.social.BlockedUser;
import social_network.model.user.UserChecks;

/**
 * Tables: GROUPS + GROUP_MEMBERS. Every group has one group chat (CONVERSATIONS.group_id); members are
 * added to and removed from the chat together with the group.
 */
public class Group {
    public static final int MAX_DESCRIPTION = 2_000;

    private final int id, createdBy;
    private final String name, description;
    private final Date createdAt;

    private Group(int id, int createdBy, String name, String description, Date createdAt) {
        this.id = id;
        this.createdBy = createdBy;
        this.name = name;
        this.description = description;
        this.createdAt = createdAt;
    }

    // ================= create / delete =================

    /** Creates the group, makes the creator OWNER and creates the group chat, in ONE transaction. */
    public static Group create(int creatorId, String name, String description) throws SQLException {
        final String n = cleanName(name);
        final String d = cleanDescription(description);
        try {
            return Sql.inTransaction(c -> {
                UserChecks.requireActive(c, creatorId);
                int groupId;
                try (PreparedStatement ps = c.prepareStatement(
                        "INSERT INTO `groups` (created_by, name, description) VALUES (?, ?, ?)",
                        Statement.RETURN_GENERATED_KEYS)) {
                    ps.setInt(1, creatorId);
                    ps.setString(2, n);
                    Sql.setNullableString(ps, 3, d);
                    ps.executeUpdate();
                    groupId = Sql.generatedId(ps);
                }
                DbUtil.execute(c, "INSERT INTO group_members (group_id, user_id, role) VALUES (?, ?, 'owner')",
                        groupId, creatorId);
                int convId = social_network.model.messaging.Conversation.createForGroup(c, groupId);
                ConversationMember.add(c, convId, creatorId);
                return findById(c, groupId);
            });
        } catch (SQLException e) {
            throw Sql.translate(e);
        }
    }

    /** Only the owner. Members, chat and messages go with it (ON DELETE CASCADE). */
    public static boolean delete(int groupId, int requesterId) throws SQLException {
        return Sql.inTransaction(c -> {
            if (roleOf(c, groupId, requesterId) != GroupRole.OWNER) {
                throw new SecurityException("Only the owner can delete the group.");
            }
            return DbUtil.execute(c, "DELETE FROM `groups` WHERE id = ?", groupId) > 0;
        });
    }

    // ================= membership =================

    /** Joins the group and its chat. Returns false if already a member. Hidden if the owner blocked the user. */
    public static boolean join(int groupId, int userId) throws SQLException {
        try {
            Sql.inTransaction(c -> {
                UserChecks.requireActive(c, userId);
                Group g = findById(c, groupId);
                if (g == null || BlockedUser.isBlockedEitherWay(c, g.createdBy, userId)) {
                    throw new IllegalArgumentException("Group not found.");
                }
                DbUtil.execute(c, "INSERT INTO group_members (group_id, user_id) VALUES (?, ?)", groupId, userId);
                ConversationMember.add(c, chatIdOf(c, groupId), userId);
                return Boolean.TRUE;
            });
            return true;
        } catch (SQLException e) {
            if (Sql.isDuplicate(e)) {
                return false;
            }
            throw Sql.translate(e);
        }
    }

    /** Leaves the group and its chat. The owner must transfer ownership or delete the group first. */
    public static boolean leave(int groupId, int userId) throws SQLException {
        return Sql.inTransaction(c -> {
            GroupRole role = roleOf(c, groupId, userId);
            if (role == null) {
                return Boolean.FALSE;
            }
            if (role == GroupRole.OWNER) {
                throw new IllegalStateException("The owner cannot leave. Transfer ownership or delete the group.");
            }
            removeRows(c, groupId, userId);
            return Boolean.TRUE;
        });
    }

    /** Owner removes anyone; an admin removes plain members only. */
    public static boolean removeMember(int groupId, int requesterId, int targetId) throws SQLException {
        return Sql.inTransaction(c -> {
            GroupRole by = roleOf(c, groupId, requesterId);
            GroupRole target = roleOf(c, groupId, targetId);
            if (by == null || by == GroupRole.MEMBER) {
                throw new SecurityException("Only the owner or an admin can remove members.");
            }
            if (target == null) {
                return Boolean.FALSE;
            }
            if (target == GroupRole.OWNER || (target == GroupRole.ADMIN && by != GroupRole.OWNER)) {
                throw new SecurityException("You cannot remove this member.");
            }
            removeRows(c, groupId, targetId);
            return Boolean.TRUE;
        });
    }
    

    /** Only the owner. The new role must be ADMIN or MEMBER (use transferOwnership for OWNER). */
    public static void changeRole(int groupId, int requesterId, int targetId, GroupRole newRole) throws SQLException {
        if (newRole != GroupRole.ADMIN && newRole != GroupRole.MEMBER) {
            throw new IllegalArgumentException("Role must be ADMIN or MEMBER.");
        }
        
        DbUtil.runInTransaction(c -> {
            if (roleOf(c, groupId, requesterId) != GroupRole.OWNER) {
                throw new SecurityException("Only the owner can change roles.");
            }
            GroupRole current = roleOf(c, groupId, targetId);
            if (current == null) {
                throw new IllegalArgumentException("That user is not in this group.");
            }
            if (current == GroupRole.OWNER) {
                throw new IllegalArgumentException("The owner's role cannot be changed.");
            }
            DbUtil.execute(c, "UPDATE group_members SET role = ? WHERE group_id = ? AND user_id = ?",
                    newRole.toDb(), groupId, targetId);
            });
    }

   /** Owner hands the group to another member and becomes an admin. */
    public static void transferOwnership(int groupId, int ownerId, int newOwnerId) throws SQLException {
        DbUtil.runInTransaction(c -> {
            if (roleOf(c, groupId, ownerId) != GroupRole.OWNER) {
                throw new SecurityException("Only the owner can transfer ownership.");
        }
            if (ownerId == newOwnerId || roleOf(c, groupId, newOwnerId) == null) {
                throw new IllegalArgumentException("Choose another member of this group.");
        }
        DbUtil.execute(c, "UPDATE group_members SET role = 'admin' WHERE group_id = ? AND user_id = ?",
                groupId, ownerId);
        DbUtil.execute(c, "UPDATE group_members SET role = 'owner' WHERE group_id = ? AND user_id = ?",
                groupId, newOwnerId);
        DbUtil.execute(c, "UPDATE `groups` SET created_by = ? WHERE id = ?", newOwnerId, groupId);
    });
}

    // ================= finders =================

    public static Group findById(int groupId) throws SQLException {
        try (Connection c = ConnectDB.getConnection()) {
            return findById(c, groupId);
        }
    }

    public static List<Group> findByUser(int userId) throws SQLException {
        List<Group> list = new ArrayList<>();
        try (Connection c = ConnectDB.getConnection();
             PreparedStatement ps = c.prepareStatement("SELECT g.id, g.created_by, g.name, g.description, g.created_at "
                     + "FROM `groups` g JOIN group_members gm ON gm.group_id = g.id WHERE gm.user_id = ? "
                     + "ORDER BY g.name, g.id")) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(map(rs));
                }
            }
        }
        return list;
    }

    /** Owner first, then admins, then members. */
    public List<GroupMember> loadMembers() throws SQLException {
        List<GroupMember> list = new ArrayList<>();
        try (Connection c = ConnectDB.getConnection();
             PreparedStatement ps = c.prepareStatement("SELECT group_id, user_id, role, joined_at FROM group_members "
                     + "WHERE group_id = ? ORDER BY FIELD(role, 'owner', 'admin', 'member'), joined_at, user_id")) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(new GroupMember(rs.getInt(1), rs.getInt(2), GroupRole.fromDb(rs.getString(3)),
                            Sql.toDate(rs.getTimestamp(4))));
                }
            }
        }
        return list;
    }

    public boolean isMember(int userId) throws SQLException {
        return DbUtil.exists("SELECT 1 FROM group_members WHERE group_id = ? AND user_id = ?", id, userId);
    }

    /** Id of the group chat (use Conversation.findForMember to open it). */
    public int getChatId() throws SQLException {
        try (Connection c = ConnectDB.getConnection()) {
            return chatIdOf(c, id);
        }
    }

    // ================= private helpers =================

    private static Group findById(Connection c, int groupId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT id, created_by, name, description, created_at FROM `groups` WHERE id = ?")) {
            ps.setInt(1, groupId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? map(rs) : null;
            }
        }
    }

    private static Group map(ResultSet rs) throws SQLException {
        return new Group(rs.getInt(1), rs.getInt(2), rs.getString(3), rs.getString(4),
                Sql.toDate(rs.getTimestamp(5)));
    }

    private static GroupRole roleOf(Connection c, int groupId, int userId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT role FROM group_members WHERE group_id = ? AND user_id = ?")) {
            ps.setInt(1, groupId);
            ps.setInt(2, userId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? GroupRole.fromDb(rs.getString(1)) : null;
            }
        }
    }

    private static int chatIdOf(Connection c, int groupId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT id FROM conversations WHERE group_id = ?")) {
            ps.setInt(1, groupId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new IllegalStateException("Group " + groupId + " has no chat. Run the v3.1 patch.");
                }
                return rs.getInt(1);
            }
        }
    }

    private static void removeRows(Connection c, int groupId, int userId) throws SQLException {
        DbUtil.execute(c, "DELETE FROM group_members WHERE group_id = ? AND user_id = ?", groupId, userId);
        DbUtil.execute(c, "DELETE cm FROM conversation_members cm JOIN conversations cv "
                + "ON cv.id = cm.conversation_id WHERE cv.group_id = ? AND cm.user_id = ?", groupId, userId);
    }

    private static String cleanName(String name) {
        String n = name == null ? "" : name.trim();
        if (n.isEmpty() || n.length() > 100) {
            throw new IllegalArgumentException("Group name must be 1 to 100 characters.");
        }
        return n;
    }

    private static String cleanDescription(String d) {
        if (d == null || d.isBlank()) {
            return null;
        }
        if (d.length() > MAX_DESCRIPTION) {
            throw new IllegalArgumentException("Description can have " + MAX_DESCRIPTION + " characters at most.");
        }
        return d.trim();
    }

    public int getId() { return id; }
    public int getCreatedBy() { return createdBy; }
    public String getName() { return name; }
    public String getDescription() { return description; }
    public Date getCreatedAt() { return createdAt; }
}
