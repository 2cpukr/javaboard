package com.javaboard.controller.adcheck;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.service.adcheck.AdCheckSettings;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * What the AI reported stays as it was reported, whoever wrote it, until somebody says nothing is wrong with it; a post
 * confirmed as an advertisement stays in the lists, marked "광고" with its title struck through.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AdConfirmedTest extends AdCheckTestSupport {

    private static final String LIST = "/boards/adcon_on";
    private static final String MARK = "title=\"관리자가 광고로 확인한 글\"";
    private static final String NO_EDIT = "광고로 신고된 글은 수정할 수 없습니다.";
    private static final String NO_DELETE = "광고로 신고된 글은 삭제할 수 없습니다.";

    private Board on;

    @BeforeAll
    void seed() {
        members(Map.of("adcon-writer", "광고쟁이", "adcon-reader", "광고읽음", "adcon-manager", "광고확인"));
        menuAdmin("adcon-admin", PASSWORD);
        on = board(openGroup("adcon_group", "광고 확인 그룹"), "adcon_on", "광고 확인하는 곳", true);
        grantDefaults("BOARD", on.getId());
        allow("BOARD", on.getId(), AclPermission.MANAGE, AclSubjectType.USER, userId("adcon-manager"));
        jdbcTemplate.update("UPDATE boards SET find_ads = TRUE, secret_mode = 'OPTIONAL' WHERE id = ?", on.getId());
    }

    private long post(String title, String verdict) throws Exception {
        answer(verdict);
        long id = write(member("adcon-writer"), on, title, "광고 본문");
        looked();
        return id;
    }

    private void handle(String target, long id, String status) throws Exception {
        assertThat(sendJson("PUT", "/api/admin/reports/" + reports(target, id).getFirst().get("ID") + "/status", "adcon-admin",
                PASSWORD, "{\"status\":\"" + status + "\"}").statusCode()).isEqualTo(200);
    }

    private String status(String target, long id) {
        return (String) reports(target, id).getFirst().get("STATUS");
    }

    /** The post's line in the board's list. */
    private String row(HttpClient client, long id) throws Exception {
        var page = page(client, LIST);
        int from = page.indexOf("id=\"post-" + id + "\"");
        return page.substring(from, page.indexOf("</li>", from));
    }

    @Test
    void aConfirmedAdvertisementStaysInTheListMarkedSoForEveryone() throws Exception {
        long id = post("목록에 남는 광고", SURE);
        long other = post("아직 안 본 광고", SURE);
        assertThat(row(member("adcon-reader"), id)).contains("aria-label=\"비밀글\"").doesNotContain(MARK);
        handle("ARTICLE", id, "DONE");
        for (var client : List.of(member("adcon-reader"), member("adcon-writer"), member("adcon-manager"))) {
            assertThat(row(client, id)).contains(MARK, "목록에 남는 광고").doesNotContain("aria-label=\"비밀글\"");
            assertThat(row(client, other)).contains("aria-label=\"비밀글\"").doesNotContain(MARK);
        }
        var list = "/api/v1/boards/adcon_on/articles";
        assertThat(appCall("GET", list, appToken("adcon-reader", PASSWORD), null).body())
                .containsPattern("\"title\":\"목록에 남는 광고\"[^}]*\"confirmedAd\":true")
                .doesNotContainPattern("\"title\":\"아직 안 본 광고\"[^}]*\"confirmedAd\"");
        assertThat(page(member("adcon-writer"), LIST + "/" + id)).contains(MARK);

        handle("ARTICLE", id, "NO_ACTION");
        assertThat(row(member("adcon-reader"), id)).doesNotContain(MARK, "aria-label=\"비밀글\"");
    }

    @Test
    void whoMayNotOpenItIsToldWhy() throws Exception {
        long id = post("눌러 보는 광고", SURE);
        handle("ARTICLE", id, "DONE");
        var why = "관리자가 광고로 확인한 글입니다. 글쓴이와 관리자만 볼 수 있습니다.";
        for (var client : List.of(browser(), member("adcon-reader"))) {
            var page = get(client, LIST + "/" + id);
            assertThat(page.statusCode()).isEqualTo(403);
            assertThat(page.body()).contains(why, "광고 확인하는 곳 목록으로").doesNotContain("광고 본문", "로그인한 뒤 다시");
            assertThat(client.send(request(LIST + "/" + id + "?refusal").header("Accept", "application/json").build(),
                    HttpResponse.BodyHandlers.ofString()).body()).contains(why);
        }
        var app = appCall("GET", "/api/v1/boards/adcon_on/articles/" + id, appToken("adcon-reader", PASSWORD), null);
        assertThat(app.statusCode()).isEqualTo(403);
        assertThat(app.body()).contains(why).doesNotContain("광고 본문");
    }

    @Test
    void itsAuthorNeitherEditsNorDeletesAReportedPost() throws Exception {
        var writer = member("adcon-writer");
        var token = appToken("adcon-writer", PASSWORD);
        for (var verdict : List.of(AD, SURE)) {
            long id = post("그대로 둘 광고", verdict);
            var path = LIST + "/" + id;
            var app = "/api/v1/boards/adcon_on/articles/" + id;
            for (var step : List.of("OPEN", "DONE")) {
                if ("DONE".equals(step)) {
                    handle("ARTICLE", id, step);
                }
                assertThat(page(writer, path)).contains("data-refused=\"" + NO_EDIT + "\"").doesNotContain("/secret\"");
                assertThat(get(writer, path + "/edit").body()).contains(NO_EDIT);
                assertThat(submitForm(writer, path, path + "/edit", fields("바꿔치기", "멀쩡한 글", false)).statusCode()).isEqualTo(409);
                assertThat(submitForm(writer, path, path + "/delete", Map.of()).body()).contains(NO_DELETE);
                assertThat(submitForm(writer, path, path + "/secret", Map.of("secret", "true")).statusCode()).isEqualTo(409);

                assertThat(appCall("GET", app, token, null).body()).contains("\"editRefusal\":\"" + NO_EDIT + "\"");
                var edited = appCall("PUT", app, token, "{\"title\":\"바꿔치기\",\"content\":\"멀쩡한 글\"}");
                assertThat(edited.statusCode()).isEqualTo(409);
                assertThat(edited.body()).contains(NO_EDIT);
                var deleted = appCall("DELETE", app, token, null);
                assertThat(deleted.statusCode()).isEqualTo(409);
                assertThat(deleted.body()).contains(NO_DELETE);
            }
            assertThat(jdbcTemplate.queryForObject("SELECT title FROM articles WHERE id = ?", String.class, id)).isEqualTo("그대로 둘 광고");

            handle("ARTICLE", id, "NO_ACTION");
            answer(NO_AD);
            assertThat(submitForm(writer, path, path + "/edit", fields("고친 글", "고침", false)).statusCode()).isEqualTo(302);
            assertThat(submitForm(writer, path, path + "/delete", Map.of()).statusCode()).isEqualTo(302);
        }
    }

    @Test
    void aManagerDeletesItAndOpeningItOnThePostSaysNothingIsWrong() throws Exception {
        var manager = member("adcon-manager");
        long opened = post("글에서 여는 글", SURE);
        var path = LIST + "/" + opened;
        submitForm(manager, path, path + "/secret", Map.of("secret", "false"));
        assertThat(status("ARTICLE", opened)).isEqualTo("NO_ACTION");
        assertThat(get(member("adcon-writer"), path + "/edit").statusCode()).isEqualTo(200);

        long gone = post("관리자가 지울 광고", SURE);
        assertThat(submitForm(manager, LIST + "/" + gone, LIST + "/" + gone + "/delete", Map.of()).statusCode()).isEqualTo(302);
    }

    @Test
    void theSameHoldsForComments() throws Exception {
        answer(NO_AD);
        long article = write(member("adcon-reader"), on, "댓글 받을 글", "본문");
        looked();
        siteSettings().put(AdCheckSettings.COMMENTS_KEY, true);
        var writer = member("adcon-writer");
        var token = appToken("adcon-writer", PASSWORD);
        var path = LIST + "/" + article;
        for (var verdict : List.of(AD, SURE)) {
            answer(verdict);
            submitForm(writer, path, path + "/comments", Map.of("content", "댓글 광고"));
            looked();
            long id = jdbcTemplate.queryForObject("SELECT MAX(id) FROM article_comments WHERE article_id = ?", Long.class, article);
            var comment = path + "/comments/" + id;
            assertThat(page(writer, path)).contains("data-refused=\"광고로 신고된 댓글은 수정할 수 없습니다.\"")
                    .doesNotContain("edit-form-" + id, comment + "/secret");
            assertThat(page(member("adcon-reader"), path)).doesNotContain("data-refused=\"광고로");
            // Written before the AI answered, sent after it: what they wrote comes back with why.
            var refused = submitForm(writer, path, comment + "/edit", Map.of("content", "멀쩡한 말"));
            assertThat(page(writer, location(refused).replaceFirst("#.*$", ""))).contains("class=\"comment-error", "멀쩡한 말</textarea>");
            assertThat(page(writer, path)).contains("댓글 광고").doesNotContain("멀쩡한 말");
            assertThat(submitForm(writer, path, comment + "/delete", Map.of()).statusCode()).isEqualTo(409);
            assertThat(submitForm(writer, path, comment + "/secret", Map.of("secret", "true")).statusCode()).isEqualTo(409);

            var comments = "/api/v1/boards/adcon_on/articles/" + article + "/comments";
            assertThat(appCall("GET", comments, token, null).body()).contains("\"reportedAd\":true");
            assertThat(appCall("GET", comments, appToken("adcon-reader", PASSWORD), null).body()).doesNotContain("reportedAd");
            assertThat(appCall("PUT", comments + "/" + id, token, "{\"content\":\"멀쩡한 말\"}").statusCode()).isEqualTo(409);
            assertThat(appCall("DELETE", comments + "/" + id, token, null).statusCode()).isEqualTo(409);

            handle("COMMENT", id, "NO_ACTION");
            assertThat(submitForm(writer, path, comment + "/edit", Map.of("content", "고친 말")).statusCode()).isEqualTo(302);
            assertThat(submitForm(writer, path, comment + "/delete", Map.of()).statusCode()).isEqualTo(302);
        }
    }
}
