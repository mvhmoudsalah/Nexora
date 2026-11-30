package social_network.model.social;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import social_network.database.ConnectDB;
import social_network.database.DbUtil;
import social_network.database.DuplicateEntryException;
import social_network.database.Sql;
import social_network.model.enums.FriendRequestStatus;
import social_network.model.enums.NotificationType;
import social_network.model.system.Notification;
import social_network.model.user.UserChecks;

/** Table: FRIEND_REQUESTS. Accepting a request creates the friendship in the same transaction. */
public class FriendRequest {
    private final int id, fromId, toId;
    private FriendRequestStatus status = FriendRequestStatus.PENDING;
    private Date createdAt;
    private Date respondedAt;

    public FriendRequest(int id, int fromId, int toId) {
        if (fromId == toId) throw new IllegalArgumentException("A user cannot send a request to themselves.");
        this.id = id;
        this.fromId = fromId;
        this.toId = toId;
        this.createdAt = new Date();
    }

    private FriendRequest(ResultSet rs) throws SQLException {
        this.id = rs.getInt("id");
        this.fromId = rs.getInt("from_id");
        this.toId = rs.getInt("to_id");
        this.status = FriendRequestStatus.fromDb(rs.getString("status"));
        this.createdAt = Sql.toDate(rs.getTimestamp("created_at"));
        this.respondedAt = Sql.toDate(rs.getTimestamp("responded_at"));
    }

    // ================= instance behaviour (saves first, then changes the object) =================

    public Friendship accept(int responderId) throws SQLException {
        Friendship f = acceptById(id, responderId);
        this.status = FriendRequestStatus.ACCEPTED;
        this.respondedAt = new Date();
        return f;
    }

    public void reject(int responderId) throws SQLException {
        rejectById(id, responderId);
        this.status = FriendRequestStatus.REJECTED;
        this.respondedAt = new Date();
    }

    // ================= static operations =================

    /**
     * Sends a request and notifies the receiver. Fails if the receiver is missing/inactive, either user
     * blocked the other, or they are already friends. If the receiver ALREADY asked the sender, that
     * request is accepted instead (returned with status ACCEPTED).
     */
    public static FriendRequest send(int fromId, int toId) throws SQLException {
        if (fromId == toId) throw new IllegalArgumentException("A user cannot send a request to themselves.");
        try {
            return Sql.inTransaction(c -> {
                UserChecks.requireActive(c, toId);
                if (BlockedUser.isBlockedEitherWay(c, fromId, toId)) {
                    throw new IllegalArgumentException("You cannot send a request to this user.");
                }
                if (Friendship.areFriends(c, fromId, toId)) {
                    throw new IllegalStateException("You are already friends.");
                }
                Integer reverse = pendingId(c, toId, fromId);
                if (reverse != null) {
                    acceptInside(c, reverse, fromId);
                    return load(c, "id", reverse);
                }
                if ("pending".equals(statusOf(c, fromId, toId))) {
                    throw new DuplicateEntryException("Request already sent.", null);
                }
                // a rejected request is reset to pending (the UNIQUE(from_id, to_id) row is reused)
                DbUtil.execute(c, "INSERT INTO friend_requests (from_id, to_id) VALUES (?, ?) "
                        + "ON DUPLICATE KEY UPDATE status = 'pending', responded_at = NULL, "
                        + "created_at = CURRENT_TIMESTAMP", fromId, toId);
                Notification.send(c, toId, fromId, NotificationType.FRIEND_REQUEST, null, null);
                return loadPair(c, fromId, toId);
            });
        } catch (SQLException e) {
            throw Sql.translate(e);
        }
    }

    /** Only the receiver can accept. Creates the friendship and notifies the sender. */
    public static Friendship acceptById(int requestId, int responderId) throws SQLException {
        try {
            return Sql.inTransaction(c -> acceptInside(c, requestId, responderId));
        } catch (SQLException e) {
            throw Sql.translate(e);
        }
    }

    /** Only the receiver can reject. */
    public static void rejectById(int requestId, int responderId) throws SQLException {
        try {
            DbUtil.runInTransaction(c -> {
                lockForAnswer(c, requestId, responderId);
                DbUtil.execute(c, "UPDATE friend_requests SET status = 'rejected', "
                        + "responded_at = CURRENT_TIMESTAMP WHERE id = ?", requestId);
            });
        } catch (SQLException e) {
            throw Sql.translate(e);
        }
    }

