package social_network.graph;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * In-memory graph. Friendships are UNDIRECTED edges (adjacency), follows are DIRECTED edges
 * (follower -> following). The database stays the source of truth; services update this graph
 * only AFTER the database change succeeded. All methods are synchronized and return copies.
 */
public class SocialGraph {

    private final Map<Integer, Set<Integer>> adjacency = new HashMap<>();
    private final Map<Integer, Set<Integer>> followEdges = new HashMap<>();   // follower -> following
    private final Map<Integer, Set<Integer>> followersIndex = new HashMap<>(); // following -> followers

    // ---------- users ----------

    public synchronized void addUser(int userId) {
        adjacency.computeIfAbsent(userId, k -> new HashSet<>());
    }

    public synchronized boolean hasUser(int userId) {
        return adjacency.containsKey(userId);
    }

    /** Removes the user and every friend / follow edge that touches them. */
    public synchronized void removeUser(int userId) {
        Set<Integer> friends = adjacency.remove(userId);
        if (friends != null) {
            for (int f : friends) {
                Set<Integer> s = adjacency.get(f);
                if (s != null) s.remove(userId);
            }
        }
        Set<Integer> out = followEdges.remove(userId);
        if (out != null) {
            for (int t : out) {
                Set<Integer> s = followersIndex.get(t);
                if (s != null) s.remove(userId);
            }
        }
        Set<Integer> in = followersIndex.remove(userId);
        if (in != null) {
            for (int f : in) {
                Set<Integer> s = followEdges.get(f);
                if (s != null) s.remove(userId);
            }
        }
    }

    public synchronized Set<Integer> getAllUsers() {
        return new HashSet<>(adjacency.keySet());
    }

    // ---------- friendships (undirected) ----------

    public synchronized void addEdge(int a, int b) {
        if (a == b) throw new IllegalArgumentException("A user cannot be friends with themselves.");
        addUser(a);
        addUser(b);
        adjacency.get(a).add(b);
        adjacency.get(b).add(a);
    }

    public synchronized void removeEdge(int a, int b) {
        Set<Integer> sa = adjacency.get(a);
        Set<Integer> sb = adjacency.get(b);
        if (sa != null) sa.remove(b);
        if (sb != null) sb.remove(a);
    }

    public synchronized Set<Integer> getFriends(int userId) {
        Set<Integer> s = adjacency.get(userId);
        return s == null ? new HashSet<>() : new HashSet<>(s);
    }

    public synchronized boolean areFriends(int a, int b) {
        Set<Integer> s = adjacency.get(a);
        return s != null && s.contains(b);
    }

    // ---------- follows (directed) ----------

    public synchronized void addFollow(int followerId, int followingId) {
        if (followerId == followingId) throw new IllegalArgumentException("A user cannot follow themselves.");
        addUser(followerId);
        addUser(followingId);
        followEdges.computeIfAbsent(followerId, k -> new HashSet<>()).add(followingId);
        followersIndex.computeIfAbsent(followingId, k -> new HashSet<>()).add(followerId);
    }

    public synchronized void removeFollow(int followerId, int followingId) {
        Set<Integer> out = followEdges.get(followerId);
        if (out != null) out.remove(followingId);
        Set<Integer> in = followersIndex.get(followingId);
        if (in != null) in.remove(followerId);
    }

    public synchronized Set<Integer> getFollowers(int userId) {
        Set<Integer> s = followersIndex.get(userId);
        return s == null ? new HashSet<>() : new HashSet<>(s);
    }

    public synchronized Set<Integer> getFollowing(int userId) {
        Set<Integer> s = followEdges.get(userId);
        return s == null ? new HashSet<>() : new HashSet<>(s);
    }

    public synchronized boolean isFollowing(int followerId, int followingId) {
        Set<Integer> s = followEdges.get(followerId);
        return s != null && s.contains(followingId);
    }

    // ---------- bulk ----------

    /** Replaces everything with the content of another graph (used when reloading from the database). */
    public synchronized void replaceWith(SocialGraph other) {
        Map<Integer, Set<Integer>> adj = other.copyOf(other.adjacency);
        Map<Integer, Set<Integer>> out = other.copyOf(other.followEdges);
        Map<Integer, Set<Integer>> in = other.copyOf(other.followersIndex);
        adjacency.clear();
        adjacency.putAll(adj);
        followEdges.clear();
        followEdges.putAll(out);
        followersIndex.clear();
        followersIndex.putAll(in);
    }

    private synchronized Map<Integer, Set<Integer>> copyOf(Map<Integer, Set<Integer>> src) {
        Map<Integer, Set<Integer>> copy = new HashMap<>();
        src.forEach((k, v) -> copy.put(k, new HashSet<>(v)));
        return copy;
    }
}