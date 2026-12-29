package com.javaboard.service.notification;

import com.javaboard.domain.notification.NotificationType;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Names the post a kind of notification is about, so the notifications page can show it: a module that sends
 * notifications about posts provides one bean per kind it knows (the board module: comments, replies to comments,
 * reply posts). Kinds no bean handles show no post.
 */
public interface NotificationPosts {

    /**
     * The post a notification is about: its title, board and author ({@code null} without one). {@code by}: the name to say as who
     * did it where that is the site itself and not a member (a comment of the comment bot), else {@code null}.
     */
    record Post(String title, Long boardId, Long authorId, String by) {
    }

    /** The kinds of notification this bean names posts for. */
    Set<NotificationType> types();

    /**
     * The posts for these targets ({@code notifications.target_id}), by target; a target whose post is gone is
     * left out. One query for the whole page.
     */
    Map<Long, Post> posts(Collection<Long> targetIds);

    /** {@link #posts} from query rows of [target id, title, board id, author id]. */
    static Map<Long, Post> byTarget(List<Object[]> rows) {
        var posts = new HashMap<Long, Post>();
        rows.forEach(row -> posts.put((Long) row[0],
                new Post((String) row[1], (Long) row[2], (Long) row[3], null)));
        return posts;
    }
}
