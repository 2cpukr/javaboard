package com.javaboard.controller.member;

import com.javaboard.service.settings.SettingCache;
import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.board.Board;
import com.javaboard.service.member.MemberBioSwitch;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Signature (서명), used only while an administrator switches it on (member.signature_enabled, off by default): a member
 * writes it on the member page and, while not empty, it is shown under each of their posts (addresses as links), apart
 * from the profile text that only "프로필 보기" opens. Its length is a site setting (default 200). Usernames start
 * with "sig-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class MemberSignatureTest extends BoardWebTest {

    @Autowired

    private SettingCache settingCache;

    @Autowired
    private MemberBioSwitch bioSwitch;

    private Board board;

    @BeforeAll
    void seed() {
        members(Map.of("sig-writer", "서명쓴이", "sig-reader", "서명독자"));
        board = board(openGroup("sig_group", "서명 그룹"), "sig_board", "서명 게시판", true);
        use(true);
    }

    @AfterAll
    void switchOff() {
        use(false);
    }

    private void use(boolean on) {
        assertThat(jdbcTemplate.update("UPDATE site_settings SET setting_value = ? WHERE setting_key = ?",
                String.valueOf(on), MemberBioSwitch.SIGNATURE_KEY)).isEqualTo(1);
        settingCache.onSaved(new SiteSettingChangedEvent(MemberBioSwitch.SIGNATURE_KEY));
    }

    private void save(String signature) throws Exception {
        var saved = submitForm(confirmedMember("sig-writer"), "/my/profile/edit", "/my/signature",
                Map.of("signature", signature));
        assertThat(location(saved)).isEqualTo("/my/profile/edit?signatureSaved#signature");
    }

    @Test
    void aSignatureIsShownUnderEachPostWhileItHasText() throws Exception {
        var writer = confirmedMember("sig-writer");
        long post = write(writer, board, "서명 글", "본문");
        var path = "/boards/sig_board/" + post;
        var reader = confirmedMember("sig-reader");
        assertThat(page(reader, path)).doesNotContain("author-signature");

        save("오늘도 좋은 하루\n https://example.com/sig");
        var shown = page(reader, path);
        assertThat(shown).contains("id=\"author-signature\"", "오늘도 좋은 하루",
                "href=\"https://example.com/sig\"", "rel=\"nofollow ugc noopener noreferrer\"");
        assertThat(page(writer, "/my/profile/edit")).contains("id=\"signature\"", "https://example.com/sig");
        assertThat(lastAudit("MEMBER_BIO_UPDATE")).containsEntry("USER_ID", Long.valueOf(userId("sig-writer")));

        save("");
        assertThat(page(reader, path)).doesNotContain("author-signature");
    }

    @Test
    void theSignatureLengthIsASiteSetting() throws Exception {
        var tooLong = submitForm(confirmedMember("sig-writer"), "/my/profile/edit", "/my/signature",
                Map.of("signature", "가".repeat(201)));
        assertThat(tooLong.statusCode()).isEqualTo(200);
        assertThat(tooLong.body()).contains("서명은 200자 이하로 입력하세요. 지금 201자입니다.");
    }

    @Test
    void nothingIsUsedWhileAdministratorsHaveNotSwitchedSignaturesOn() throws Exception {
        save("꺼질 때 숨는 서명");
        var writer = confirmedMember("sig-writer");
        long post = write(writer, board, "꺼진 서명 글", "본문");
        var reader = confirmedMember("sig-reader");
        assertThat(page(reader, "/boards/sig_board/" + post)).contains("꺼질 때 숨는 서명");
        use(false);
        try {
            assertThat(page(reader, "/boards/sig_board/" + post)).doesNotContain("author-signature", "꺼질 때 숨는 서명");
            assertThat(page(writer, "/my/profile/edit")).doesNotContain("id=\"signature\"", "/my/signature");
            assertThat(submitForm(writer, "/my/profile/edit", "/my/signature", Map.of("signature", "새 서명"))
                    .statusCode()).isEqualTo(404);
        } finally {
            use(true);
            save("");
        }
    }
}