    /** The sender takes back a pending request (its notification disappears too). */
    public static boolean cancel(int requestId, int senderId) throws SQLException {
        return Sql.inTransaction(c -> {
            DbUtil.execute(c, "DELETE n FROM notifications n JOIN friend_requests r "
                    + "ON r.to_id = n.user_id AND r.from_id = n.actor_id "
                    + "WHERE r.id = ? AND r.from_id = ? AND n.type = 'friend_request'", requestId, senderId);
            return DbUtil.execute(c, "DELETE FROM friend_requests WHERE id = ? AND from_id = ? "
                    + "AND status = 'pending'", requestId, senderId) > 0;
        });
    }

    public static FriendRequest findById(int id) throws SQLException {
        try (Connection c = ConnectDB.getConnection()) {
            return load(c, "id", id);
        }
    }

    /** Pending requests this user RECEIVED, newest first (uses idx_requests_to). */
    public static List<FriendRequest> findPendingFor(int userId, int limit, int offset) throws SQLException {
        return query("SELECT * FROM friend_requests WHERE to_id = ? AND status = 'pending' "
                + "ORDER BY created_at DESC, id DESC LIMIT ? OFFSET ?", userId, limit, offset);
    }

    /** Pending requests this user SENT, newest first. */
    public static List<FriendRequest> findSentBy(int userId, int limit, int offset) throws SQLException {
        return query("SELECT * FROM friend_requests WHERE from_id = ? AND status = 'pending' "
                + "ORDER BY created_at DESC, id DESC LIMIT ? OFFSET ?", userId, limit, offset);
    }

    // ================= private helpers =================

    private static Friendship acceptInside(Connection c, int requestId, int responderId) throws SQLException {
        int[] ends = lockForAnswer(c, requestId, responderId);
        DbUtil.execute(c, "UPDATE friend_requests SET status = 'accepted', "
                + "responded_at = CURRENT_TIMESTAMP WHERE id = ?", requestId);
        Friendship.create(c, ends[0], ends[1]);       // trigger refuses blocked pairs
        Notification.send(c, ends[0], ends[1], NotificationType.FRIEND_ACCEPT, null, null);
        return Friendship.find(c, ends[0], ends[1]);
    }

    /** Locks the row and checks: exists, belongs to the responder, still pending. Returns {from, to}. */
    private static int[] lockForAnswer(Connection c, int requestId, int responderId) throws SQLException {
        int from = 0, to = 0;
        String status = null;
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT from_id, to_id, status FROM friend_requests WHERE id = ? FOR UPDATE")) {
            ps.setInt(1, requestId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new IllegalArgumentException("Request not found.");
                }
                from = rs.getInt(1);
                to = rs.getInt(2);
                status = rs.getString(3);
            }
        }
        if (to != responderId) {
            throw new SecurityException("Only the receiver can answer this request.");
        }
        if (!"pending".equals(status)) {
            throw new IllegalStateException("Request was already answered.");
        }
        return new int[] { from, to };
    }

    private static Integer pendingId(Connection c, int from, int to) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT id FROM friend_requests "
                + "WHERE from_id = ? AND to_id = ? AND status = 'pending' FOR UPDATE")) {
            ps.setInt(1, from);
            ps.setInt(2, to);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : null;
            }
        }
    }

    private static String statusOf(Connection c, int from, int to) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT status FROM friend_requests WHERE from_id = ? AND to_id = ? FOR UPDATE")) {
            ps.setInt(1, from);
            ps.setInt(2, to);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getString(1) : null;
            }
        }
    }

    private static FriendRequest load(Connection c, String column, int value) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT * FROM friend_requests WHERE " + column + " = ?")) {
            ps.setInt(1, value);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? new FriendRequest(rs) : null;
            }
        }
    }

    private static FriendRequest loadPair(Connection c, int from, int to) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT * FROM friend_requests WHERE from_id = ? AND to_id = ?")) {
            ps.setInt(1, from);
            ps.setInt(2, to);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? new FriendRequest(rs) : null;
            }
        }
    }

    private static List<FriendRequest> query(String sql, int userId, int limit, int offset) throws SQLException {
        List<FriendRequest> list = new ArrayList<>();
        try (Connection c = ConnectDB.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, userId);
            ps.setInt(2, Sql.limit(limit));
            ps.setInt(3, Math.max(0, offset));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(new FriendRequest(rs));
                }
            }
        }
        return list;
    }

    public int getId() { return id; }
    public int getFromId() { return fromId; }
    public int getToId() { return toId; }
    public FriendRequestStatus getStatus() { return status; }
    public Date getCreatedAt() { return createdAt; }
    public Date getRespondedAt() { return respondedAt; }
}
