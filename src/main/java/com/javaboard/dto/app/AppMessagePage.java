package com.javaboard.dto.app;

import com.javaboard.dto.message.MessagePage;
import com.javaboard.dto.message.MessageRow;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/** One page of a message box for the app, with the member's unread count. */
@Schema(description = "쪽지함 한 페이지")
public record AppMessagePage(
        @Schema(description = "inbox(받은 쪽지함), sent(보낸 쪽지함) 또는 kept(보관함)") String box,
        @Schema(description = "쪽지 목록(readAt이 null이면 받는 사람이 아직 읽지 않음, received는 받은 쪽지, kept는 보관함, photos는 사진이 붙은 쪽지)") List<MessageRow> rows,
        long total, int page, int totalPages,
        @Schema(description = "받은 쪽지 중 안 읽은 수") long unread,
        @Schema(description = "쪽지함 안내 문구(보관 기간, 보관함이면 보관 한도)") String notice) {

    public static AppMessagePage of(MessagePage page, long unread, String notice) {
        return new AppMessagePage(page.box().path(), page.rows(), page.total(), page.nav().current(), page.nav().total(),
                unread, notice);
    }
}
