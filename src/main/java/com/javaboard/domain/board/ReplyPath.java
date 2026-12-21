package com.javaboard.domain.board;

import java.util.Collection;
import java.util.Optional;

/**
 * Where a post sits in its thread ({@code articles.reply_path}): two base-36 characters per level, so a plain string
 * order puts every reply right under its parent, older replies first. The first post is {@code ""}, its replies
 * {@code "00"}, {@code "01"}..., a reply to {@code "00"} is {@code "0000"}. Up to {@value #MAX_DEPTH} levels and
 * {@value #MAX_CHILDREN} replies per post.
 */
public final class ReplyPath {

    public static final String ROOT = "";
    public static final int MAX_DEPTH = 10;
    public static final int MAX_CHILDREN = 36 * 36;
    private static final int WIDTH = 2;

    private ReplyPath() {
    }

    public static int depth(String path) {
        return path.length() / WIDTH;
    }

    /**
     * The path of a new reply to {@code parent}, given the paths already in the thread, or empty when the parent is at
     * the deepest level or has no room for another reply.
     */
    public static Optional<String> nextChild(String parent, Collection<String> existing) {
        if (depth(parent) >= MAX_DEPTH) {
            return Optional.empty();
        }
        int next = existing.stream()
                .filter(path -> path.length() == parent.length() + WIDTH && path.startsWith(parent))
                .mapToInt(path -> Integer.parseInt(path.substring(parent.length()), 36) + 1)
                .max().orElse(0);
        if (next >= MAX_CHILDREN) {
            return Optional.empty();
        }
        return Optional.of(parent + segment(next));
    }

    /**
     * One level of a path: the {@code index}-th reply (0 to {@value #MAX_CHILDREN} - 1) as two base-36 characters,
     * e.g. 0 → {@code "00"}, 37 → {@code "11"}. A site importing another board's threads builds paths from these.
     */
    public static String segment(int index) {
        if (index < 0 || index >= MAX_CHILDREN) {
            throw new IllegalArgumentException("reply index out of range: " + index);
        }
        var segment = Integer.toString(index, 36);
        return "0".repeat(WIDTH - segment.length()) + segment;
    }
}
