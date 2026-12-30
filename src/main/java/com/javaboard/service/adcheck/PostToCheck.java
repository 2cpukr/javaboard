package com.javaboard.service.adcheck;

import com.javaboard.domain.board.Article;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.regex.Pattern;

/**
 * What an AI is sent of a post: the board's name, the title and the text, never who wrote it. Phone numbers and email
 * addresses are only marked as being there, which is all the question needs. A long post is sent as its start and its
 * end, where an advertisement's address usually stands.
 *
 * @param links addresses under words of the text (the web editor's links), which the text itself does not show
 */
record PostToCheck(String board, String title, String text, List<String> links) {

    static final int START = 3000;
    static final int END = 1000;
    private static final int MAX_LINKS = 10;
    private static final int MAX_LINK_LENGTH = 300;
    private static final Pattern HREF = Pattern.compile("\"href\"\\s*:\\s*\"(https?://[^\"\\\\]{1,2000})\"");
    private static final Pattern EMAIL = Pattern.compile("[\\w.+-]{1,64}@[A-Za-z0-9-]{1,63}(?:\\.[A-Za-z0-9-]{1,63}){1,4}");
    private static final Pattern PHONE = Pattern.compile("(?<!\\d)(?:(?:\\+?82[-. ]?)?0?1[016789][-. ]?\\d{3,4}[-. ]?\\d{4}"
            + "|0\\d{1,2}[-. )]{1,2}\\d{3,4}[-. ]\\d{4}|1[5-9]\\d{2}-\\d{4})(?!\\d)");

    static PostToCheck of(Article article) {
        var text = article.getContent() == null ? "" : article.getContent();
        var links = new LinkedHashSet<String>();
        if (article.getContentDoc() != null) {
            HREF.matcher(article.getContentDoc()).results().map(found -> found.group(1)).filter(link -> !text.contains(link))
                    .map(link -> link.substring(0, Math.min(link.length(), MAX_LINK_LENGTH))).limit(MAX_LINKS).forEach(links::add);
        }
        return new PostToCheck(article.getBoard().getName(), article.getTitle(), text, new ArrayList<>(links));
    }

    String question() {
        var question = "게시판: " + board + "\n제목: " + title + "\n\n본문:\n" + shortened(text);
        return withoutContacts(links.isEmpty() ? question : question + "\n\n본문의 낱말에 걸린 링크:\n" + String.join("\n", links));
    }

    private static String shortened(String text) {
        return text.length() <= START + END ? text
                : text.substring(0, START) + "\n(가운데 줄임)\n" + text.substring(text.length() - END);
    }

    private static String withoutContacts(String text) {
        return PHONE.matcher(EMAIL.matcher(text).replaceAll("(이메일)")).replaceAll("(전화번호)");
    }
}
