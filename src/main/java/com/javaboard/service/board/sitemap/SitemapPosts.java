package com.javaboard.service.board.sitemap;

import com.javaboard.repository.board.SitemapPostRepository.SitemapPost;

import java.time.Instant;
import java.util.List;

/**
 * One file's posts as they are kept in memory: 20 bytes a post instead of an object or a line of XML each. The addresses
 * are written for each request, because the site's own address may be the one the request came to.
 */
record SitemapPosts(long[] ids, int[] boardIds, long[] changedAt) {

    static SitemapPosts of(List<SitemapPost> posts) {
        return new SitemapPosts(posts.stream().mapToLong(SitemapPost::id).toArray(),
                posts.stream().mapToInt(post -> Math.toIntExact(post.boardId())).toArray(),
                posts.stream().mapToLong(post -> post.updatedAt().getEpochSecond()).toArray());
    }

    int size() {
        return ids.length;
    }

    /** The newest change among them; {@code null} without posts. */
    Instant lastChange() {
        long last = Long.MIN_VALUE;
        for (long changed : changedAt) {
            last = Math.max(last, changed);
        }
        return ids.length == 0 ? null : Instant.ofEpochSecond(last);
    }
}
