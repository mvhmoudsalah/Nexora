package controller;

import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;

import database.DuplicateEntryException;

import graph.GraphAlgorithms.Recommendation;
import graph.SocialGraph;
import model.content.*;
import model.enums.*;
import model.group.Group;
import model.group.GroupMember;

import model.messaging.Conversation;
import model.messaging.Message;

import model.social.FriendRequest;
import model.social.Friendship;

import model.system.Notification;
import model.system.Report;

import model.user.User;
import model.user.RememberToken;
import model.user.UserSettings;

import service.GroupService;
import service.MessagingService;
import service.ModerationService;
import service.SocialNetworkService;

/**
 * Entry point for the UI / REST layer. One ApiController = ONE logged-in session
 * (create one per client; it is not meant to be shared between users).
 *
 * Every method returns an ApiResponse and never throws: rule violations (wrong password, not allowed,
 * not found...) become ok=false with a clear message; database failures become a generic message.
 * After login(), every method acts as the logged-in user, so the UI never sends "who am I".
 */
public class ApiController {
    public ApiResponse<User> setVerified(int userId, boolean verified) {
    return call(() -> {
        model.user.UserChecks.requireOwner(requireLogin());
        User.setVerified(userId, verified);
        return socialService.getUser(userId);
    });
}

    private static final Logger LOG = Logger.getLogger(ApiController.class.getName());
    public static final int PAGE_SIZE = 20;

    private final SocialNetworkService socialService;
    private final MessagingService messagingService;
    private final GroupService groupService;
    private final ModerationService moderationService;

    private Integer currentUserId;      // null = not logged in

    // ---------- response wrapper ----------

    public record ApiResponse<T>(boolean ok, T data, String error) {
        public static <T> ApiResponse<T> success(T data) { return new ApiResponse<>(true, data, null); }
        public static <T> ApiResponse<T> fail(String message) { return new ApiResponse<>(false, null, message); }
    }

    @FunctionalInterface
    private interface Work<T> {
        T run() throws SQLException;
    }

    // ---------- construction ----------

    /** Builds all services around ONE shared SocialGraph (loaded from the database). */
    public ApiController() throws SQLException {
        SocialGraph graph = new SocialGraph();
        this.socialService = new SocialNetworkService(graph);
        this.messagingService = new MessagingService();
        this.groupService = new GroupService();
        this.moderationService = new ModerationService(graph);
    }

    /** For tests: bring your own services. */
    public ApiController(SocialNetworkService social, MessagingService messaging,
                         GroupService groups, ModerationService moderation) {
        this.socialService = social;
        this.messagingService = messaging;
        this.groupService = groups;
        this.moderationService = moderation;
    }

    // ================= account =================

    public ApiResponse<User> register(String username, String email, String password) {
        return call(() -> socialService.register(username, email, password));
    }

    /** Username OR email. On success the session belongs to that user. */
    public ApiResponse<User> login(String usernameOrEmail, String password) {
        return call(() -> {
            User user = socialService.login(usernameOrEmail, password);
            if (user == null) {
                throw new SecurityException("Wrong username/email or password.");
            }
            currentUserId = user.getId();
            return user;
        });
    }

    public ApiResponse<Void> logout() {
        currentUserId = null;
        return ApiResponse.success(null);
    }

    public boolean isLoggedIn() {
        return currentUserId != null;
    }

    public Integer getCurrentUserId() {
        return currentUserId;
    }

    public ApiResponse<User> getProfile(int userId) {
        return call(() -> {
            requireLogin();
            User user = socialService.getUser(userId);
            if (user == null || !user.isActive()) {
                throw new IllegalArgumentException("User not found.");
            }
            return user;
        });
    }

    public ApiResponse<List<User>> searchUsers(String prefix) {
        return call(() -> {
            requireLogin();
            return socialService.searchUsers(prefix, PAGE_SIZE);
        });
    }
    public ApiResponse<PostMedia> addPostMedia(int postId, String url, String type) {
    return call(() -> socialService.addMedia(requireLogin(), postId, url, MediaType.fromDb(type)));
}

public ApiResponse<List<PostMedia>> getPostMedia(int postId) {
    return call(() -> socialService.getMedia(postId, requireLogin()));
}

public ApiResponse<Boolean> deleteMedia(int mediaId) {
    return call(() -> socialService.deleteMedia(mediaId, requireLogin()));
}

    /** Change the fields on the User object (setDisplayName, setBio...), then pass it here. */
    public ApiResponse<User> updateProfile(User user) {
        return call(() -> {
            if (user == null || user.getId() != requireLogin()) {
                throw new SecurityException("You can only edit your own profile.");
            }
            socialService.updateProfile(user);
            return socialService.getUser(user.getId());
        });
    }

