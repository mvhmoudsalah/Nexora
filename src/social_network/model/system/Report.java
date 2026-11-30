package social_network.model.system;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import social_network.database.ConnectDB;
import social_network.database.Sql;
import social_network.model.content.Post;
import social_network.model.enums.ReportReason;
import social_network.model.enums.ReportStatus;
import social_network.model.user.User;
import social_network.model.user.UserChecks;

/**
 * OOP + DB in one class. Table: REPORTS. A report targets exactly ONE thing: a post OR a user
 * (enforced by trigger trg_reports_*). Anyone can file a report; only moderators can read the
 * queue and change a status.
 */
public class Report {

    public static final int MAX_DETAILS = 2_000;

    private int id;                       // 0 = not saved yet
    private final int reporterId;
    private final Integer postId;
    private final Integer reportedUserId;
    private final ReportReason reason;
    private final String details;
    private ReportStatus status = ReportStatus.OPEN;
    private Date createdAt;
    private Date resolvedAt;
    private Integer reviewedBy;           // moderator who last changed the status

    // ---------- constructors (use the factories below) ----------
    private Report(int reporterId, Integer postId, Integer reportedUserId, ReportReason reason, String details) {
        if ((postId == null) == (reportedUserId == null)) {
            throw new IllegalArgumentException("A report must target exactly one post or one user");
        }
        if (reason == null) throw new IllegalArgumentException("Reason is required");
        if (details != null && details.length() > MAX_DETAILS) {
            throw new IllegalArgumentException("Details can have " + MAX_DETAILS + " characters at most.");
        }
        this.reporterId = reporterId;
        this.postId = postId;
        this.reportedUserId = reportedUserId;
        this.reason = reason;
        this.details = details == null || details.isBlank() ? null : details.trim();
    }

    private Report(ResultSet rs) throws SQLException {
        this.id = rs.getInt("id");
        this.reporterId = rs.getInt("reporter_id");
        this.postId = Sql.getNullableInt(rs, "post_id");
        this.reportedUserId = Sql.getNullableInt(rs, "reported_user_id");
        this.reason = ReportReason.fromDb(rs.getString("reason"));
        this.details = rs.getString("details");
        this.status = ReportStatus.fromDb(rs.getString("status"));
        this.createdAt = Sql.toDate(rs.getTimestamp("created_at"));
        this.resolvedAt = Sql.toDate(rs.getTimestamp("resolved_at"));
        this.reviewedBy = Sql.getNullableInt(rs, "reviewed_by");
    }

    // ---------- factories ----------
    public static Report forPost(int reporterId, int postId, ReportReason reason, String details) {
        return new Report(reporterId, postId, null, reason, details);
    }

    public static Report forUser(int reporterId, int reportedUserId, ReportReason reason, String details) {
        if (reporterId == reportedUserId) throw new IllegalArgumentException("You cannot report yourself");
        return new Report(reporterId, null, reportedUserId, reason, details);
    }

    public boolean isPostReport() { return postId != null; }

    // ---------- filing ----------

    /**
     * Files a NEW report. A post report needs a post the reporter can see (and not their own);
     * a user report needs an active user. A duplicate report throws DuplicateEntryException.
     */
    public void save() throws SQLException {
        if (id != 0) {
            throw new IllegalStateException("Use resolve(moderatorId, status) to change a saved report.");
        }
        try {
            if (postId != null) {
                Post p = Post.requireViewable(postId, reporterId);
                if (p.getAuthorId() == reporterId) {
                    throw new IllegalArgumentException("You cannot report your own post.");
                }
            } else if (!User.isActive(reportedUserId)) {
                throw new IllegalArgumentException("User not found.");
            }
            String sql = "INSERT INTO reports (reporter_id, post_id, reported_user_id, reason, details) "
                    + "VALUES (?, ?, ?, ?, ?)";
            try (Connection con = ConnectDB.getConnection();
                 PreparedStatement ps = con.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                ps.setInt(1, reporterId);
                Sql.setNullableInt(ps, 2, postId);
                Sql.setNullableInt(ps, 3, reportedUserId);
                ps.setString(4, reason.toDb());
                Sql.setNullableString(ps, 5, details);
                ps.executeUpdate();
                int newId = Sql.generatedId(ps);
                this.createdAt = Sql.readDate(con, "SELECT created_at FROM reports WHERE id = ?", newId);
                this.id = newId;
            }
        } catch (SQLException e) {
            throw Sql.translate(e);
        }
    }

    // ---------- moderation (moderators only) ----------

