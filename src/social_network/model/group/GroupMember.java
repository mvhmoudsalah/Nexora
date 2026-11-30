package social_network.model.group;

import java.util.Date;

import social_network.model.enums.GroupRole;

/** One row of group_members. Roles change only through Group.changeRole / Group.transferOwnership. */
public class GroupMember {
    private final int groupId, userId;
    private GroupRole role;
    private final Date joinedAt;

    public GroupMember(int groupId, int userId, GroupRole role) {
        this(groupId, userId, role, new Date());
    }

    public GroupMember(int groupId, int userId, GroupRole role, Date joinedAt) {
        if (role == null) throw new IllegalArgumentException("Role is required.");
        this.groupId = groupId;
        this.userId = userId;
        this.role = role;
        this.joinedAt = joinedAt == null ? new Date() : joinedAt;
    }

    void setRole(GroupRole role) { this.role = role; }
    public int getGroupId() { return groupId; }
    public int getUserId() { return userId; }
    public GroupRole getRole() { return role; }
    public Date getJoinedAt() {
    return new Date(joinedAt.getTime());}
}
