package com.javaboard.controller.board;

import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardGroup;
import com.javaboard.domain.settings.SiteSetting;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.mail.MailSettings;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import org.springframework.beans.factory.annotation.Autowired;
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

    @Autowired
    private SettingCache settingCache;
    @Autowired
    private SiteSettingRepository siteSettings;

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
                "property=\"og:image\" content=\"http://localhost:" + port + "/site-ui/share-picture.png\"",
                "property=\"og:site_name\" content=\"Javaboard\"",
                "data-share=\"url\"", "aria-label=\"URL\"", "/site-ui/share", "/site-ui/toast");
        // An icon on the post's information line, not a button beside 목록; a phone's is over the post (fragments/phone-top).
        int views = html.indexOf("article-views");
        assertThat(html.indexOf("data-share=\"url\"", views)).isBetween(views, html.indexOf("</header>", views));
        assertThat(html.indexOf("data-share=\"url\"")).isBetween(html.indexOf("class=\"post-top\""), views);
        assertThat(html).as("no SNS or phone share sheet on the web").doesNotContain("data-share=\"kakao\"",
                "data-share=\"device\"", "kakaocdn");
    }

    /** With a site address set, a post names that address however it was reached (www. or not, an IP address). */
    @Test
    void theSetSiteAddressIsThePostsCanonicalAddress() throws Exception {
        long id = write(member("share-writer"), open, "대표 주소 글", "내용");
        setSiteUrl("https://www.share.example.test/");
        try {
            var html = page(browser(), "/boards/share_free/" + id);
            assertThat(html).contains("<link rel=\"canonical\" href=\"https://www.share.example.test/boards/share_free/" + id + "\">",
                    "property=\"og:url\" content=\"https://www.share.example.test/boards/share_free/" + id + "\"",
                    "property=\"og:image\" content=\"https://www.share.example.test/site-ui/share-picture.png\"");
        } finally {
            setSiteUrl("");
        }
    }

    /** The home page and a list name a picture, or a messenger would pick any on the page, such as a banner. */
    @Test
    void theHomePageAndAListPreviewTheSiteAndTheBoard() throws Exception {
        var base = "http://localhost:" + port;
        assertThat(page(browser(), "/")).contains("property=\"og:title\" content=\"Javaboard\"",
                "property=\"og:description\" content=\"Javaboard - The origin of web community\"",
                "property=\"og:url\" content=\"" + base + "/\"",
                "property=\"og:image\" content=\"" + base + "/site-ui/share-picture.png\"");
        assertThat(page(browser(), "/boards/share_free?page=1")).contains("property=\"og:title\" content=\"공유 자유\"",
                "property=\"og:url\" content=\"" + base + "/boards/share_free\"",
                "property=\"og:image\" content=\"" + base + "/site-ui/share-picture.png\"");
        assertThat(get(browser(), "/site-ui/share-picture.png").statusCode()).isEqualTo(200);
    }

    /** One picture on every page, its own or the site's: with none a messenger shows a banner of the page. */
    @Test
    void everyPagePreviewsWithOnePicture() throws Exception {
        long id = write(member("share-writer"), open, "그림 없는 글", "내용");
        var picture = "property=\"og:image\" content=\"http://localhost:" + port + "/site-ui/share-picture.png\"";
        for (var path : new String[]{"/", "/boards/share_free", "/boards/share_free/" + id, "/popular", "/recent",
                "/legal/terms", "/legal/privacy", "/legal/points", "/login", "/register"}) {
            var html = page(browser(), path);
            assertThat(html.split("property=\"og:image\"", -1)).as(path).hasSize(2);
            assertThat(html).as(path).contains(picture);
        }
    }

    /** A page without a preview of its own sends no address, which may hold a token, and no more than its title. */
    @Test
    void aPageWithoutItsOwnPreviewKeepsItsAddress() throws Exception {
        assertThat(page(browser(), "/login?token=abc")).contains("<title>로그인 | Javaboard</title>",
                "property=\"og:description\" content=\"Javaboard - The origin of web community\"")
                .doesNotContain("og:url", "token=abc");
    }

    @Test
    void aBoardClosedToVisitorsGivesThemNoPreview() throws Exception {
        assertThat(get(browser(), "/boards/share_members").body()).doesNotContain("회원 전용", "og:title");
    }

    private void setSiteUrl(String value) {
        var setting = siteSettings.findById(MailSettings.SITE_URL_KEY)
                .orElseGet(() -> new SiteSetting(MailSettings.SITE_URL_KEY, value, "STRING", ""));
        setting.setSettingValue(value);
        siteSettings.save(setting);
        settingCache.onSaved(new SiteSettingChangedEvent(MailSettings.SITE_URL_KEY));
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
