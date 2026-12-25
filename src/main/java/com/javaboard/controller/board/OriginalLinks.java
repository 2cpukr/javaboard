package com.javaboard.controller.board;

import com.javaboard.domain.board.Board;
import com.javaboard.dto.board.ArticleView;
import com.javaboard.dto.board.BoardPermissions;

import java.util.regex.Pattern;

/**
 * Links the web editor's images in a post to the pictures as they were uploaded ({@link EditorImageController}), so the
 * small print of a screen capture can be read: on the web pages of a post whose board offers originals ("원본 보기
 * 허용"), for a reader who may download there, like an attached picture's. Put into the finished HTML, which visitors and
 * the app share without the links.
 */
public final class OriginalLinks {

    static final String ORIGINAL = "/original";
    /** An image as {@code ImageNode} writes it, with its address and its size and alignment, which the link takes over. */
    private static final Pattern IMAGE = Pattern.compile("<img src=\"(/boards/[^/\"]+/images/\\d+)\"(?: class=\"([a-z0-9 -]+)\")?[^>]*>");

    private OriginalLinks() {
    }

    public static ArticleView add(Board board, BoardPermissions permissions, ArticleView article) {
        if (article.contentHtml() == null || !permissions.download() || !board.getAttachments().originalView()) {
            return article;
        }
        return article.withContentHtml(IMAGE.matcher(article.contentHtml()).replaceAll(image -> "<a href=\"$1" + ORIGINAL
                + "\" target=\"_blank\" rel=\"nofollow noopener\" title=\"원본 보기\" class=\"rich-original"
                + (image.group(2) == null ? "" : " $2") + "\">$0</a>"));
    }
}
