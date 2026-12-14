package service;

import java.sql.SQLException;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import model.content.Mention;
import database.DbUtil;

import graph.GraphAlgorithms;
import graph.GraphAlgorithms.Recommendation;
import graph.SocialGraph;

import model.content.Comment;
import model.content.Hashtag;
import model.content.Like;
import model.content.Post;
import model.content.PostMedia;
import model.content.PostStats;
import model.content.SavedPost;
import model.content.Share;

import model.enums.MediaType;
import model.enums.NotificationType;
import model.enums.FriendRequestStatus;
import model.enums.PostVisibility;

import model.social.BlockedUser;
import model.social.Follow;
import model.social.Friendship;
import model.social.FriendRequest;

import model.system.Notification;

import model.user.User;
import model.user.UserSettings;
/**
 * Accounts, posts, friends, follows, notifications and graph queries.
 * Rule: the model class changes the database first; this service updates the SocialGraph only if that worked.
 */
public class SocialNetworkService {

    private final SocialGraph graph;

    public SocialNetworkService() throws SQLException {
        this(new SocialGraph());
    }

    /** Pass the SAME graph to ModerationService so blocking updates it too. */
    public SocialNetworkService(SocialGraph graph) throws SQLException {
        this.graph = graph;
        reloadGraph();
    }

    public SocialGraph getGraph() {
        return graph;
    }

    /** Rebuilds the graph from FRIENDSHIPS and FOLLOWS (active users only). */
    public final void reloadGraph() throws SQLException {
        SocialGraph fresh = new SocialGraph();
        for (int id : DbUtil.queryIds("SELECT id FROM users WHERE is_active = TRUE")) {
            fresh.addUser(id);
        }
        for (Friendship f : Friendship.findAll()) {
            fresh.addEdge(f.getUserA(), f.getUserB());
        }
        for (Follow f : Follow.findAll()) {
            fresh.addFollow(f.getFollowerId(), f.getFollowingId());
        }
        graph.replaceWith(fresh);
    }

    // ================= accounts =================

    public User register(String username, String email, String password) throws SQLException {
        User user = User.register(username, email, password);
        graph.addUser(user.getId());
        return user;
    }

    /** Returns null if the details are wrong or the account is inactive. */
    public User login(String usernameOrEmail, String password) throws SQLException {
        User user = User.login(usernameOrEmail, password);
        if (user != null) {
            graph.addUser(user.getId());
        }
        return user;
    }

    public User getUser(int userId) throws SQLException {
        return User.getUserById(userId);
    }

    public List<User> searchUsers(String prefix, int limit) throws SQLException {
        return User.searchByUsername(prefix, limit);
    }

    /** Set the new values on the User object first, then call this. */
    public void updateProfile(User user) throws SQLException {
        user.updateProfile();
    }

    public void changePassword(int userId, String oldPassword, String newPassword) throws SQLException {
        requireUser(userId).changePassword(oldPassword, newPassword);
    }

    public void deactivateAccount(int userId) throws SQLException {
        requireUser(userId).deactivate();
        graph.removeUser(userId);
    }

    /** Friendships and follows come back, so the graph is reloaded. */
    public void reactivateAccount(int userId) throws SQLException {
        requireUser(userId).reactivate();
        reloadGraph();
    }

    public void deleteAccount(int userId, String password) throws SQLException {
        requireUser(userId).delete(password);
        graph.removeUser(userId);
    }

    // ================= settings =================

    public UserSettings getSettings(int userId) throws SQLException {
        return UserSettings.findByUserId(userId);
    }

    /** Copies every value from newSettings into the saved row (creates the row if it is missing). */
    public UserSettings updateSettings(int userId, UserSettings newSettings) throws SQLException {
        if (newSettings == null || newSettings.getUserId() != userId) {
            throw new IllegalArgumentException("Settings do not belong to this user.");
        }
        UserSettings current = UserSettings.findByUserId(userId);
        if (current == null) {
            current = new UserSettings(userId);
        }
        current.update(newSettings);
        current.save();
        return current;
    }

    // ================= friends =================

    /** If the other user had already asked you, the request is accepted instead (status ACCEPTED). */
    public FriendRequest sendFriendRequest(int fromId, int toId) throws SQLException {
        FriendRequest request = FriendRequest.send(fromId, toId);
        if (request != null && request.getStatus() == FriendRequestStatus.ACCEPTED) {
            graph.addEdge(fromId, toId);
        }
        return request;
    }

