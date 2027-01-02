package com.javaboard.dto.board;

import com.javaboard.domain.board.PostNoticePosition;
import com.javaboard.dto.common.PlainText;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * A board's write template (put into a new post's text box while {@code templateEnabled}) and post notice (shown on
 * its posts where {@code noticePosition} says); read and saved on the admin boards page. Each is plain text with line
 * breaks, or written in the web editor: then its document comes too ({@code templateDoc}, {@code noticeDoc}), and the
 * text is taken from it.
 */
public record BoardWriteTexts(
        @Size(max = BoardWriteTexts.TEMPLATE_MAX, message = "글쓰기 양식은 " + BoardWriteTexts.TEMPLATE_MAX + "자 이하로 입력하세요.")
        @PlainText(multiline = true, message = "글쓰기 양식에 입력할 수 없는 문자(제어 문자)가 들어 있습니다.")
        String template,
        @Size(max = BoardWriteTexts.DOC_MAX, message = "글쓰기 양식이 너무 깁니다. 내용을 줄여 주세요.")
        String templateDoc,
        boolean templateEnabled,
        @Size(max = BoardWriteTexts.NOTICE_MAX, message = "안내문은 " + BoardWriteTexts.NOTICE_MAX + "자 이하로 입력하세요.")
        @PlainText(multiline = true, message = "안내문에 입력할 수 없는 문자(제어 문자)가 들어 있습니다.")
        String notice,
        @Size(max = BoardWriteTexts.DOC_MAX, message = "안내문이 너무 깁니다. 내용을 줄여 주세요.")
        String noticeDoc,
        @NotNull(message = "안내문 위치를 고르세요.") PostNoticePosition noticePosition) {

    public static final int TEMPLATE_MAX = 5000;
    public static final int NOTICE_MAX = 3000;
    public static final int DOC_MAX = 100_000;
}
