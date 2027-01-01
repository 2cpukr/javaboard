package com.javaboard.service.board;

import java.util.Collection;
import java.util.Set;

/** Posts the site's AI reported as advertisements (docs/features/05-ad-check.md). */
public interface ReportedAds {

    /**
     * Whether the AI reported this post and nobody said that nothing is wrong with it: its author may then neither edit
     * nor delete it, nor make it secret or not ({@link ArticleService}, {@link OwnPosts}).
     */
    boolean reported(Long articleId);

    /** Of these secret posts, those an administrator or board manager confirmed as advertisements: marked so in the lists. */
    Set<Long> confirmed(Collection<Long> articleIds);
}