    public ApiResponse<Void> changePassword(String oldPassword, String newPassword) {
        return run(() -> socialService.changePassword(requireLogin(), oldPassword, newPassword));
    }

    public ApiResponse<Void> deactivateAccount() {
        return run(() -> {
            socialService.deactivateAccount(requireLogin());
            currentUserId = null;
        });
    }

    public ApiResponse<Void> deleteAccount(String password) {
        return run(() -> {
            socialService.deleteAccount(requireLogin(), password);
            currentUserId = null;
        });
    }

    // ================= settings =================

    public ApiResponse<UserSettings> getSettings() {
        return call(() -> socialService.getSettings(requireLogin()));
    }

    public ApiResponse<UserSettings> updateSettings(UserSettings settings) {
        return call(() -> socialService.updateSettings(requireLogin(), settings));
    }

    // ================= friends =================

    /** Sends a friend request (or accepts it if that user already asked you). */
    public ApiResponse<FriendRequest> addFriend(int friendId) {
        return call(() -> socialService.sendFriendRequest(requireLogin(), friendId));
    }

    public ApiResponse<Friendship> acceptFriendRequest(int requestId) {
        return call(() -> socialService.acceptRequest(requestId, requireLogin()));
    }

    public ApiResponse<Void> rejectFriendRequest(int requestId) {
        return run(() -> socialService.rejectRequest(requestId, requireLogin()));
    }

    public ApiResponse<Boolean> cancelFriendRequest(int requestId) {
        return call(() -> socialService.cancelRequest(requestId, requireLogin()));
    }

    public ApiResponse<List<FriendRequest>> getPendingRequests(int page) {
        return call(() -> socialService.getPendingRequests(requireLogin(), PAGE_SIZE, offset(page)));
    }

    public ApiResponse<List<FriendRequest>> getSentRequests(int page) {
        return call(() -> socialService.getSentRequests(requireLogin(), PAGE_SIZE, offset(page)));
    }

    public ApiResponse<Boolean> removeFriend(int friendId) {
        return call(() -> socialService.removeFriend(requireLogin(), friendId));
    }

    public ApiResponse<Set<Integer>> getFriends(int userId) {
        return call(() -> {
            requireLogin();
            return socialService.getFriends(userId);
        });
    }

    public ApiResponse<List<Integer>> getMutualFriends(int a, int b) {
        return call(() -> {
            requireLogin();
            return socialService.getMutualFriends(a, b);
        });
    }

    public ApiResponse<List<Recommendation>> getRecommendations() {
        return call(() -> socialService.recommendFriends(requireLogin(), PAGE_SIZE));
    }

    /** User ids from fromId to toId, endpoints included. Empty list = not connected. */
    public ApiResponse<List<Integer>> getShortestPath(int fromId, int toId) {
        return call(() -> {
            requireLogin();
            return socialService.findShortestPath(fromId, toId);
        });
    }

    // ================= follows =================

    public ApiResponse<Boolean> followUser(int targetId) {
        return call(() -> socialService.followUser(requireLogin(), targetId));
    }

    public ApiResponse<Boolean> unfollowUser(int targetId) {
        return call(() -> socialService.unfollowUser(requireLogin(), targetId));
    }

    public ApiResponse<Set<Integer>> getFollowers(int userId) {
        return call(() -> {
            requireLogin();
            return socialService.getFollowers(userId);
        });
    }

    public ApiResponse<Set<Integer>> getFollowing(int userId) {
        return call(() -> {
            requireLogin();
            return socialService.getFollowing(userId);
        });
    }

    // ================= posts =================

    /** visibility == null uses your default from settings. */
    public ApiResponse<Post> createPost(String content, PostVisibility visibility) {
        return call(() -> socialService.createPost(requireLogin(), content, visibility));
    }

    public ApiResponse<Post> getPost(int postId) {
        return call(() -> {
            Post post = socialService.getPost(postId, requireLogin());
            if (post == null) {
                throw new IllegalArgumentException("Post not found.");
            }
            return post;
        });
    }

    public ApiResponse<Post> editPost(int postId, String content) {
        return call(() -> socialService.editPost(postId, requireLogin(), content));
    }

    public ApiResponse<Post> changePostVisibility(int postId, PostVisibility visibility) {
        return call(() -> socialService.changePostVisibility(postId, requireLogin(), visibility));
    }

    public ApiResponse<Boolean> deletePost(int postId) {
        return call(() -> socialService.deletePost(postId, requireLogin()));
    }

