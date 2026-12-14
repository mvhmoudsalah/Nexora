package model.content;

import java.sql.SQLException;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import database.DbUtil;
import model.enums.NotificationType;
import model.system.Notification;
import model.user.User;

/** Finds @username in text and notifies those users. */
public final class Mention {

    private static final int MAX_PER_TEXT = 10;
    private static final Logger LOG = Logger.getLogger(Mention.class.getName());
    private static final Pattern IN_TEXT = Pattern.compile(
            "(?<![\\p{L}\\p{N}\\p{M}_.@/])@([\\p{L}\\p{N}_.]{3,30})(?![\\p{L}\\p{N}_.])");

    private Mention() { }

    static Set<String> extract(String text) {
        Set<String> names = new LinkedHashSet<>();
        Matcher m = IN_TEXT.matcher(text == null ? "" : text);
        while (m.find() && names.size() < MAX_PER_TEXT) {
            String name = m.group(1).replaceAll("\\.+$", "");   // "hi @ali." -> ali
            if (name.length() >= 3) names.add(name);
        }
        return names;
    }

    /** Call after the post/comment is saved. A failure here never undoes it. */
    public static void notifyUsers(Post post, int actorId, String text, Integer commentId) {
        if (post == null) return;
        try {
            for (String name : extract(text)) {
                User u = User.findByUsername(name);
                // only people who can actually see the post are told about it
                if (u == null || !u.isActive() || u.getId() == actorId || !post.canView(u.getId())) continue;
                if (!DbUtil.exists("SELECT 1 FROM notifications WHERE user_id = ? AND actor_id = ? "
                        + "AND type = 'mention' AND post_id = ? AND comment_id <=> ?",
                        u.getId(), actorId, post.getId(), commentId)) {
                    Notification.send(u.getId(), actorId, NotificationType.MENTION, post.getId(), commentId);
                }
            }
        } catch (SQLException e) {
            LOG.log(Level.WARNING, "Could not send mention notifications", e);
        }
    }
}