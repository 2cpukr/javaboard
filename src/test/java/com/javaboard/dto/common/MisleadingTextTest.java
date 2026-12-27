package com.javaboard.dto.common;

import com.javaboard.service.attachment.AttachmentNames;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Characters that turn text around and marks piled on one letter are refused, and left out of file names. */
class MisleadingTextTest {

    private static final String ACCENT = "\u0301";

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void charactersThatTurnTheOrderAroundAreRefusedWithTheirOwnMessage() {
        for (var turned : new String[] {"a\u202Eb", "a\u202Bb", "a\u2067b"}) {
            assertThat(MisleadingText.refusal(turned)).isEqualTo("글자 순서를 뒤집는 보이지 않는 문자는 넣을 수 없습니다.");
        }
        assertThat(messageFor("보통 댓글 \u202E")).isEqualTo("글자 순서를 뒤집는 보이지 않는 문자는 넣을 수 없습니다.");
        assertThat(messageFor("보통 댓글 \u0007")).isEqualTo("댓글에 입력할 수 없는 문자(제어 문자)가 들어 있습니다.");
    }

    @Test
    void marksPiledOnOneLetterAreRefused() {
        assertThat(MisleadingText.refusal("a" + ACCENT.repeat(8))).isNull();
        assertThat(MisleadingText.refusal(("a" + ACCENT.repeat(8)).repeat(50))).isNull();
        assertThat(MisleadingText.refusal("a" + ACCENT.repeat(9))).isEqualTo("글자 하나에 겹쳐 쓰는 기호는 8개까지 넣을 수 있습니다.");
        assertThat(MisleadingText.refusal("a" + (ACCENT.repeat(5) + "\u200D").repeat(2)))
                .as("a joiner between them does not start a new letter").isNotNull();
        assertThat(messageFor("보통 댓글 a" + ACCENT.repeat(300))).isEqualTo("글자 하나에 겹쳐 쓰는 기호는 8개까지 넣을 수 있습니다.");
    }

    @Test
    void whatPeopleWriteAndPasteIsTaken() {
        for (var text : new String[] {
                "한글과 English 123", "\u1112\u1161\u11AB\u1100\u1173\u11AF", "cafe\u0301 Vie\u0323\u0302t",
                "\u0E17\u0E35\u0E48\u0E19\u0E35\u0E48", "\uD83D\uDC68\u200D\uD83D\uDC69\u200D\uD83D\uDC67 1\uFE0F\u20E3 \u2764\uFE0F",
                "\u05E9\u05DC\u05D5\u05DD \u0645\u0631\u062D\u0628\u0627", "$ rm -rf ./build && ls | grep -v '^#'\n\ttab",
                // Windows puts this one before a path copied from a file's properties.
                "\u202AC:\\Users\\me\\a.txt"}) {
            assertThat(MisleadingText.refusal(text)).as(text).isNull();
            assertThat(MisleadingText.without(text)).isEqualTo(text);
        }
    }

    @Test
    void aFileNameShowsItsRealEnding() {
        assertThat(AttachmentNames.clean("견적서\u202Efdp.exe")).isEqualTo("견적서fdp.exe");
        assertThat(AttachmentNames.clean("a" + ACCENT.repeat(100) + ".zip")).isEqualTo("a" + ACCENT.repeat(8) + ".zip");
        assertThat(AttachmentNames.clean("\u202E")).isEqualTo("file");
        assertThat(AttachmentNames.clean("C:\\보고서 (최종).hwp")).isEqualTo("보고서 (최종).hwp");
    }

    private record Written(@PlainText(multiline = true, message = "댓글에 입력할 수 없는 문자(제어 문자)가 들어 있습니다.") String text) {
    }

    private String messageFor(String comment) {
        return validator.validate(new Written(comment)).stream()
                .map(violation -> violation.getMessage()).reduce((one, other) -> one + "|" + other).orElse(null);
    }
}
