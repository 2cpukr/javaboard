package com.javaboard.service.board.comment;

import com.javaboard.service.member.ReservedName;

import java.util.List;

/**
 * Something of the site's own that writes comments without a member account (e.g. the comment bot): one bean each,
 * writing through {@link CommentService#writeBySite}. Its comments show the name it has now, and pressing the name
 * tells what it does ({@link #rules}) in place of the member menu.
 */
public interface SiteCommentWriter extends ReservedName {

    /** What its comments keep ({@code article_comments.site_writer}, 30 characters at most); never changes. */
    String key();

    /** How it works, in short sentences, from the settings of now. */
    List<String> rules();
}
