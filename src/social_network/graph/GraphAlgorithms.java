package social_network.graph;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/** Pure algorithms over a SocialGraph (friendship edges only). No database access. */
public final class GraphAlgorithms {

    private GraphAlgorithms() { }

    /** A suggested friend and how many friends you have in common. */
    public record Recommendation(int userId, int mutualCount) { }

    /** Friends of both users, sorted by id. */
    public static List<Integer> mutualFriends(SocialGraph graph, int a, int b) {
        Set<Integer> common = graph.getFriends(a);
        common.retainAll(graph.getFriends(b));
        List<Integer> result = new ArrayList<>(common);
        Collections.sort(result);
        return result;
    }

    /** BFS shortest path, endpoints included. Empty list if there is no path or a user is unknown. */
    public static List<Integer> shortestPath(SocialGraph graph, int from, int to) {
        if (!graph.hasUser(from) || !graph.hasUser(to)) {
            return new ArrayList<>();
        }
        if (from == to) {
            return new ArrayList<>(List.of(from));
        }
        Map<Integer, Integer> parent = new HashMap<>();
        Deque<Integer> queue = new ArrayDeque<>();
        parent.put(from, from);
        queue.add(from);
        while (!queue.isEmpty()) {
            int current = queue.poll();
            for (int next : new TreeSet<>(graph.getFriends(current))) {
                if (parent.containsKey(next)) continue;
                parent.put(next, current);
                if (next == to) {
                    List<Integer> path = new ArrayList<>();
                    for (int n = to; n != from; n = parent.get(n)) path.add(n);
                    path.add(from);
                    Collections.reverse(path);
                    return path;
                }
                queue.add(next);
            }
        }
        return new ArrayList<>();
    }

    /** Friends of friends, ranked by number of mutual friends (ties: lower id first). */
    public static List<Recommendation> recommend(SocialGraph graph, int userId, Set<Integer> excluded, int limit) {
        Set<Integer> myFriends = graph.getFriends(userId);
        Map<Integer, Integer> score = new HashMap<>();
        for (int friend : myFriends) {
            for (int candidate : graph.getFriends(friend)) {
                if (candidate == userId || myFriends.contains(candidate)
                        || (excluded != null && excluded.contains(candidate))) {
                    continue;
                }
                score.merge(candidate, 1, Integer::sum);
            }
        }
        List<Recommendation> list = new ArrayList<>();
        score.forEach((id, count) -> list.add(new Recommendation(id, count)));
        list.sort(Comparator.comparingInt(Recommendation::mutualCount).reversed()
                .thenComparingInt(Recommendation::userId));
        return limit > 0 && list.size() > limit ? new ArrayList<>(list.subList(0, limit)) : list;
    }

    public static List<Recommendation> recommend(SocialGraph graph, int userId) {
        return recommend(graph, userId, Set.of(), 10);
    }

    /** Groups of users connected through friendships, biggest first. */
    public static List<Set<Integer>> connectedComponents(SocialGraph graph) {
        Set<Integer> visited = new HashSet<>();
        List<Set<Integer>> components = new ArrayList<>();
        for (int start : new TreeSet<>(graph.getAllUsers())) {
            if (visited.contains(start)) continue;
            Set<Integer> component = new TreeSet<>();
            Deque<Integer> queue = new ArrayDeque<>();
            queue.add(start);
            visited.add(start);
            while (!queue.isEmpty()) {
                int current = queue.poll();
                component.add(current);
                for (int next : graph.getFriends(current)) {
                    if (visited.add(next)) queue.add(next);
                }
            }
            components.add(component);
        }
        sortBySize(components);
        return components;
    }

    /**
     * Communities by label propagation (deterministic: users are visited in id order and ties go to
     * the smallest label). Finds tighter groups inside one big connected component.
     */
    public static List<Set<Integer>> findClusters(SocialGraph graph) {
        TreeSet<Integer> users = new TreeSet<>(graph.getAllUsers());
        Map<Integer, Integer> label = new HashMap<>();
        for (int u : users) label.put(u, u);

        for (int round = 0; round < 20; round++) {
            boolean changed = false;
            for (int u : users) {
                Set<Integer> friends = graph.getFriends(u);
                if (friends.isEmpty()) continue;
                Map<Integer, Integer> counts = new TreeMap<>();
                for (int f : friends) counts.merge(label.get(f), 1, Integer::sum);
                int best = label.get(u);
                int bestCount = -1;
                for (Map.Entry<Integer, Integer> e : counts.entrySet()) {
                    if (e.getValue() > bestCount) {
                        best = e.getKey();
                        bestCount = e.getValue();
                    }
                }
                if (best != label.get(u)) {
                    label.put(u, best);
                    changed = true;
                }
            }
            if (!changed) break;
        }

        Map<Integer, Set<Integer>> groups = new TreeMap<>();
        for (int u : users) groups.computeIfAbsent(label.get(u), k -> new TreeSet<>()).add(u);
        List<Set<Integer>> clusters = new ArrayList<>(groups.values());
        sortBySize(clusters);
        return clusters;
    }

    private static void sortBySize(List<Set<Integer>> sets) {
        sets.sort((x, y) -> {
            int bySize = Integer.compare(y.size(), x.size());
            if (bySize != 0) return bySize;
            return Integer.compare(Collections.min(x), Collections.min(y));
        });
    }
}