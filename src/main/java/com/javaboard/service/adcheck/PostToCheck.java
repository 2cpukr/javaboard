package com.javaboard.service.adcheck;

import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.ArticleComment;
import com.javaboard.service.ai.SentText;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.regex.Pattern;

/**
 * What an AI is sent of a post: the board's name, the title and the text, or of a comment: the board's name, its post's
 * title and its text; never who wrote it. Phone numbers and email
 * addresses are only marked as being there, which is all the question needs. A long post is sent as its start and its
 * end, where an advertisement's address usually stands.
 *
 * @param comment the text is a comment on the post called {@code title}
 * @param links addresses under words of the text (the web editor's links), which the text itself does not show
 */
record PostToCheck(String board, String title, String text, List<String> links, boolean comment) {

    static final int START = 3000;
    static final int END = 1000;
    private static final int MAX_LINKS = 10;
    private static final int MAX_LINK_LENGTH = 300;
    private static final Pattern HREF = Pattern.compile("\"href\"\\s*:\\s*\"(https?://[^\"\\\\]{1,2000})\"");

    /** A post. */
    PostToCheck(String board, String title, String text, List<String> links) {
        this(board, title, text, links, false);
    }

    static PostToCheck of(ArticleComment comment) {
        var article = comment.getArticle();
        return new PostToCheck(article.getBoard().getName(), article.getTitle(), comment.getContent(), List.of(), true);
    }

    static PostToCheck of(Article article) {
        var text = article.getContent() == null ? "" : article.getContent();
        var links = new LinkedHashSet<String>();
        if (article.getContentDoc() != null) {
            HREF.matcher(article.getContentDoc()).results().map(found -> found.group(1)).filter(link -> !text.contains(link))
                    .map(link -> link.substring(0, Math.min(link.length(), MAX_LINK_LENGTH))).limit(MAX_LINKS).forEach(links::add);
        }
        return new PostToCheck(article.getBoard().getName(), article.getTitle(), text, new ArrayList<>(links));
    }

    /** Whether the author's words are the same; the board's name, and the title of a comment's post, may change without an edit. */
    boolean sameWords(PostToCheck other) {
        return (comment || title.equals(other.title)) && text.equals(other.text) && links.equals(other.links);
    }

    String question() {
        var question = "게시판: " + board + (comment ? "\n댓글이 달린 글의 제목: " : "\n제목: ") + title
                + (comment ? "\n\n댓글:\n" : "\n\n본문:\n") + shortened(text);
        return SentText.withoutPersonalData(links.isEmpty() ? question : question + "\n\n본문의 낱말에 걸린 링크:\n" + String.join("\n", links));
    }

    private static String shortened(String text) {
        return text.length() <= START + END ? text
                : text.substring(0, START) + "\n(가운데 줄임)\n" + text.substring(text.length() - END);
    }
}
