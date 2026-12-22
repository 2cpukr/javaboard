package com.javaboard.dto.board;

import com.javaboard.dto.common.PageNavigation;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * One page of the comments shown under a post: comments (site setting {@code comment.page_size} of them) each with
 * all its replies.
 *
 * @param count comments that are not deleted, on every page
 * @param pages the comment pages ({@code current}, {@code total})
 */
public record ArticleComments(List<CommentView> items, int count, PageNavigation pages) {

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