    public ApiResponse<List<Post>> getUserPosts(int authorId, int page) {
        return call(() -> socialService.getPostsByUser(authorId, requireLogin(), PAGE_SIZE, offset(page)));
    }

    public ApiResponse<List<Post>> searchByHashtag(String tag, int page) {
        return call(() -> socialService.searchByHashtag(tag, requireLogin(), PAGE_SIZE, offset(page)));
    }

    public ApiResponse<List<Hashtag>> getTrendingHashtags() {
        return call(() -> {
            requireLogin();
            return socialService.getTrendingHashtags(10);
        });
    }

    // ================= comments =================

    public ApiResponse<Comment> addComment(int postId, String content) {
        return call(() -> socialService.addComment(postId, requireLogin(), content));
    }

    public ApiResponse<Comment> editComment(int commentId, String content) {
        return call(() -> socialService.editComment(commentId, requireLogin(), content));
    }

    public ApiResponse<Boolean> deleteComment(int commentId) {
        return call(() -> socialService.deleteComment(commentId, requireLogin()));
    }

    public ApiResponse<List<Comment>> getComments(int postId, int page) {
        return call(() -> socialService.getComments(postId, requireLogin(), PAGE_SIZE, offset(page)));
    }

    // ================= likes, saves, shares =================

    public ApiResponse<Boolean> likePost(int postId) {
        return call(() -> socialService.likePost(requireLogin(), postId));
    }

    public ApiResponse<Boolean> unlikePost(int postId) {
        return call(() -> socialService.unlikePost(requireLogin(), postId));
    }

    public ApiResponse<Boolean> savePost(int postId) {
        return call(() -> socialService.savePost(requireLogin(), postId));
    }

    public ApiResponse<Boolean> unsavePost(int postId) {
        return call(() -> socialService.unsavePost(requireLogin(), postId));
    }

    public ApiResponse<List<Post>> getSavedPosts(int page) {
        return call(() -> socialService.getSavedPosts(requireLogin(), PAGE_SIZE, offset(page)));
    }

    public ApiResponse<Share> sharePost(int postId) {
        return call(() -> socialService.sharePost(requireLogin(), postId));
    }

    // ================= notifications =================

    public ApiResponse<List<Notification>> getNotifications(boolean unreadOnly, int page) {
        return call(() -> socialService.getNotifications(requireLogin(), unreadOnly, PAGE_SIZE, offset(page)));
    }

    public ApiResponse<Integer> countUnreadNotifications() {
        return call(() -> socialService.countUnreadNotifications(requireLogin()));
    }

    public ApiResponse<Boolean> markNotificationRead(int notificationId) {
        return call(() -> socialService.markNotificationRead(notificationId, requireLogin()));
    }

    public ApiResponse<Integer> markAllNotificationsRead() {
        return call(() -> socialService.markAllNotificationsRead(requireLogin()));
    }

    // ================= messaging =================

    /** Opens (or creates) the 1-to-1 chat with another user. */
    public ApiResponse<Conversation> openChat(int otherUserId) {
        return call(() -> messagingService.openDirectChat(requireLogin(), otherUserId));
    }

    public ApiResponse<List<Conversation>> getConversations(int page) {
        return call(() -> messagingService.getConversations(requireLogin(), PAGE_SIZE, offset(page)));
    }

    public ApiResponse<Message> sendMessage(int conversationId, String content) {
        return call(() -> messagingService.sendMessage(conversationId, requireLogin(), content));
    }

    /** Newest first. */
    public ApiResponse<List<Message>> getMessages(int conversationId, int page) {
        return call(() -> messagingService.getMessages(conversationId, requireLogin(), PAGE_SIZE, offset(page)));
    }

    public ApiResponse<Void> markConversationRead(int conversationId) {
        return run(() -> messagingService.markConversationRead(conversationId, requireLogin()));
    }

    public ApiResponse<Integer> getUnreadMessageCount() {
        return call(() -> messagingService.getUnreadTotal(requireLogin()));
    }

    // ================= groups =================

    public ApiResponse<Group> createGroup(String name, String description) {
        return call(() -> groupService.createGroup(requireLogin(), name, description));
    }

    public ApiResponse<Boolean> joinGroup(int groupId) {
        return call(() -> groupService.joinGroup(groupId, requireLogin()));
    }

    public ApiResponse<Boolean> leaveGroup(int groupId) {
        return call(() -> groupService.leaveGroup(groupId, requireLogin()));
    }

    public ApiResponse<Boolean> deleteGroup(int groupId) {
        return call(() -> groupService.deleteGroup(groupId, requireLogin()));
    }

    public ApiResponse<Boolean> removeGroupMember(int groupId, int targetId) {
        return call(() -> groupService.removeMember(groupId, requireLogin(), targetId));
    }

