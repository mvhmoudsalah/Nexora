package social_network.service;

import java.sql.SQLException;
import java.util.List;

import social_network.graph.SocialGraph;
import social_network.model.enums.ReportReason;
import social_network.model.enums.ReportStatus;
import social_network.model.social.BlockedUser;
import social_network.model.system.Report;
import social_network.model.user.UserChecks;

/**
 * Blocking and reporting. Needs the SAME SocialGraph as SocialNetworkService, because blocking
 * deletes the friendship and both follows in the database and they must also leave the graph.
 */
public class ModerationService {

    private final SocialGraph graph;

    public ModerationService(SocialGraph graph) {
        this.graph = graph;
    }

    // ================= blocking =================

    /** Returns false if already blocked. */
    public boolean blockUser(int blockerId, int blockedId) throws SQLException {
        boolean blocked = BlockedUser.block(blockerId, blockedId);
        if (blocked) {
            graph.removeEdge(blockerId, blockedId);
            graph.removeFollow(blockerId, blockedId);
            graph.removeFollow(blockedId, blockerId);
        }
        return blocked;
    }

    public boolean unblockUser(int blockerId, int blockedId) throws SQLException {
        return BlockedUser.unblock(blockerId, blockedId);
    }

    /** True if EITHER user blocked the other. */
    public boolean isBlocked(int a, int b) throws SQLException {
        return BlockedUser.isBlockedEitherWay(a, b);
    }

    /** Users this user blocked. */
    public List<Integer> getBlockedUsers(int blockerId) throws SQLException {
        return BlockedUser.blockedBy(blockerId);
    }

    // ================= reporting (anyone) =================

    public Report reportPost(int reporterId, int postId, ReportReason reason, String details) throws SQLException {
        Report report = Report.forPost(reporterId, postId, reason, details);
        report.save();
        return report;
    }

    public Report reportUser(int reporterId, int userId, ReportReason reason, String details) throws SQLException {
        Report report = Report.forUser(reporterId, userId, reason, details);
        report.save();
        return report;
    }

    public List<Report> getMyReports(int reporterId, int limit, int offset) throws SQLException {
        return Report.findByReporter(reporterId, limit, offset);
    }

    // ================= moderation (moderators only) =================

    public boolean isModerator(int userId) throws SQLException {
        return UserChecks.isModerator(userId);
    }

    /** The queue, oldest first. */
    public List<Report> getReports(int moderatorId, ReportStatus status, int limit, int offset) throws SQLException {
        return Report.findByStatus(moderatorId, status, limit, offset);
    }

    public int countReports(int moderatorId, ReportStatus status) throws SQLException {
        return Report.countByStatus(moderatorId, status);
    }

    public List<Report> getReportsOnPost(int moderatorId, int postId) throws SQLException {
        return Report.findByPost(moderatorId, postId);
    }

    public List<Report> getReportsOnUser(int moderatorId, int userId) throws SQLException {
        return Report.findByReportedUser(moderatorId, userId);
    }

    /** REVIEWING, RESOLVED or DISMISSED. */
    public Report resolveReport(int moderatorId, int reportId, ReportStatus status) throws SQLException {
        Report report = Report.findById(moderatorId, reportId);
        if (report == null) {
            throw new IllegalArgumentException("Report not found.");
        }
        report.resolve(moderatorId, status);
        return report;
    }

    public boolean deleteReport(int moderatorId, int reportId) throws SQLException {
        Report report = Report.findById(moderatorId, reportId);
        return report != null && report.delete(moderatorId);
    }
}