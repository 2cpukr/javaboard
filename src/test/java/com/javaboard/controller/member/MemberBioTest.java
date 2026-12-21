package com.javaboard.controller.member;

import com.javaboard.service.settings.SettingCache;
import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.board.Board;
import com.javaboard.service.member.MemberBioLimit;
import com.javaboard.service.member.MemberBioSwitch;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Profile text (자기소개), used only while an administrator switches it on (member.bio_enabled, off by default): a member
 * writes it on the member page with "공개"; only while public and not empty their name's menu offers "프로필 보기"
 * (it is never shown under their posts: that is the signature, MemberSignatureTest), whose popup reads it as JSON (empty, not an error, when
 * there is nothing to show). Its length is a site setting (default 200). Usernames start with "bio-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class MemberBioTest extends BoardWebTest {

    @Autowired

    private SettingCache settingCache;

    @Autowired
    private MemberBioLimit limit;

    @Autowired
    private MemberBioSwitch bioSwitch;

    private Board board;

    @BeforeAll
    void seed() {
        members(Map.of("bio-writer", "소개글쓴이", "bio-reader", "소개독자"));
        board = board(openGroup("bio_group", "소개 그룹"), "bio_board", "소개 게시판", true);
        use(true);
    }

    @AfterAll
    void switchOff() {
        use(false);
    }

    private void use(boolean on) {
        assertThat(jdbcTemplate.update("UPDATE site_settings SET setting_value = ? WHERE setting_key = ?",
                String.valueOf(on), MemberBioSwitch.KEY)).isEqualTo(1);
        settingCache.onSaved(new SiteSettingChangedEvent(MemberBioSwitch.KEY));
    }

    private String key() {
        return jdbcTemplate.queryForObject("SELECT public_id FROM users WHERE username = 'bio-writer'", String.class);
    }

    private void save(String content, boolean open) throws Exception {
        var fields = open ? Map.of("content", content, "open", "true") : Map.of("content", content);
        var saved = submitForm(confirmedMember("bio-writer"), "/my/profile/edit", "/my/bio", fields);
        assertThat(location(saved)).isEqualTo("/my/profile/edit?bioSaved#bio");
    }

    private void set(int value) {
        assertThat(jdbcTemplate.update("UPDATE site_settings SET setting_value = ? WHERE setting_key = ?",
                String.valueOf(value), MemberBioLimit.KEY)).isEqualTo(1);
        settingCache.onSaved(new SiteSettingChangedEvent(MemberBioLimit.KEY));
    }

    private List<Map<String, Object>> parts(String body) {
        return JsonPath.read(body, "$.parts");
    }

    @Test
    void aPublicProfileIsShownInThePopupOnlyWhileItHasText() throws Exception {
        var writer = confirmedMember("bio-writer");
        long post = write(writer, board, "소개 글", "본문");
        var path = "/boards/bio_board/" + post;
        submitForm(writer, path, path + "/comments", Map.of("content", "소개 댓글"));
        var reader = confirmedMember("bio-reader");
        var popup = "/members/" + key() + "/profile";

        // Never written: nothing offered, and the popup is empty rather than an error.
        assertThat(page(reader, path)).doesNotContain("data-member-profile");
        var empty = getJson(reader, popup);
        assertThat(empty.statusCode()).isEqualTo(200);
        assertThat(parts(empty.body())).isEmpty();
        assertThat((String) JsonPath.read(empty.body(), "$.nickname")).isEqualTo("소개글쓴이");

        save("자바 개발자입니다.\n블로그 https://example.com/me.", false);
        assertThat(page(reader, path)).as("private").doesNotContain("data-member-profile");
        assertThat(parts(getJson(reader, popup).body())).isEmpty();
        assertThat(page(writer, "/my/profile/edit")).contains("블로그 https://example.com/me.");

        save("자바 개발자입니다.\n블로그 https://example.com/me.", true);
        var shown = page(reader, path);
        assertThat(shown).as("not under the post").doesNotContain("자바 개발자입니다.", "author-signature");
        assertThat(shown.split("data-member-profile=\"" + popup + "\"", -1)).as("the post and its comment").hasSize(3);
        var parts = parts(getJson(reader, popup).body());
        assertThat(parts).extracting(part -> part.get("href")).containsExactly(null, "https://example.com/me", null);
        assertThat(parts).extracting(part -> part.get("text"))
                .containsExactly("자바 개발자입니다.\n블로그 ", "https://example.com/me", ".");
        assertThat(page(reader, "/boards/bio_board")).as("lists do not offer it").doesNotContain("data-member-profile");
        assertThat(lastAudit("MEMBER_BIO_UPDATE")).containsEntry("USER_ID", Long.valueOf(userId("bio-writer")));

        // Public but empty: not offered; the popup is empty.
        save("", true);
        assertThat(page(reader, path)).doesNotContain("data-member-profile");
        assertThat(parts(getJson(reader, popup).body())).isEmpty();
    }

    @Test
    void theProfileLengthIsASiteSetting() throws Exception {
        var writer = confirmedMember("bio-writer");
        var tooLong = submitForm(writer, "/my/profile/edit", "/my/bio", Map.of("content", "가".repeat(201), "open", "true"));
        assertThat(tooLong.statusCode()).isEqualTo(200);
        assertThat(tooLong.body()).contains("자기소개는 200자 이하로 입력하세요. 지금 201자입니다.", "/ <span>200</span>자");

        set(300);
        try {
            save("가".repeat(201), true);
        } finally {
            set(MemberBioLimit.DEFAULT);
            save("", false);
        }
    }

    @Test
    void nothingIsUsedWhileAdministratorsHaveNotSwitchedProfilesOn() throws Exception {
        save("꺼질 때 숨는 소개", true);
        var writer = confirmedMember("bio-writer");
        long post = write(writer, board, "꺼진 소개 글", "본문");
        var reader = confirmedMember("bio-reader");
        assertThat(page(reader, "/boards/bio_board/" + post)).contains("data-member-profile");
        use(false);
        try {
            assertThat(page(reader, "/boards/bio_board/" + post)).doesNotContain("data-member-profile");
            assertThat(page(writer, "/my/profile/edit")).doesNotContain("id=\"bio\"", "/my/bio");
            assertThat(submitForm(writer, "/my/profile/edit", "/my/bio", Map.of("content", "새 소개")).statusCode()).isEqualTo(404);
            assertThat(getJson(reader, "/members/" + key() + "/profile").statusCode()).isEqualTo(404);
        } finally {
            use(true);
            save("", false);
        }
    }

    @Test
    void anUnknownMemberIsNotFound() throws Exception {
        // Another first letter: a key that starts with "x" would otherwise stay the writer's own.
        assertThat(getJson(confirmedMember("bio-reader"), "/members/" + (key().startsWith("x") ? "y" : "x") + key().substring(1) + "/profile").statusCode()).isEqualTo(404);
    }
}