    public ApiResponse<Void> changeGroupRole(int groupId, int targetId, GroupRole role) {
        return run(() -> groupService.changeRole(groupId, requireLogin(), targetId, role));
    }

    public ApiResponse<Void> transferGroupOwnership(int groupId, int newOwnerId) {
        return run(() -> groupService.transferOwnership(groupId, requireLogin(), newOwnerId));
    }

    public ApiResponse<Group> getGroup(int groupId) {
        return call(() -> {
            Group group = groupService.getGroup(groupId, requireLogin());
            if (group == null) {
                throw new IllegalArgumentException("Group not found.");
            }
            return group;
        });
    }

    public ApiResponse<List<Group>> getMyGroups() {
        return call(() -> groupService.getGroupsOf(requireLogin()));
    }

    public ApiResponse<List<GroupMember>> getGroupMembers(int groupId) {
        return call(() -> groupService.getMembers(groupId, requireLogin()));
    }

    public ApiResponse<Conversation> openGroupChat(int groupId) {
        return call(() -> groupService.openGroupChat(groupId, requireLogin()));
    }

    // ================= blocking and reports =================

    public ApiResponse<Boolean> blockUser(int targetId) {
        return call(() -> moderationService.blockUser(requireLogin(), targetId));
    }

    public ApiResponse<Boolean> unblockUser(int targetId) {
        return call(() -> moderationService.unblockUser(requireLogin(), targetId));
    }

    public ApiResponse<List<Integer>> getBlockedUsers() {
        return call(() -> moderationService.getBlockedUsers(requireLogin()));
    }

    public ApiResponse<Report> reportPost(int postId, ReportReason reason, String details) {
        return call(() -> moderationService.reportPost(requireLogin(), postId, reason, details));
    }

    public ApiResponse<Report> reportUser(int userId, ReportReason reason, String details) {
        return call(() -> moderationService.reportUser(requireLogin(), userId, reason, details));
    }

    // ---------- moderators only (the model re-checks is_moderator) ----------

    public ApiResponse<List<Report>> getReports(ReportStatus status, int page) {
        return call(() -> moderationService.getReports(requireLogin(), status, PAGE_SIZE, offset(page)));
    }

    public ApiResponse<Report> resolveReport(int reportId, ReportStatus status) {
        return call(() -> moderationService.resolveReport(requireLogin(), reportId, status));
    }

    // ================= helpers =================

    private int requireLogin() {
        if (currentUserId == null) {
            throw new SecurityException("Please log in first.");
        }
        return currentUserId;
    }

    private static int offset(int page) {
        return Math.max(0, page) * PAGE_SIZE;
    }

    private <T> ApiResponse<T> call(Work<T> work) {
        try {
            return ApiResponse.success(work.run());
        } catch (DuplicateEntryException | IllegalArgumentException
                 | IllegalStateException | SecurityException e) {
            return ApiResponse.fail(e.getMessage());
        } catch (SQLException e) {
            LOG.log(Level.SEVERE, "Database error", e);
            return ApiResponse.fail("Database error. Please try again.");
        }
    }

    /** Same as call() for operations that return nothing. */
    private ApiResponse<Void> run(VoidWork work) {
        return call(() -> {
            work.run();
            return null;
        });
    }

    @FunctionalInterface
    private interface VoidWork {
        void run() throws SQLException;
    }
    public ApiResponse<List<Post>> getSharedPosts(int userId, int page) {
    return call(() -> socialService.getSharedPosts(userId, requireLogin(), PAGE_SIZE, offset(page)));
}

public ApiResponse<Map<Integer, PostStats>> getPostStats(List<Integer> postIds) {
    return call(() -> {
        int me = requireLogin();
        if (postIds == null || postIds.isEmpty() || postIds.size() > 100) {
            throw new IllegalArgumentException("Send 1 to 100 post ids.");
        }
        return socialService.getPostStats(postIds, me);
    });
}
public ApiResponse<String> issueRememberToken() {
    return call(() -> RememberToken.create(requireLogin()));
}

public ApiResponse<User> resumeSession(String token) {
    return call(() -> {
        Integer id = RememberToken.validate(token);
        if (id == null) throw new SecurityException("Session expired. Please log in again.");
        currentUserId = id;
        return socialService.getUser(id);
    });
}

public ApiResponse<Void> forgetSession(String token) {
    return run(() -> RememberToken.delete(token));
}

public ApiResponse<PostMedia> addPostMedia(int postId, String url, MediaType type) {
    return call(() -> socialService.addMedia(requireLogin(), postId, url, type));
}
}