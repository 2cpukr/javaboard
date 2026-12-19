package com.javaboard.controller.board;

import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardGroup;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A post page offers URL copy (the website's only share way) and a link preview (Open Graph) that never shows more
 * than anyone could read: a secret post only "비밀글입니다", a members-only board's post only its title. Usernames
 * start with "share-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PostShareTest extends BoardWebTest {

    private Board open;
    private Board members;

    @BeforeAll
    void seed() {
        members(Map.of("share-writer", "공유쓴이"));
        open = board(openGroup("share_open", "공유 그룹"), "share_free", "공유 자유", true);
        jdbcTemplate.update("UPDATE boards SET secret_mode = 'OPTIONAL' WHERE id = ?", open.getId());
        var closed = groupRepository.save(new BoardGroup("share_members", "회원 그룹", 0, true));
        for (var permission : new AclPermission[]{AclPermission.LIST, AclPermission.READ, AclPermission.WRITE}) {
            allow("BOARD_GROUP", closed.getId(), permission, AclSubjectType.LEVEL, "2");
        }
        members = board(closed, "share_members", "회원 전용", true);
    }

    @Test
    void aPostOffersUrlCopyAndALinkPreviewOfItsStart() throws Exception {
        var writer = member("share-writer");
        long id = write(writer, open, "공유할 글", "첫 줄\n\n둘째 줄   " + "가".repeat(200));
        var html = page(browser(), "/boards/share_free/" + id);

        assertThat(html).contains("property=\"og:title\" content=\"공유할 글\"",
                "property=\"og:url\" content=\"http://localhost:" + port + "/boards/share_free/" + id + "\"",
                "property=\"og:description\" content=\"첫 줄 둘째 줄 가가", "…\"",
                "property=\"og:image\" content=\"http://localhost:" + port + "/site-ui/icons/favicon-192.png\"",
                "property=\"og:site_name\" content=\"Javaboard\"",
                "data-share=\"url\"", "aria-label=\"URL 복사\"", "/site-ui/share", "class=\"share-status");
        // An icon on the post's information line, not a button beside 목록.
        assertThat(html.indexOf("data-share=\"url\"")).isBetween(html.indexOf("article-views"), html.indexOf("</header>", html.indexOf("article-views")));
        assertThat(html).as("no SNS or phone share sheet on the web").doesNotContain("data-share=\"kakao\"",
                "data-share=\"device\"", "kakaocdn");
    }

    @Test
    void aSecretPostSharesNoTitleOrText() throws Exception {
        var writer = member("share-writer");
        var path = "/boards/share_free/write";
        var fields = fields("숨길 제목", "숨길 내용", false);
        fields.put("secret", "true");
        long id = postId(submitForm(writer, path, path, fields));
        var html = page(writer, "/boards/share_free/" + id);

        assertThat(html).contains("property=\"og:title\" content=\"비밀글입니다\"", "data-share-title=\"비밀글입니다\"")
                .doesNotContain("og:description", "content=\"숨길");
    }

    @Test
    void aMembersOnlyPostSharesItsTitleOnly() throws Exception {
        var writer = member("share-writer");
        long id = write(writer, members, "회원 글 제목", "회원만 볼 내용");
        var html = page(writer, "/boards/share_members/" + id);

        assertThat(html).contains("property=\"og:title\" content=\"회원 글 제목\"")
                .doesNotContain("og:description", "data-share-text=\"회원만");
    }
}
