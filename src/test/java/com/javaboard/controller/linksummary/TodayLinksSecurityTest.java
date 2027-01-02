package com.javaboard.controller.linksummary;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.service.board.ArticleService;
import com.javaboard.service.linksummary.LinkSummarySettings;
import com.javaboard.service.wordfilter.WordFilterList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** What "오늘의 링크" never shows, nor finds: links of posts the reader may not read, and what may not be told of a site. */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class TodayLinksSecurityTest extends LinkPostsWebTest {

    @Autowired
    private ArticleService articles;

    private Board open;
    private Board closed;
    private Board higher;

    @BeforeAll
    void seed() {
        members(Map.of("todaysafe-writer", "안전올림", "todaysafe-manager", "안전지기"));
        var group = openGroup("todaysafe_group", "안전 그룹");
        open = board(group, "todaysafe_open", "안전 공개", true);
        jdbcTemplate.update("UPDATE boards SET secret_mode = 'OPTIONAL' WHERE id = ?", open.getId());
        higher = board(group, "todaysafe_higher", "안전 높은 레벨", true);
        closed = board(group, "todaysafe_closed", "안전 회원만", true);
        for (var permission : new AclPermission[]{AclPermission.LIST, AclPermission.READ, AclPermission.WRITE}) {
            allow("BOARD", closed.getId(), permission, AclSubjectType.LEVEL, "2");
            allow("BOARD", higher.getId(), permission, AclSubjectType.LEVEL, "3");
        }
        allow("BOARD", open.getId(), AclPermission.MANAGE, AclSubjectType.USER, userId("todaysafe-manager"));
        grantDefaults("BOARD", open.getId());
    }

    @AfterEach
    void leaveItOff() {
        jdbcTemplate.update("DELETE FROM post_links");
        siteSettings().put(LinkSummarySettings.EXCLUDED_KEY, "");
        siteSettings().put(WordFilterList.SEARCH_HIDDEN.settingKey(), "");
        siteSettings().put(LinkSummarySettings.ENABLED_KEY, false);
    }

    private static String link(String page) {
        return "https://news.todaysafe.example.com/" + page;
    }

    private String told(Board board, String title, String page) throws Exception {
        tells("안전신문", title, title + " 요약");
        return post(member("todaysafe-writer"), board, "글 " + title, link(page));
    }

    /** Everywhere it could show: the page, its search, the home page and beside a board, for a visitor and a member. */
    private void assertGone(String title) throws Exception {
        for (var client : List.of(browser(), member("todaysafe-writer"))) {
            for (var path : List.of("/links", "/links?q=" + URLEncoder.encode(title, StandardCharsets.UTF_8), "/", "/search")) {
                assertThat(page(client, path)).as(path).doesNotContain(title + " 요약", title + "</a>");
            }
        }
    }

    private void assertThere(String title) throws Exception {
        assertThat(page(browser(), "/links")).contains(title + " 요약");
    }

    @Test
    void aPostMadeSecretTakesItsLinksWithIt() throws Exception {
        var post = told(open, "숨길기사", "secret");
        assertThere("숨길기사");
        submitForm(member("todaysafe-writer"), post, post + "/secret", Map.of("secret", "true"));
        assertGone("숨길기사");
        submitForm(member("todaysafe-writer"), post, post + "/secret", Map.of("secret", "false"));
        assertThere("숨길기사");
    }

    /** What the AI that looks for advertisements does with a post. */
    @Test
    void aPostTheSiteClosesTakesItsLinksWithIt() throws Exception {
        var post = told(open, "광고기사", "held");
        long id = Long.parseLong(post.substring(post.lastIndexOf('/') + 1));
        articles.markSecretBySite(open, id, null, true, "시험");
        assertGone("광고기사");
        articles.markSecretBySite(open, id, null, false, "시험");
        assertThere("광고기사");
    }

    /** Every member sees those of a members' board; a visitor and search engines nothing of them, in whichever order they ask. */
    @Test
    void aMembersOnlyBoardIsForMembersOnly() throws Exception {
        var member = member("todaysafe-writer");
        told(closed, "회원기사", "members");
        var day = LocalDate.now(ZoneId.of("Asia/Seoul"));
        var search = "/links?q=" + URLEncoder.encode("회원기사", StandardCharsets.UTF_8);
        for (int again = 0; again < 2; again++) {
            for (var path : List.of("/links", search, "/links/" + day)) {
                assertThat(page(member, path)).as(path).contains("회원기사 요약", "글 회원기사", link("members"));
            }
            assertThat(page(member, "/boards/todaysafe_open")).as("the sidebar").contains("회원기사</a>");
            for (var path : List.of("/links", search, "/", "/boards/todaysafe_open", "/sitemap-boards.xml")) {
                assertThat(get(browser(), path).body()).as(path).doesNotContain("회원기사 요약", "회원기사</a>", link("members"), "/links/" + day);
            }
            assertThat(get(browser(), "/links/" + day).statusCode()).isEqualTo(404);
        }
        // The same link in an open post later: a visitor sees that post.
        told(open, "공개기사", "members");
        assertThat(page(browser(), "/links")).contains("글 공개기사", link("members")).doesNotContain("글 회원기사");
        assertThat(page(member, "/links")).contains("글 회원기사");
    }

    @Test
    void aBoardForAHigherLevelIsForNobody() throws Exception {
        told(open, "높은기사", "higher");
        assertThere("높은기사");
        jdbcTemplate.update("UPDATE post_links SET board_id = ?", higher.getId());
        assertGone("높은기사");
    }

    @Test
    void aDeletedPostAndASummaryTakenOffAreGone() throws Exception {
        var writer = member("todaysafe-writer");
        var post = told(open, "지울기사", "deleted");
        submitForm(writer, post, post + "/delete", Map.of());
        assertGone("지울기사");
        var kept = told(open, "뗄기사", "taken-off");
        assertThere("뗄기사");
        submitForm(writer, kept, kept + "/link-summary/remove", Map.of("address", link("taken-off")));
        assertGone("뗄기사");
        submitForm(writer, kept + "/edit", kept + "/edit", fields("고친 글", link("taken-off") + "\n끝", false));
        summarised();
        assertGone("뗄기사");
    }

    /** A site not to be summarised, and a summary an administrator took off: the link stays, without what was told (user decision 2027-01-01). */
    @Test
    void ofSitesLeftOutOnlyTheAddressIsShown() throws Exception {
        told(open, "뺄기사", "left-out");
        assertThere("뺄기사");
        siteSettings().put(LinkSummarySettings.EXCLUDED_KEY, "todaysafe.example.com");
        assertThat(page(browser(), "/links")).contains("href=\"" + link("left-out") + "\"", ">" + link("left-out") + "</a>", "글 뺄기사")
                .doesNotContain(">뺄기사</a>", "뺄기사 요약");
        assertThat(page(browser(), "/links?state=summary")).doesNotContain(link("left-out"));
        siteSettings().put(LinkSummarySettings.EXCLUDED_KEY, "");
        jdbcTemplate.update("UPDATE link_summaries SET summary = NULL WHERE title = '뺄기사'");
        assertThat(page(browser(), "/links")).contains("뺄기사</a>").doesNotContain("뺄기사 요약");
        assertThat(page(browser(), "/links?state=summary")).doesNotContain(link("left-out"));
    }

    /** What was once told of a post on X, before only its author was: not shown, and not found by its words. */
    @Test
    void ofAPostOnXOnlyItsAuthorIsShown() throws Exception {
        told(open, "엑스기사", "x");
        assertThere("엑스기사");
        jdbcTemplate.update("UPDATE post_links SET host = 'www.x.com'");
        assertThat(page(browser(), "/links")).contains("안전신문", ">" + link("x") + "</a>").doesNotContain(">엑스기사</a>", "엑스기사 요약");
        assertThat(page(browser(), "/links?q=" + URLEncoder.encode("엑스기사", StandardCharsets.UTF_8))).contains("검색된 링크가 없습니다.");
        assertThat(page(browser(), "/links?state=summary")).doesNotContain(link("x"));
    }

    @Test
    void aHiddenWordIsNotFound() throws Exception {
        told(open, "도매꾹기사", "hidden");
        siteSettings().put(WordFilterList.SEARCH_HIDDEN.settingKey(), "도매꾹");
        assertThat(page(browser(), "/links?q=" + URLEncoder.encode("안전신문", StandardCharsets.UTF_8))).doesNotContain("도매꾹기사 요약");
        assertThere("도매꾹기사");
    }

    @Test
    void whatAnAiWroteIsEscapedAndTheLinkIsNotEndorsed() throws Exception {
        tells("<b>신문</b>", "<script>alert(1)</script>", "\"><img src=x>");
        post(member("todaysafe-writer"), open, "<i>글</i>", link("escaped"));
        assertThat(page(browser(), "/links")).contains("&lt;b&gt;신문", "&lt;script&gt;alert(1)", "&lt;i&gt;글", "rel=\"nofollow ugc noopener noreferrer\"")
                .doesNotContain("<script>alert(1)", "<img src=x>", "<i>글");
    }
}
