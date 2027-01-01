package com.javaboard.controller.adcheck;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.service.adcheck.AdCheckSettings;
import com.javaboard.service.report.AdPauseSettings;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.sql.Timestamp;
import java.time.Duration;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A member whose post the AI closed as an advertisement may not write for a while, longer each time, until an
 * administrator says it was none; the report lists say so beside their name. Usernames start with "adpse-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AdPauseTest extends AdCheckTestSupport {

    private static final String WHY = "AI가 광고로 본 글이 있어 글쓰기가 정지되었습니다.";

    private Board board;
    private long other;

    @BeforeAll
    void seed() throws Exception {
        members(Map.of("adpse-writer", "정지될이", "adpse-reader", "정지봄", "adpse-manager", "정지지기"));
        menuAdmin("adpse-admin", PASSWORD);
        board = board(openGroup("adpse_group", "정지 그룹"), "adpse_on", "정지 게시판", true);
        grantDefaults("BOARD", board.getId());
        allow("BOARD", board.getId(), AclPermission.MANAGE, AclSubjectType.USER, userId("adpse-manager"));
        other = write(member("adpse-reader"), board, "남의 글", "본문");
        jdbcTemplate.update("UPDATE boards SET find_ads = TRUE WHERE id = ?", board.getId());
    }

    @BeforeEach
    void on() {
        siteSettings().put(AdPauseSettings.ON_KEY, true);
        jdbcTemplate.update("DELETE FROM board_reports WHERE board_id = ?", board.getId());
        answer(SURE);
    }

    private long caught(HttpClient client) throws Exception {
        long id = write(client, board, "광고 글", "여기로 오세요");
        looked();
        return id;
    }

    /** As if everything caught so far had been caught earlier. */
    private void earlier(Duration by) {
        for (var row : jdbcTemplate.queryForList("SELECT id, created_at FROM board_reports WHERE board_id = ?", board.getId())) {
            jdbcTemplate.update("UPDATE board_reports SET created_at = ? WHERE id = ?",
                    Timestamp.from(((Timestamp) row.get("CREATED_AT")).toInstant().minus(by)), row.get("ID"));
        }
    }

    private boolean mayWrite(HttpClient client) throws Exception {
        var answer = get(client, "/boards/adpse_on/write?refusal");
        if (answer.statusCode() == 200) {
            assertThat(answer.body()).contains(WHY);
        }
        return answer.statusCode() == 204;
    }

    private HttpResponse<String> comment(HttpClient client) throws Exception {
        return submitForm(client, "/boards/adpse_on/" + other, "/boards/adpse_on/" + other + "/comments", Map.of("content", "댓글입니다"));
    }

    @Test
    void eachTimeStopsWritingLonger() throws Exception {
        var writer = member("adpse-writer");
        for (int hours : new int[]{1, 24, 72, 72}) {
            caught(writer);
            assertThat(mayWrite(writer)).as("caught").isFalse();
            earlier(Duration.ofHours(hours).minusMinutes(5));
            assertThat(mayWrite(writer)).as("just before %d hours", hours).isFalse();
            earlier(Duration.ofMinutes(6));
            assertThat(mayWrite(writer)).as("after %d hours", hours).isTrue();
        }
        earlier(Duration.ofDays(31));
        caught(writer);
        earlier(Duration.ofMinutes(61));
        assertThat(mayWrite(writer)).as("the old ones no longer count").isTrue();
    }

    @Test
    void neitherPostsNorCommentsAreTakenButReadingAndAnsweringTheAiAre() throws Exception {
        var writer = member("adpse-writer");
        long closed = caught(writer);
        int before = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM article_comments WHERE article_id = ?", Integer.class, other);
        comment(writer);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM article_comments WHERE article_id = ?", Integer.class, other)).isEqualTo(before);
        assertThat(submitForm(writer, "/boards/adpse_on", "/boards/adpse_on/write", fields("또 광고", "본문", false)).body()).contains(WHY);
        page(writer, "/boards/adpse_on/" + other); // gives the refused comment back once
        assertThat(page(writer, "/boards/adpse_on/" + other)).contains(WHY, "write-wait");
        assertThat(submitForm(writer, "/boards/adpse_on/" + closed, "/boards/adpse_on/" + closed + "/not-ad", Map.of()).statusCode()).isEqualTo(302);
        assertThat(mayWrite(member("adpse-reader"))).as("nobody else").isTrue();
    }

    @Test
    void severalPostsPutUpAtOnceAreOneTime() throws Exception {
        var writer = member("adpse-writer");
        // Both were there before the first was looked at.
        siteSettings().put(AdPauseSettings.ON_KEY, false);
        caught(writer);
        caught(writer);
        siteSettings().put(AdPauseSettings.ON_KEY, true);
        assertThat(mayWrite(writer)).isFalse();
        earlier(Duration.ofMinutes(61));
        assertThat(mayWrite(writer)).isTrue();
    }

    @Test
    void oneThatWasNoAdvertisementStopsNothingAndDoesNotCount() throws Exception {
        var writer = member("adpse-writer");
        long article = caught(writer);
        var report = reports("ARTICLE", article).getFirst().get("ID");
        assertThat(sendJson("PUT", "/api/admin/reports/" + report + "/status", "adpse-admin", PASSWORD, "{\"status\":\"NO_ACTION\"}").statusCode()).isLessThan(300);
        assertThat(mayWrite(writer)).isTrue();
        caught(writer);
        earlier(Duration.ofMinutes(61));
        assertThat(mayWrite(writer)).as("the first time still").isTrue();
    }

    @Test
    void aCommentClosedAsAnAdvertisementCountsToo() throws Exception {
        var writer = member("adpse-writer");
        siteSettings().put(AdCheckSettings.COMMENTS_KEY, true);
        try {
            comment(writer);
            looked();
        } finally {
            siteSettings().put(AdCheckSettings.COMMENTS_KEY, false);
        }
        assertThat(mayWrite(writer)).isFalse();
        earlier(Duration.ofMinutes(61));
        caught(writer);
        earlier(Duration.ofHours(2));
        assertThat(mayWrite(writer)).as("the second time").isFalse();
    }

    @Test
    void theAppIsToldWhyAndUntilWhen() throws Exception {
        caught(member("adpse-writer"));
        var token = appToken("adpse-writer", PASSWORD);
        assertThat(appCall("GET", "/api/v1/boards/adpse_on/post-wait", token, null).body()).contains(WHY, "\"millis\":");
        assertThat(appCall("GET", "/api/v1/boards/adpse_on/articles/" + other, token, null).body()).containsPattern("\"commentWait\":\\{[^}]*" + WHY);
    }

    @Test
    void turnedOffNobodyIsStopped() throws Exception {
        siteSettings().put(AdPauseSettings.ON_KEY, false);
        var writer = member("adpse-writer");
        caught(writer);
        assertThat(mayWrite(writer)).isTrue();
        siteSettings().put(AdPauseSettings.ON_KEY, true);
        assertThat(mayWrite(writer)).isFalse();
        var looked = jdbcTemplate.queryForList("SELECT id FROM boards WHERE find_ads = TRUE", Long.class);
        jdbcTemplate.update("UPDATE boards SET find_ads = FALSE");
        try {
            assertThat(mayWrite(writer)).as("no board is looked at any more").isTrue();
        } finally {
            looked.forEach(id -> jdbcTemplate.update("UPDATE boards SET find_ads = TRUE WHERE id = ?", id));
        }
    }

    @Test
    void theListsSayWhoItIsAndOnlyAdministratorsGetTheAddress() throws Exception {
        long article = caught(member("adpse-writer"));
        var said = new String[]{"정지될이", "가입, 1일째", "AI 광고 1번째", "1시간 정지 중"};
        var admin = browser();
        login(admin, "adpse-admin", PASSWORD);
        assertThat(page(admin, "/admin/reports")).contains(said).contains("127.0.0.*", "개인정보 보기").doesNotContain("127.0.0.1<");
        assertThat(page(member("adpse-manager"), "/boards/adpse_on/reports")).contains(said).doesNotContain("127.0.0", "개인정보 보기");

        var path = "/api/admin/reports/" + reports("ARTICLE", article).getFirst().get("ID") + "/personal";
        assertThat(sendJson("POST", path, "adpse-admin", PASSWORD, "{}").body()).contains("\"ip\":\"127.0.0.1\"");
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM admin_audit_logs WHERE action = 'LOG_MEMBER_VIEW' AND target_id = ?",
                Integer.class, userId("adpse-writer"))).isEqualTo(1);
    }
}
