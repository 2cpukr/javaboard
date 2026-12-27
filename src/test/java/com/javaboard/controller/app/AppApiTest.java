package com.javaboard.controller.app;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.domain.member.User;
import com.javaboard.repository.security.AdminUserRepository;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;

import java.net.http.HttpRequest;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The member app API ({@code /api/v1}): signing in with tokens, refreshing and signing out, the app information
 * (versions, maintenance), and boards, posts and comments under the board rules. Usernames start with "app-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AppApiTest extends BoardWebTest {

    @Autowired
    private AdminUserRepository adminUserRepository;

    private Board board;
    private Board secret;

    @BeforeAll
    void seed() {
        members(Map.of("app-writer", "앱글쓴이", "app-other", "앱다른이", "app-mover", "앱이사", "app-quitter", "앱탈퇴"));
        // The super administrator is an administrator only; other administrators sign in to the app as members.
        adminUserRepository.save(new AdminUser(userRepository.save(new User("app-admin", passwordEncoder.encode(PASSWORD))),
                AdminRole.SUPER_ADMIN));
        var group = openGroup("app_group", "앱 그룹");
        board = board(group, "app_board", "앱 게시판", true);
        secret = board(group, "app_secret", "앱 비밀 게시판", true);
        jdbcTemplate.update("UPDATE boards SET secret_mode = 'ALWAYS' WHERE id = ?", secret.getId());
    }

    @AfterEach
    void resetSettings() {
        setting("app.maintenance", "false");
        setting("app.android_min_version", "");
        setting("app.android_latest_version", "");
        setting("app.ios_min_version", "");
        setting("app.login_keep_days", "30");
    }

    private void setting(String key, String value) {
        jdbcTemplate.update("UPDATE site_settings SET setting_value = ? WHERE setting_key = ?", value, key);
    }

    private String accessToken(String username) throws Exception {
        return appToken(username, PASSWORD);
    }

    private long create(String token, Board on, String body) throws Exception {
        var response = appCall("POST", "/api/v1/boards/" + on.getCode() + "/articles", token, body);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        return ((Number) JsonPath.read(response.body(), "$.id")).longValue();
    }

    @Test
    void membersSignInWithTokensAndNoSession() throws Exception {
        var response = appSignIn("app-writer", PASSWORD);
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().allValues(HttpHeaders.SET_COOKIE)).isEmpty();
        assertThat((String) JsonPath.read(response.body(), "$.tokens.tokenType")).isEqualTo("Bearer");
        assertThat((String) JsonPath.read(response.body(), "$.member.nickname")).isEqualTo("앱글쓴이");
        String access = JsonPath.read(response.body(), "$.tokens.accessToken");
        String refresh = JsonPath.read(response.body(), "$.tokens.refreshToken");
        // Only hashes are kept.
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM app_sessions WHERE access_token_hash = ? OR refresh_token_hash = ?",
                Integer.class, access, refresh)).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT device_name FROM app_sessions s JOIN users u ON u.id = s.user_id "
                + "WHERE u.username = 'app-writer' ORDER BY s.id DESC LIMIT 1", String.class)).isEqualTo("테스트폰");
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM security_audit_logs WHERE action = 'LOGIN_SUCCESS' "
                + "AND detail LIKE '%client=app%'", Integer.class)).isPositive();

        var me = appCall("GET", "/api/v1/me", access, null);
        assertThat(me.statusCode()).isEqualTo(200);
        assertThat((String) JsonPath.read(me.body(), "$.username")).isEqualTo("app-writer");
        assertThat(me.headers().allValues(HttpHeaders.SET_COOKIE)).isEmpty();
    }

    @Test
    void wrongPasswordsAndAdministratorAccountsAreRefusedAlike() throws Exception {
        var wrong = appSignIn("app-writer", "wrong-password");
        var admin = appSignIn("app-admin", PASSWORD);
        assertThat(wrong.statusCode()).isEqualTo(401);
        assertThat(admin.statusCode()).isEqualTo(401);
        assertThat((String) JsonPath.read(admin.body(), "$.detail")).isEqualTo(JsonPath.read(wrong.body(), "$.detail"))
                .isEqualTo("아이디 또는 비밀번호가 올바르지 않습니다.");
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM security_audit_logs WHERE action = 'LOGIN_FAILURE' "
                + "AND path = '/api/v1/auth/login'", Integer.class)).isGreaterThanOrEqualTo(2);
    }

    @Test
    void requestsWithoutOrWithBadTokensGet401() throws Exception {
        var anonymous = appCall("POST", "/api/v1/boards/app_board/articles", null, "{\"title\":\"t\",\"content\":\"c\"}");
        assertThat(anonymous.statusCode()).isEqualTo(401);
        assertThat(anonymous.headers().firstValue(HttpHeaders.WWW_AUTHENTICATE)).contains("Bearer");
        var bad = appCall("GET", "/api/v1/me", "not-a-token", null);
        assertThat(bad.statusCode()).isEqualTo(401);
        assertThat(bad.headers().firstValue(HttpHeaders.WWW_AUTHENTICATE)).contains("Bearer error=\"invalid_token\"");
        // HTTP Basic does not sign in here.
        assertThat(send(request("/api/v1/me", "app-writer", PASSWORD)).statusCode()).isEqualTo(401);
    }

    @Test
    void refreshingChangesBothTokensAndExtendsTheSignIn() throws Exception {
        setting("app.login_keep_days", "7");
        var first = appSignIn("app-mover", PASSWORD);
        String access = JsonPath.read(first.body(), "$.tokens.accessToken");
        String refresh = JsonPath.read(first.body(), "$.tokens.refreshToken");
        var until = Instant.parse(JsonPath.read(first.body(), "$.tokens.refreshTokenExpiresAt"));
        assertThat(Duration.between(Instant.now(), until)).isBetween(Duration.ofDays(7).minusMinutes(5), Duration.ofDays(7));

        var renewed = appCall("POST", "/api/v1/auth/refresh", null, "{\"refreshToken\":\"" + refresh + "\"}");
        assertThat(renewed.statusCode()).as(renewed.body()).isEqualTo(200);
        String newAccess = JsonPath.read(renewed.body(), "$.accessToken");
        String newRefresh = JsonPath.read(renewed.body(), "$.refreshToken");
        assertThat(newAccess).isNotEqualTo(access);
        assertThat(newRefresh).isNotEqualTo(refresh);
        assertThat(appCall("GET", "/api/v1/me", access, null).statusCode()).isEqualTo(401);
        assertThat(appCall("GET", "/api/v1/me", newAccess, null).statusCode()).isEqualTo(200);
        // A refresh token works once.
        assertThat(appCall("POST", "/api/v1/auth/refresh", null, "{\"refreshToken\":\"" + refresh + "\"}").statusCode()).isEqualTo(401);

        var out = appCall("POST", "/api/v1/auth/logout", newAccess, null);
        assertThat(out.statusCode()).isEqualTo(204);
        assertThat(appCall("GET", "/api/v1/me", newAccess, null).statusCode()).isEqualTo(401);
        assertThat(appCall("POST", "/api/v1/auth/refresh", null, "{\"refreshToken\":\"" + newRefresh + "\"}").statusCode()).isEqualTo(401);
    }

    @Test
    void aNewPasswordOrAWithdrawnAccountEndsTheAppSignIn() throws Exception {
        var response = appSignIn("app-quitter", PASSWORD);
        String access = JsonPath.read(response.body(), "$.tokens.accessToken");
        String refresh = JsonPath.read(response.body(), "$.tokens.refreshToken");
        jdbcTemplate.update("UPDATE users SET password_hash = ? WHERE username = 'app-quitter'", passwordEncoder.encode("New!pass2"));
        assertThat(appCall("GET", "/api/v1/me", access, null).statusCode()).isEqualTo(401);
        assertThat(appCall("POST", "/api/v1/auth/refresh", null, "{\"refreshToken\":\"" + refresh + "\"}").statusCode()).isEqualTo(401);
        jdbcTemplate.update("UPDATE users SET password_hash = ? WHERE username = 'app-quitter'", passwordEncoder.encode(PASSWORD));

        var again = accessToken("app-quitter");
        jdbcTemplate.update("UPDATE users SET status = 'BLOCKED' WHERE username = 'app-quitter'");
        try {
            assertThat(appCall("GET", "/api/v1/me", again, null).statusCode()).isEqualTo(401);
        } finally {
            jdbcTemplate.update("UPDATE users SET status = 'ACTIVE' WHERE username = 'app-quitter'");
        }
    }

    private HttpRequest.Builder fromApp(String path, String platform, String version) {
        return request(path).header("X-App-Platform", platform).header("X-App-Version", version);
    }

    @Test
    void androidAndIosHaveTheirOwnMinimumVersion() throws Exception {
        setting("app.android_min_version", "1.2.0");
        setting("app.ios_min_version", "1.0.5");

        assertThat(send(fromApp("/api/v1/boards", "android", "1.1.0")).statusCode()).isEqualTo(426);
        assertThat(send(fromApp("/api/v1/boards", "ios", "1.1.0")).statusCode()).isEqualTo(200);
        var refused = send(fromApp("/api/v1/boards", "ios", "1.0.4"));
        assertThat(refused.statusCode()).isEqualTo(426);
        assertThat((String) JsonPath.read(refused.body(), "$.minVersion")).isEqualTo("1.0.5");
        assertThat(send(fromApp("/api/v1/boards", "windows", "0.1")).statusCode()).as("not one of the two").isEqualTo(200);

        var android = send(fromApp("/api/v1/app", "android", "1.1.0"));
        assertThat((String) JsonPath.read(android.body(), "$.minVersion")).isEqualTo("1.2.0");
        assertThat((Boolean) JsonPath.read(android.body(), "$.updateRequired")).isTrue();
        var ios = send(fromApp("/api/v1/app", "ios", "1.1.0"));
        assertThat((String) JsonPath.read(ios.body(), "$.minVersion")).isEqualTo("1.0.5");
        assertThat((Boolean) JsonPath.read(ios.body(), "$.updateRequired")).isFalse();
    }

    @Test
    void theAppInformationTellsVersionsAndMaintenance() throws Exception {
        setting("app.android_min_version", "1.2.0");
        setting("app.android_latest_version", "1.5");
        var old = send(fromApp("/api/v1/app", "android", "1.1.9"));
        assertThat(old.statusCode()).isEqualTo(200);
        assertThat((Boolean) JsonPath.read(old.body(), "$.updateRequired")).isTrue();
        assertThat((Boolean) JsonPath.read(old.body(), "$.updateAvailable")).isTrue();
        assertThat((String) JsonPath.read(old.body(), "$.termsUrl")).isEqualTo("/legal/terms");
        var current = send(fromApp("/api/v1/app", "android", "1.5.0"));
        assertThat((Boolean) JsonPath.read(current.body(), "$.updateRequired")).isFalse();
        assertThat((Boolean) JsonPath.read(current.body(), "$.updateAvailable")).isFalse();

        // An app below the minimum can do nothing else; one that does not say its version is not checked.
        var refused = send(fromApp("/api/v1/boards", "android", "1.1.9"));
        assertThat(refused.statusCode()).isEqualTo(426);
        assertThat((Boolean) JsonPath.read(refused.body(), "$.updateRequired")).isTrue();
        assertThat(send(fromApp("/api/v1/boards", "android", "1.2")).statusCode()).isEqualTo(200);
        assertThat(send(request("/api/v1/boards")).statusCode()).isEqualTo(200);

        setting("app.maintenance", "true");
        setting("app.maintenance_message", "새벽 점검 중입니다.");
        var closed = appSignIn("app-writer", PASSWORD);
        assertThat(closed.statusCode()).isEqualTo(503);
        assertThat((String) JsonPath.read(closed.body(), "$.detail")).isEqualTo("새벽 점검 중입니다.");
        assertThat((Boolean) JsonPath.read(closed.body(), "$.maintenance")).isTrue();
        var info = send(request("/api/v1/app"));
        assertThat(info.statusCode()).isEqualTo(200);
        assertThat((String) JsonPath.read(info.body(), "$.maintenanceMessage")).isEqualTo("새벽 점검 중입니다.");
        assertThat((Integer) JsonPath.read(info.body(), "$.maxContentLength")).isEqualTo(20_000);
        assertThat((Integer) JsonPath.read(info.body(), "$.maxCommentLength")).isEqualTo(2_000);
        assertThat((Integer) JsonPath.read(info.body(), "$.maxMessageLength")).isEqualTo(1_000);
        assertThat((Integer) JsonPath.read(info.body(), "$.minSearchWordLength")).as("H2: no two-letter search").isEqualTo(3);
        assertThat((String) JsonPath.read(info.body(), "$.sharePath")).isEqualTo("/boards/{code}/{id}");
        assertThat((Object) JsonPath.read(info.body(), "$.siteUrl")).as("no site address set").isNull();
    }

    @Test
    void membersWriteReadEditAndDeletePostsAndComments() throws Exception {
        var writer = accessToken("app-writer");
        var other = accessToken("app-other");
        var boards = send(request("/api/v1/boards"));
        assertThat(boards.statusCode()).isEqualTo(200);
        List<String> codes = JsonPath.read(boards.body(), "$[*].boards[*].code");
        assertThat(codes).contains("app_board");
        var info = appCall("GET", "/api/v1/boards/app_board", writer, null);
        assertThat((Boolean) JsonPath.read(info.body(), "$.permissions.write")).isTrue();

        long id = create(writer, board, "{\"title\":\"앱에서 쓴 글\",\"content\":\"<b>본문</b> 한 줄\"}");
        var list = send(request("/api/v1/boards/app_board/articles"));
        assertThat(list.statusCode()).isEqualTo(200);
        List<String> titles = JsonPath.read(list.body(), "$.rows[*].title");
        assertThat(titles).contains("앱에서 쓴 글");
        var searched = send(request("/api/v1/boards/app_board/articles?field=TITLE&q=" + java.net.URLEncoder.encode("앱에서", java.nio.charset.StandardCharsets.UTF_8)));
        assertThat((Integer) JsonPath.read(searched.body(), "$.total")).isEqualTo(1);
        var withShortWord = send(request("/api/v1/boards/app_board/articles?field=TITLE&q=" + java.net.URLEncoder.encode("앱에서 쓴", java.nio.charset.StandardCharsets.UTF_8)));
        assertThat((Integer) JsonPath.read(withShortWord.body(), "$.total")).isEqualTo(1);
        // Without pg_bigm one of the words needs three letters, as on the web.
        var tooShort = send(request("/api/v1/boards/app_board/articles?field=TITLE&q=" + java.net.URLEncoder.encode("앱에", java.nio.charset.StandardCharsets.UTF_8)));
        assertThat(tooShort.statusCode()).isEqualTo(400);
        assertThat(tooShort.body()).contains("3글자 이상인 낱말을 하나는 넣어 주세요.");

        var comment = appCall("POST", "/api/v1/boards/app_board/articles/" + id + "/comments", other, "{\"content\":\"앱 댓글\"}");
        assertThat(comment.statusCode()).as(comment.body()).isEqualTo(201);
        long commentId = ((Number) JsonPath.read(comment.body(), "$.id")).longValue();
        var reply = appCall("POST", "/api/v1/boards/app_board/articles/" + id + "/comments", writer,
                "{\"content\":\"답글\",\"parentId\":" + commentId + "}");
        assertThat(reply.statusCode()).isEqualTo(201);

        var view = appCall("GET", "/api/v1/boards/app_board/articles/" + id, other, null);
        assertThat(view.statusCode()).isEqualTo(200);
        assertThat((String) JsonPath.read(view.body(), "$.article.content")).isEqualTo("<b>본문</b> 한 줄");
        assertThat(JsonPath.<Map<String, Object>>read(view.body(), "$.article")).doesNotContainKey("mine");
        assertThat((Integer) JsonPath.read(view.body(), "$.comments.count")).isEqualTo(2);
        // Comments come in pages (page, pages.current, pages.total); a page past the last shows the last.
        var commentPage = appCall("GET", "/api/v1/boards/app_board/articles/" + id + "/comments?page=9", other, null);
        assertThat(commentPage.statusCode()).isEqualTo(200);
        assertThat((Integer) JsonPath.read(commentPage.body(), "$.pages.current")).isEqualTo(1);
        assertThat((Integer) JsonPath.read(commentPage.body(), "$.pages.total")).isEqualTo(1);
        assertThat((Integer) JsonPath.read(commentPage.body(), "$.items.length()")).isEqualTo(2);
        // Counted once per app sign-in, never for the author.
        appCall("GET", "/api/v1/boards/app_board/articles/" + id, other, null);
        appCall("GET", "/api/v1/boards/app_board/articles/" + id, writer, null);
        assertThat(jdbcTemplate.queryForObject("SELECT view_count FROM articles WHERE id = ?", Integer.class, id)).isEqualTo(1);

        // Only the author edits; the other member is refused.
        assertThat(appCall("PUT", "/api/v1/boards/app_board/articles/" + id, other,
                "{\"title\":\"남이 고침\",\"content\":\"x\"}").statusCode()).isEqualTo(403);
        assertThat(appCall("PUT", "/api/v1/boards/app_board/articles/" + id, writer,
                "{\"title\":\"고친 제목\",\"content\":\"고친 본문\"}").statusCode()).isEqualTo(204);
        assertThat(jdbcTemplate.queryForObject("SELECT title FROM articles WHERE id = ?", String.class, id)).isEqualTo("고친 제목");
        assertThat(appCall("PUT", "/api/v1/boards/app_board/articles/" + id + "/comments/" + commentId, writer,
                "{\"content\":\"남의 댓글\"}").statusCode()).isEqualTo(403);
        assertThat(appCall("PUT", "/api/v1/boards/app_board/articles/" + id + "/comments/" + commentId, other,
                "{\"content\":\"고친 댓글\"}").statusCode()).isEqualTo(204);

        // Others' comments keep the post from its author; the comment's author deletes theirs.
        assertThat(appCall("DELETE", "/api/v1/boards/app_board/articles/" + id + "/comments/" + commentId, other, null).statusCode())
                .isEqualTo(204);
        var comments = send(request("/api/v1/boards/app_board/articles/" + id + "/comments"));
        assertThat(comments.statusCode()).isEqualTo(200);
        assertThat(appCall("DELETE", "/api/v1/boards/app_board/articles/" + id, writer, null).statusCode()).isEqualTo(204);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM articles WHERE id = ?", Integer.class, id)).isZero();
    }

    @Test
    void postsAreCheckedLikeTheWebForm() throws Exception {
        var writer = accessToken("app-writer");
        var empty = appCall("POST", "/api/v1/boards/app_board/articles", writer, "{\"title\":\"\",\"content\":\"본문\"}");
        assertThat(empty.statusCode()).isEqualTo(400);
        assertThat(empty.body()).contains("제목을 입력하세요.");
        var control = appCall("POST", "/api/v1/boards/app_board/articles/1/comments", writer, "{\"content\":\"널\\u0000문자\"}");
        assertThat(control.statusCode()).isEqualTo(400);
        assertThat(appCall("POST", "/api/v1/boards/no_such_board/articles", writer, "{\"title\":\"t\",\"content\":\"c\"}").statusCode())
                .isEqualTo(404);
    }

    @Test
    void secretPostsOpenOnlyForTheirAuthors() throws Exception {
        var writer = accessToken("app-writer");
        var other = accessToken("app-other");
        long id = create(writer, secret, "{\"title\":\"비밀 이야기\",\"content\":\"아무도 몰라\"}");
        assertThat(appCall("GET", "/api/v1/boards/app_secret/articles/" + id, writer, null).statusCode()).isEqualTo(200);
        var refused = appCall("GET", "/api/v1/boards/app_secret/articles/" + id, other, null);
        assertThat(refused.statusCode()).isEqualTo(403);
        assertThat(refused.body()).doesNotContain("아무도 몰라");
        assertThat(send(request("/api/v1/boards/app_secret/articles/" + id)).statusCode()).isEqualTo(403);
        assertThat(appCall("GET", "/api/v1/boards/app_secret/articles/" + id + "/comments", other, null).statusCode()).isEqualTo(403);
        var list = appCall("GET", "/api/v1/boards/app_secret/articles", other, null);
        assertThat((Boolean) JsonPath.read(list.body(), "$.rows[0].secret")).isTrue();
    }
}
