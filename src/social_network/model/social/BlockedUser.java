package social_network.model.social;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Date;
import java.util.List;

import social_network.database.DbUtil;
import social_network.database.Sql;
import social_network.model.user.UserChecks;

/** Table: BLOCKED_USERS. Blocking also cuts every other tie between the two users. */
public class BlockedUser {
    private final int blockerId, blockedId;
    private final Date createdAt;

    public BlockedUser(int blockerId, int blockedId) { this(blockerId, blockedId, new Date()); }

    public BlockedUser(int blockerId, int blockedId, Date createdAt) {
        if (blockerId == blockedId) throw new IllegalArgumentException("A user cannot block themselves.");
        this.blockerId = blockerId;
        this.blockedId = blockedId;
        this.createdAt = createdAt == null ? new Date() : createdAt;
    }

    /**
     * Blocks the user and, in ONE transaction, removes the friendship, both follows, pending
     * friend requests and the notifications the blocked user sent. Returns false if already blocked.
     */
    public static boolean block(int blockerId, int blockedId) throws SQLException {
        if (blockerId == blockedId) throw new IllegalArgumentException("A user cannot block themselves.");
        try {
            DbUtil.runInTransaction(c -> {
                UserChecks.requireActive(c, blockerId);
                        UserChecks.requireActive(c, blockedId);
                DbUtil.execute(c, "INSERT INTO blocked_users (blocker_id, blocked_id) VALUES (?, ?)",
                        blockerId, blockedId);
                DbUtil.execute(c, "DELETE FROM friendships WHERE user_a = LEAST(?, ?) AND user_b = GREATEST(?, ?)",
                        blockerId, blockedId, blockerId, blockedId);
                DbUtil.execute(c, "DELETE FROM follows WHERE (follower_id = ? AND following_id = ?) "
                        + "OR (follower_id = ? AND following_id = ?)", blockerId, blockedId, blockedId, blockerId);
                DbUtil.execute(c, "DELETE FROM friend_requests WHERE (from_id = ? AND to_id = ?) "
                        + "OR (from_id = ? AND to_id = ?)", blockerId, blockedId, blockedId, blockerId);
                DbUtil.execute(c, "DELETE FROM notifications WHERE user_id = ? AND actor_id = ?",
                        blockerId, blockedId);
            });
            return true;
        } catch (SQLException e) {
            if (Sql.isDuplicate(e)) {
                return false;
            }
            throw Sql.translate(e);
        }
    }

    public static boolean unblock(int blockerId, int blockedId) throws SQLException {
        return DbUtil.execute("DELETE FROM blocked_users WHERE blocker_id = ? AND blocked_id = ?",
                blockerId, blockedId) > 0;
    }

    /** True if EITHER user blocked the other. */
    public static boolean isBlockedEitherWay(Connection c, int a, int b) throws SQLException {
        return DbUtil.exists(c, "SELECT 1 FROM blocked_users WHERE (blocker_id = ? AND blocked_id = ?) "
                + "OR (blocker_id = ? AND blocked_id = ?)", a, b, b, a);
    }

    public static boolean isBlockedEitherWay(int a, int b) throws SQLException {
        return DbUtil.exists("SELECT 1 FROM blocked_users WHERE (blocker_id = ? AND blocked_id = ?) "
                + "OR (blocker_id = ? AND blocked_id = ?)", a, b, b, a);
    }

    /** Users this user blocked. */
    public static List<Integer> blockedBy(int blockerId) throws SQLException {
        return DbUtil.queryIds("SELECT blocked_id FROM blocked_users WHERE blocker_id = ? ORDER BY created_at DESC",
                blockerId);
    }

    /** Everyone with a block in EITHER direction with this user (used to filter recommendations). */
    public static List<Integer> relatedIds(int userId) throws SQLException {
        return DbUtil.queryIds("SELECT blocked_id FROM blocked_users WHERE blocker_id = ? "
                + "UNION SELECT blocker_id FROM blocked_users WHERE blocked_id = ?", userId, userId);
    }

    public int getBlockerId() { return blockerId; }
    public int getBlockedId() { return blockedId; }
    public Date getCreatedAt() {
    return new Date(createdAt.getTime());}
}
