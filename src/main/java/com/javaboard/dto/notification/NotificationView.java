package com.javaboard.dto.notification;

import java.time.Instant;

/**
 * One notification on the notifications page.
 *
 * @param label         a short tag such as "쪽지"
 * @param actor         who caused it ("탈퇴한 회원" once withdrawn or purged)
 * @param sentence      what happened, after the actor's name
 * @param post          the title of the post it is about, or {@code null} (not about a post, or the post is gone)
 * @param summary       the start of the title or text it is about
 * @param messageWindow it opens in the message window
 * @param createdAt     a short date ({@code HH:mm} today)
 * @param createdTime   the same moment for apps (ISO 8601, UTC)
 */
public record NotificationView(Long id, String type, String label, String actor, String sentence, String post,
                               String summary,
                               boolean messageWindow, boolean read, String createdAt, Instant createdTime) {
}
