package com.javaboard.controller.board;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.member.MemberStatus;
import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.security.AdminUserRepository;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import java.net.http.HttpClient;
import java.util.List;
import java.util.Map;

import static com.javaboard.support.TextOrder.inOrder;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Scraps: the button only on boards that allow them, members keep and take back posts from the post (in place, or as a
 * plain form) or the my page,
 * the my page lists them newest first with tabs per board, a deleted post takes its scraps along and a purged member's
 * scraps go. Usernames start with "scrap-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ArticleScrapTest extends BoardWebTest {

    private static final String ADMIN = "scrap-admin";

    @Autowired
    private AdminUserRepository adminUserRepository;

    private Board allowed;
    private Board other;
    private Board plain;

    @BeforeAll
    void seed() {
        members(Map.of("scrap-writer", "스크랩글쓴이", "scrap-keeper", "스크랩하는이", "scrap-leaver", "스크랩떠날이", "scrap-finder", "스크랩찾는이",
                "scrap-stayer", "스크랩머문이"));
        grantAllAdminMenus(adminUserRepository.save(new AdminUser(userRepository.save(
                new User(ADMIN, passwordEncoder.encode(PASSWORD))), AdminRole.ADMIN)));
        var group = openGroup("scrap_group", "스크랩 그룹");
        allowed = board(group, "scrap_allowed", "스크랩 되는 게시판", true);
        other = board(group, "scrap_other", "스크랩 둘째 게시판", true);
        plain = board(group, "scrap_plain", "스크랩 안 되는 게시판", true);
        jdbcTemplate.update("UPDATE boards SET use_scrap = true WHERE id IN (?, ?)", allowed.getId(), other.getId());
    }

    private static String post(Board board, long id) {
        return "/boards/" + board.getCode() + "/" + id;
    }

    private String scrap(HttpClient client, Board board, long id) throws Exception {
        return location(submitForm(client, post(board, id), post(board, id) + "/scrap", Map.of()));
    }

    private int scraps(String username) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM article_scraps s JOIN users u ON u.id = s.user_id "
                + "WHERE u.username = ?", Integer.class, username);
    }

    private long scrapId(String username, long article) {
        return jdbcTemplate.queryForObject("SELECT s.id FROM article_scraps s JOIN users u ON u.id = s.user_id "
                + "WHERE u.username = ? AND s.article_id = ?", Long.class, username, article);
    }

    @Test
    void membersScrapPostsOfBoardsThatAllowItAndTakeThemBack() throws Exception {
        var writer = member("scrap-writer");
        long kept = write(writer, allowed, "스크랩할 글", "본문");
        long notAllowed = write(writer, plain, "스크랩 못 하는 글", "본문");
        var keeper = member("scrap-keeper");

        assertThat(page(keeper, post(allowed, kept))).contains("scrap-button", "data-scrapped=\"false\"",
                "action=\"" + post(allowed, kept) + "/scrap\"", "data-in-place");
        assertThat(page(browser(), post(allowed, kept))).as("visitors have no button that only sends them to sign in")
                .doesNotContain("scrap-button");
        assertThat(page(writer, post(allowed, kept))).as("nor has its author, whose 내 글 keeps it").doesNotContain("scrap-button");
        assertThat(page(keeper, post(plain, notAllowed))).doesNotContain("scrap-button");

        assertThat(scrap(keeper, allowed, kept)).isEqualTo(post(allowed, kept) + "#scrap");
        assertThat(scrap(keeper, allowed, kept)).as("twice keeps one").isEqualTo(post(allowed, kept) + "#scrap");
        assertThat(scraps("scrap-keeper")).isEqualTo(1);
        assertThat(page(keeper, post(allowed, kept))).contains("data-scrapped=\"true\"",
                "action=\"" + post(allowed, kept) + "/scrap/delete\"");

        submitForm(keeper, post(plain, notAllowed), post(plain, notAllowed) + "/scrap", Map.of());
        assertThat(scraps("scrap-keeper")).as("a board that does not allow it").isEqualTo(1);
        assertThat(location(postForm(browser(), post(allowed, kept) + "/scrap", Map.of())))
                .as("visitors cannot scrap").isEqualTo("/login?expired");

        assertThat(location(submitForm(keeper, post(allowed, kept), post(allowed, kept) + "/scrap/delete", Map.of())))
                .isEqualTo(post(allowed, kept) + "#scrap");
        assertThat(scraps("scrap-keeper")).isZero();
        assertThat(page(keeper, post(allowed, kept))).contains("data-scrapped=\"false\"");
    }

    @Test
    void theProfileCardOfAMemberLeadsToTheirScraps() throws Exception {
        assertThat(card(member("scrap-keeper"))).satisfies(inOrder("notification-link", "href=\"/my/scraps\"", "href=\"/my\"",
                "action=\"/logout\""));
        var admin = browser();
        login(admin, ADMIN, PASSWORD);
        assertThat(card(admin)).as("administrators do not scrap").contains("관리자 포털").doesNotContain("/my/scraps");
    }

    private String card(HttpClient client) throws Exception {
        var html = page(client, "/");
        return html.substring(html.indexOf("id=\"profile-card\""), html.indexOf("</section>", html.indexOf("id=\"profile-card\"")));
    }

    @Test
    void aScrapSentInPlaceAnswersWithoutAPageLoad() throws Exception {
        var writer = member("scrap-writer");
        var path = post(allowed, write(writer, allowed, "제자리 스크랩 글", "본문"));
        var notAllowed = post(plain, write(writer, plain, "제자리 스크랩 못 하는 글", "본문"));
        var stayer = member("scrap-stayer");

        var kept = submitInPlace(stayer, path, path + "/scrap", Map.of());
        assertThat(kept.statusCode()).isEqualTo(200);
        assertThat(kept.body()).contains("\"scrapped\":true", "\"message\":\"스크랩했습니다.\"");
        assertThat(scraps("scrap-stayer")).isEqualTo(1);

        var takenBack = submitInPlace(stayer, path, path + "/scrap/delete", Map.of());
        assertThat(takenBack.statusCode()).isEqualTo(200);
        assertThat(takenBack.body()).contains("\"scrapped\":false", "\"message\":\"스크랩을 취소했습니다.\"");
        assertThat(scraps("scrap-stayer")).isZero();

        var refused = submitInPlace(stayer, notAllowed, notAllowed + "/scrap", Map.of());
        assertThat(refused.statusCode()).isEqualTo(409);
        assertThat(refused.body()).contains("\"error\":\"이 게시판의 글은 스크랩할 수 없습니다.\"");
        assertThat(scraps("scrap-stayer")).isZero();
    }

    @Test
    void theMyPageListsScrapsNewestFirstAndDeletesThem() throws Exception {
        var writer = member("scrap-writer");
        long first = write(writer, allowed, "먼저 스크랩한 글", "본문");
        long second = write(writer, other, "나중에 스크랩한 글", "본문");
        long gone = write(writer, allowed, "지워질 글", "본문");
        var leaver = member("scrap-leaver");
        scrap(leaver, allowed, first);
        scrap(leaver, other, second);
        scrap(leaver, allowed, gone);
        jdbcTemplate.update("UPDATE article_scraps SET created_at = created_at - INTERVAL '1' MINUTE WHERE article_id = ?", first);

        assertThat(page(leaver, "/my")).contains("id=\"my-scraps-link\"")
                .satisfies(inOrder("id=\"my-scraps\"", "지워질 글", "나중에 스크랩한 글", "먼저 스크랩한 글"));
        var list = page(leaver, "/my/scraps");
        assertThat(list).contains(">3건<", "scrap-delete")
                .satisfies(inOrder(post(allowed, gone) + "\"", post(other, second) + "\"", post(allowed, first) + "\""))
                .satisfies(inOrder("search-tab", "스크랩 되는 게시판", "2", "search-tab", "스크랩 둘째 게시판", "1"));

        assertThat(location(submitForm(writer, post(allowed, gone), post(allowed, gone) + "/delete", Map.of())))
                .isEqualTo("/boards/scrap_allowed?deleted");
        assertThat(page(leaver, "/my/scraps")).as("a deleted post takes its scraps along").contains(">2건<")
                .doesNotContain("지워질 글");

        jdbcTemplate.update("UPDATE boards SET use_scrap = false WHERE id = ?", other.getId());
        try {
            assertThat(page(leaver, "/my/scraps?board=" + other.getId())).as("kept after the board stops allowing it")
                    .contains("나중에 스크랩한 글");
            var path = "/my/scraps?board=" + other.getId();
            assertThat(location(submitForm(leaver, path, "/my/scraps/" + scrapId("scrap-leaver", second) + "/delete",
                    Map.of("board", String.valueOf(other.getId()))))).isEqualTo(path);
        } finally {
            jdbcTemplate.update("UPDATE boards SET use_scrap = true WHERE id = ?", other.getId());
        }
        assertThat(page(leaver, "/my/scraps")).contains(">1건<").doesNotContain("나중에 스크랩한 글");
        assertThat(submitForm(member("scrap-keeper"), "/my/scraps",
                "/my/scraps/" + scrapId("scrap-leaver", first) + "/delete", Map.of()).statusCode())
                .as("someone else's scrap").isEqualTo(404);
        assertThat(location(get(browser(), "/my/scraps"))).startsWith("/login");

        var user = userRepository.findByUsername("scrap-leaver").orElseThrow();
        user.setStatus(MemberStatus.WITHDRAWN);
        userRepository.save(user);
        assertThat(sendJson("DELETE", "/api/admin/withdrawn-members/" + user.getId(), ADMIN, PASSWORD, "").statusCode())
                .isEqualTo(204);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM article_scraps WHERE user_id = ?", Integer.class,
                user.getId())).as("a purged member's scraps go").isZero();
    }

    @Test
    void scrapsAreFoundByTitleAndTheSearchStaysOnTabsPagesAndDeletes() throws Exception {
        var writer = member("scrap-writer");
        long catPhotos = write(writer, allowed, "고양이 사진 모음", "본문");
        long dog = write(writer, other, "강아지 사진", "본문");
        long catFood = write(writer, allowed, "고양이 먹이 정보", "본문");
        var finder = member("scrap-finder");
        for (var article : List.of(catPhotos, catFood)) {
            scrap(finder, allowed, article);
        }
        scrap(finder, other, dog);

        assertThat(page(finder, "/my/scraps")).contains("search-open", "scrap-search", "class=\"search-tab", ">3건<");
        // It looks on every board, whichever tab it was opened on, so the tabs give their place to what was found.
        var q = "q=" + java.net.URLEncoder.encode(" 고양이 ", java.nio.charset.StandardCharsets.UTF_8);
        for (var from : List.of("/my/scraps?" + q, "/my/scraps?board=" + other.getId() + "&" + q)) {
            assertThat(page(finder, from)).as(from).contains(">2건<", "고양이 사진 모음", "고양이 먹이 정보", "value=\"고양이\"",
                    "class=\"search-result", "전체 목록").doesNotContain("강아지 사진", "class=\"search-tab");
        }
        assertThat(page(finder, "/my/scraps?q=%EC%82%AC%EC%A7%84%20%EA%B3%A0%EC%96%91%EC%9D%B4")).as("every word: 사진 고양이")
                .contains(">1건<", "고양이 사진 모음").doesNotContain("고양이 먹이 정보");
        assertThat(page(finder, "/my/scraps?q=%25")).as("% is a character, not a wildcard")
                .contains(">0건<", "검색된 스크랩이 없습니다.");
        assertThat(page(member("scrap-keeper"), "/my/scraps")).as("nothing to search")
                .contains("스크랩한 글이 없습니다.").doesNotContain("scrap-search", "search-open");

        var path = "/my/scraps?q=%EA%B3%A0%EC%96%91%EC%9D%B4";
        assertThat(location(submitForm(finder, path, "/my/scraps/" + scrapId("scrap-finder", catFood) + "/delete",
                Map.of("q", "고양이")))).as("location() decodes the address").isEqualTo("/my/scraps?q=고양이");
        assertThat(page(finder, path)).contains(">1건<", "고양이 사진 모음").doesNotContain("고양이 먹이 정보");

        var app = appCall("GET", "/api/v1/me/scraps?q=" + java.net.URLEncoder.encode("사진", java.nio.charset.StandardCharsets.UTF_8),
                appToken("scrap-finder", PASSWORD), null);
        assertThat(app.statusCode()).isEqualTo(200);
        assertThat(((Number) com.jayway.jsonpath.JsonPath.read(app.body(), "$.total")).intValue()).isEqualTo(2);
        assertThat((String) com.jayway.jsonpath.JsonPath.read(app.body(), "$.q")).isEqualTo("사진");
    }
}