    /** REVIEWING, RESOLVED or DISMISSED. The last two stamp resolved_at. Saves first, then changes the object. */
    public void resolve(int moderatorId, ReportStatus newStatus) throws SQLException {
        UserChecks.requireModerator(moderatorId);
        if (id == 0) {
            throw new IllegalStateException("Save the report first.");
        }
        if (newStatus == null || newStatus == ReportStatus.OPEN) {
            throw new IllegalArgumentException("Choose reviewing, resolved or dismissed.");
        }
        boolean closing = newStatus == ReportStatus.RESOLVED || newStatus == ReportStatus.DISMISSED;
        String sql = "UPDATE reports SET status = ?, reviewed_by = ?, resolved_at = "
                + (closing ? "CURRENT_TIMESTAMP" : "NULL") + " WHERE id = ?";
        try (Connection con = ConnectDB.getConnection(); PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, newStatus.toDb());
            ps.setInt(2, moderatorId);
            ps.setInt(3, id);
            if (ps.executeUpdate() == 0) {
                throw new IllegalStateException("Report no longer exists.");
            }
            this.status = newStatus;
            this.reviewedBy = moderatorId;
            this.resolvedAt = closing ? Sql.readDate(con, "SELECT resolved_at FROM reports WHERE id = ?", id) : null;
        }
    }

    public boolean delete(int moderatorId) throws SQLException {
        UserChecks.requireModerator(moderatorId);
        if (id == 0) return false;
        try (Connection con = ConnectDB.getConnection();
             PreparedStatement ps = con.prepareStatement("DELETE FROM reports WHERE id = ?")) {
            ps.setInt(1, id);
            boolean ok = ps.executeUpdate() > 0;
            if (ok) id = 0;
            return ok;
        }
    }

    // ---------- finders ----------

    /** Moderators only. */
    public static Report findById(int moderatorId, int id) throws SQLException {
        UserChecks.requireModerator(moderatorId);
        try (Connection con = ConnectDB.getConnection();
             PreparedStatement ps = con.prepareStatement("SELECT * FROM reports WHERE id = ?")) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) { return rs.next() ? new Report(rs) : null; }
        }
    }

    /** The moderation queue, oldest first (uses idx_reports_status). Moderators only. */
    public static List<Report> findByStatus(int moderatorId, ReportStatus status, int limit, int offset)
            throws SQLException {
        UserChecks.requireModerator(moderatorId);
        return query("SELECT * FROM reports WHERE status = ? ORDER BY created_at ASC, id ASC LIMIT ? OFFSET ?",
                status.toDb(), limit, offset);
    }

    /** All reports on a post (uses idx_reports_post). Moderators only. */
    public static List<Report> findByPost(int moderatorId, int postId) throws SQLException {
        UserChecks.requireModerator(moderatorId);
        return query("SELECT * FROM reports WHERE post_id = ? ORDER BY created_at DESC LIMIT ? OFFSET ?",
                postId, 200, 0);
    }

    /** All reports on a user (uses idx_reports_user). Moderators only. */
    public static List<Report> findByReportedUser(int moderatorId, int userId) throws SQLException {
        UserChecks.requireModerator(moderatorId);
        return query("SELECT * FROM reports WHERE reported_user_id = ? ORDER BY created_at DESC LIMIT ? OFFSET ?",
                userId, 200, 0);
    }

    /** The reports a user filed themselves. */
    public static List<Report> findByReporter(int reporterId, int limit, int offset) throws SQLException {
        return query("SELECT * FROM reports WHERE reporter_id = ? ORDER BY created_at DESC LIMIT ? OFFSET ?",
                reporterId, limit, offset);
    }

    public static int countByStatus(int moderatorId, ReportStatus status) throws SQLException {
        UserChecks.requireModerator(moderatorId);
        try (Connection con = ConnectDB.getConnection();
             PreparedStatement ps = con.prepareStatement("SELECT COUNT(*) FROM reports WHERE status = ?")) {
            ps.setString(1, status.toDb());
            try (ResultSet rs = ps.executeQuery()) { return rs.next() ? rs.getInt(1) : 0; }
        }
    }

    private static List<Report> query(String sql, Object param, int limit, int offset) throws SQLException {
        List<Report> list = new ArrayList<>();
        try (Connection con = ConnectDB.getConnection(); PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setObject(1, param);
            ps.setInt(2, Sql.limit(limit));
            ps.setInt(3, Math.max(0, offset));
            try (ResultSet rs = ps.executeQuery()) { while (rs.next()) list.add(new Report(rs)); }
        }
        return list;
    }

    // ---------- getters ----------
    public int getId() { return id; }
    public int getReporterId() { return reporterId; }
    public Integer getPostId() { return postId; }
    public Integer getReportedUserId() { return reportedUserId; }
    public ReportReason getReason() { return reason; }
    public String getDetails() { return details; }
    public ReportStatus getStatus() { return status; }
    public Date getCreatedAt() { return createdAt; }
    public Date getResolvedAt() { return resolvedAt; }
    public Integer getReviewedBy() { return reviewedBy; }
}