    public Friendship acceptRequest(int requestId, int responderId) throws SQLException {
        Friendship friendship = FriendRequest.acceptById(requestId, responderId);
        graph.addEdge(friendship.getUserA(), friendship.getUserB());
        return friendship;
    }

    public void rejectRequest(int requestId, int responderId) throws SQLException {
        FriendRequest.rejectById(requestId, responderId);
    }

    public boolean cancelRequest(int requestId, int senderId) throws SQLException {
        return FriendRequest.cancel(requestId, senderId);
    }

    public List<FriendRequest> getPendingRequests(int userId, int limit, int offset) throws SQLException {
        return FriendRequest.findPendingFor(userId, limit, offset);
    }

    public List<FriendRequest> getSentRequests(int userId, int limit, int offset) throws SQLException {
        return FriendRequest.findSentBy(userId, limit, offset);
    }

    public boolean removeFriend(int userId, int friendId) throws SQLException {
        boolean removed = Friendship.remove(userId, friendId);
        graph.removeEdge(userId, friendId);
        return removed;
    }

    public Set<Integer> getFriends(int userId) {
        return graph.getFriends(userId);
    }

    public boolean areFriends(int a, int b) {
        return graph.areFriends(a, b);
    }

    public List<Integer> getMutualFriends(int a, int b) {
        return GraphAlgorithms.mutualFriends(graph, a, b);
    }

    /** Friends of friends, without people you blocked or who blocked you. */
    public List<Recommendation> recommendFriends(int userId, int limit) throws SQLException {
        Set<Integer> excluded = new HashSet<>(BlockedUser.relatedIds(userId));
        return GraphAlgorithms.recommend(graph, userId, excluded, limit);
    }

    public List<Integer> findShortestPath(int fromId, int toId) {
        return GraphAlgorithms.shortestPath(graph, fromId, toId);
    }

    public List<Set<Integer>> getConnectedComponents() {
        return GraphAlgorithms.connectedComponents(graph);
    }

    public List<Set<Integer>> getCommunities() {
        return GraphAlgorithms.findClusters(graph);
    }

    // ================= follows =================

    /** Returns false if already following. */
    public boolean followUser(int userId, int targetId) throws SQLException {
        boolean done = Follow.follow(userId, targetId);
        graph.addFollow(userId, targetId);   // also fixes the graph if it was out of date
        return done;
    }

    public boolean unfollowUser(int userId, int targetId) throws SQLException {
        boolean removed = Follow.unfollow(userId, targetId);
        graph.removeFollow(userId, targetId);
        return removed;
    }

    public boolean isFollowing(int userId, int targetId) {
        return graph.isFollowing(userId, targetId);
    }

    public Set<Integer> getFollowers(int userId) {
        return graph.getFollowers(userId);
    }

    public Set<Integer> getFollowing(int userId) {
        return graph.getFollowing(userId);
    }

    // ================= posts =================

    /** visibility == null uses the author's default from user_settings. */
    public Post createPost(int userId, String content, PostVisibility visibility) throws SQLException {
        Post post = visibility == null ? Post.create(userId, content) : Post.create(userId, content, visibility);
Mention.notifyUsers(post, userId, content, null);
return post;
    }

    public Post getPost(int postId, int viewerId) throws SQLException {
        return Post.findViewable(postId, viewerId);
    }

    public Post editPost(int postId, int editorId, String content) throws SQLException {
        Post post = Post.requireViewable(postId, editorId);
        post.edit(editorId, content);
        Mention.notifyUsers(post, editorId, content, null);
        return post;
    }

    public Post changePostVisibility(int postId, int editorId, PostVisibility visibility) throws SQLException {
        Post post = Post.requireViewable(postId, editorId);
        post.changeVisibility(editorId, visibility);
        return post;
    }

    public boolean deletePost(int postId, int requesterId) throws SQLException {
        return Post.requireViewable(postId, requesterId).delete(requesterId);
    }

    public List<Post> getPostsByUser(int authorId, int viewerId, int limit, int offset) throws SQLException {
        return Post.findByUser(authorId, viewerId, limit, offset);
    }

    public List<Post> searchByHashtag(String tag, int viewerId, int limit, int offset) throws SQLException {
        return Post.searchByHashtag(tag, viewerId, limit, offset);
    }

