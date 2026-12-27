package com.javaboard.dto.notification;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * One notification on the notifications page. In the app's JSON an empty value is left out.
 *
 * @param label         a short tag such as "쪽지"
 * @param actor         who caused it ("탈퇴한 회원" once withdrawn or purged)
 * @param sentence      what happened, after the actor's name
 * @param post          the title of the post it is about, or {@code null} (not about a post, or the post is gone)
 * @param summary       the start of the title or text it is about
 * @param messageWindow it opens in the message window
 * @param createdAt     a short date ({@code HH:mm} today)
 */
@JsonInclude(JsonInclude.Include.NON_DEFAULT)
public record NotificationView(Long id, String type, String label, String actor, String sentence, String post,
                               String summary,
                               @JsonIgnore boolean messageWindow, boolean read, String createdAt) {
}
