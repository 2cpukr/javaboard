package com.javaboard.dto.board;

import com.javaboard.dto.common.PageNavigation;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * One page of the comments shown under a post: comments (site setting {@code comment.page_size} of them) each with
 * all its replies.
 *
 * @param count comments that are not deleted, on every page, but for the site's own (the comment bot's)
 * @param pages the comment pages ({@code current}, {@code total})
 * @param membersOnly there are comments, but this visitor must sign in to see them ({@code items} is empty)
 * @param last  the id of the last comment written, on whichever page (0: none yet), {@code null} where it was not read:
 *              for the web page only, whose browser remembers what its reader has seen (site-ui/read-posts.js)
 */
public record ArticleComments(List<CommentView> items, int count, PageNavigation pages, boolean membersOnly,
                              @JsonIgnore Long last) {

    public ArticleComments(List<CommentView> items, int count, PageNavigation pages) {
        this(items, count, pages, false, null);
    }

    /** What a visitor gets where comments are for members: how many there are. */
    public static ArticleComments forMembers(int count) {
        return new ArticleComments(List.of(), count, PageNavigation.of(1, 1), count > 0, null);
    }

    /** The page, 1 first: the same name as the app's other lists. */
    @JsonProperty
    public int page() {
        return pages.current();
    }

    @JsonProperty
    public int totalPages() {
        return pages.total();
    }

    /**
     * Whether the page shows the form a comment was sent with (to tell there why it was refused).
     *
     * @param editing  the comment being edited, {@code null} for a new one
     * @param parent   the comment being answered, {@code null} for none
     * @param canWrite whether the viewer gets forms for new comments and replies
     */
    public boolean formShown(Long editing, Long parent, boolean canWrite) {
        if (editing != null) {
            return items.stream().anyMatch(comment -> comment.id().equals(editing) && comment.mine() && !comment.deleted());
        }
        return canWrite && (parent == null
                || items.stream().anyMatch(comment -> comment.id().equals(parent) && comment.canReply() && !comment.deleted()));
    }
}