    public List<Hashtag> getTrendingHashtags(int limit) throws SQLException {
        return Hashtag.trending(limit);
    }

    public PostMedia addMedia(int editorId, int postId, String url, MediaType type) throws SQLException {
        return PostMedia.add(editorId, postId, url, type);
    }

    public List<PostMedia> getMedia(int postId, int viewerId) throws SQLException {
        return PostMedia.findByPost(postId, viewerId);
    }

    public boolean deleteMedia(int mediaId, int requesterId) throws SQLException {
        return PostMedia.delete(mediaId, requesterId);
    }

    // ================= comments =================

    public Comment addComment(int postId, int userId, String content) throws SQLException {
        Comment comment = new Comment(postId, userId, content);
        comment.save();
        Mention.notifyUsers(Post.findById(postId), userId, content, comment.getId());
        return comment;
    }

    public Comment editComment(int commentId, int editorId, String content) throws SQLException {
        Comment comment = Comment.findById(commentId);
        if (comment == null) {
            throw new IllegalArgumentException("Comment not found.");
        }
        comment.edit(editorId, content);
        comment.save();
        Mention.notifyUsers(Post.findById(comment.getPostId()), editorId, content, comment.getId());
        return comment;
    }

    /** The comment author or the post owner can delete. */
    public boolean deleteComment(int commentId, int requesterId) throws SQLException {
        Comment comment = Comment.findById(commentId);
        if (comment == null) {
            return false;
        }
        return comment.delete(requesterId);
    }

    public List<Comment> getComments(int postId, int viewerId, int limit, int offset) throws SQLException {
        return Comment.findByPost(postId, viewerId, limit, offset);
    }

    // ================= likes, saves, shares =================

    public boolean likePost(int userId, int postId) throws SQLException {
        return Like.like(userId, postId);
    }

    public boolean unlikePost(int userId, int postId) throws SQLException {
        return Like.unlike(userId, postId);
    }

    public boolean isLiked(int userId, int postId) throws SQLException {
        return Like.isLiked(userId, postId);
    }

    public boolean savePost(int userId, int postId) throws SQLException {
        return SavedPost.save(userId, postId);
    }

    public boolean unsavePost(int userId, int postId) throws SQLException {
        return SavedPost.unsave(userId, postId);
    }

    public List<Post> getSavedPosts(int userId, int limit, int offset) throws SQLException {
        return Post.findSavedBy(userId, limit, offset);
    }

    public Share sharePost(int userId, int postId) throws SQLException {
        return Share.share(userId, postId);
    }

    public boolean deleteShare(int shareId, int requesterId) throws SQLException {
        return Share.delete(shareId, requesterId);
    }

    // ================= notifications =================

    /** Follows the same rules as Notification.send (no self-notify, blocks, notify_enabled). */
    public boolean notifyUser(int recipientId, int actorId, NotificationType type,
                              Integer postId, Integer commentId) throws SQLException {
        return Notification.send(recipientId, actorId, type, postId, commentId);
    }

    public List<Notification> getNotifications(int userId, boolean unreadOnly, int limit, int offset)
            throws SQLException {
        return Notification.findByUser(userId, unreadOnly, limit, offset);
    }

    public int countUnreadNotifications(int userId) throws SQLException {
        return Notification.countUnread(userId);
    }

    public boolean markNotificationRead(int notificationId, int userId) throws SQLException {
        return Notification.markAsRead(notificationId, userId);
    }

    public int markAllNotificationsRead(int userId) throws SQLException {
        return Notification.markAllAsRead(userId);
    }

    public boolean deleteNotification(int notificationId, int userId) throws SQLException {
        return Notification.delete(notificationId, userId);
    }
    public List<Post> getSharedPosts(int sharerId, int viewerId, int limit, int offset) throws SQLException {
    if (sharerId != viewerId && BlockedUser.isBlockedEitherWay(sharerId, viewerId)) {
        return new java.util.ArrayList<>();
    }
    return Post.findSharedBy(sharerId, viewerId, limit, offset);
}

public Map<Integer, PostStats> getPostStats(List<Integer> postIds, int viewerId) throws SQLException {
    return Post.statsFor(postIds, viewerId);
}

    // ================= helpers =================

    private User requireUser(int userId) throws SQLException {
        User user = User.getUserById(userId);
        if (user == null) {
            throw new IllegalArgumentException("User not found.");
        }
        return user;
    }
}
