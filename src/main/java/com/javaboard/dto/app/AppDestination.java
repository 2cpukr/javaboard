package com.javaboard.dto.app;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.regex.Pattern;

/**
 * Where a notification leads, in terms the app can open on its own screens: a post (and comment) of a board, the
 * member's points, a message, or else the web address itself.
 *
 * @param kind      {@code ARTICLE}, {@code POINTS}, {@code MESSAGE} or {@code WEB}
 * @param link      the web address (site path) it leads to
 */
@Schema(description = "알림이 가리키는 곳: 앱 화면으로 열 수 있게 나눈 값")
public record AppDestination(
        @Schema(example = "ARTICLE") String kind,
        @Schema(example = "/boards/free/12?c=34") String link,
        @Schema(description = "게시판 코드(ARTICLE)") String boardCode,
        @Schema(description = "글 번호(ARTICLE)") Long articleId,
        @Schema(description = "댓글 번호(댓글 알림)") Long commentId,
        @Schema(description = "쪽지 번호(MESSAGE)") Long messageId) {

    private static final Pattern ARTICLE = Pattern.compile("/boards/([^/#?]+)/(\\d+)(?:\\?c=(\\d+))?(?:#[a-z]+)?");
    private static final Pattern MESSAGE = Pattern.compile("/messages/(\\d+)");

    /** Reads a notification's link (as the notification module writes them); a part of the post (#giveaway) opens as the post. */
    public static AppDestination of(String link) {
        if (link == null) {
            return new AppDestination("WEB", null, null, null, null, null);
        }
        var article = ARTICLE.matcher(link);
        if (article.matches()) {
            return new AppDestination("ARTICLE", link, article.group(1), Long.valueOf(article.group(2)),
                    article.group(3) == null ? null : Long.valueOf(article.group(3)), null);
        }
        var message = MESSAGE.matcher(link);
        if (message.matches()) {
            return new AppDestination("MESSAGE", link, null, null, null, Long.valueOf(message.group(1)));
        }
        return new AppDestination(link.equals("/my/points") ? "POINTS" : "WEB", link, null, null, null, null);
    }
}
