package com.javaboard.controller.app;

import com.javaboard.controller.board.BoardWebTest;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The member's own page in the app ({@code /api/v1/me/...}): profile, password, username, consents, verification mail,
 * points and the member's posts and comments, with the web's rules. Usernames start with "appmy-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AppMyPageTest extends BoardWebTest {

    @BeforeAll
    void seed() {
        members(Map.of("appmy-owner", "앱내정보", "appmy-active", "앱내활동", "appmy-pass", "앱비번"));
        board(openGroup("appmy_group", "앱 내 정보 그룹"), "appmy_board", "앱 내 정보 게시판", true);
    }

    @Test
    void aMemberReadsAndChangesTheProfile() throws Exception {
        var token = appToken("appmy-owner", PASSWORD);
        var profile = appCall("GET", "/api/v1/me/profile", token, null);
        assertThat(profile.statusCode()).as(profile.body()).isEqualTo(200);
        assertThat((String) JsonPath.read(profile.body(), "$.profile.nickname")).isEqualTo("앱내정보");
        assertThat((Boolean) JsonPath.read(profile.body(), "$.profile.usernameChangeable")).isFalse();
        assertThat((List<?>) JsonPath.read(profile.body(), "$.social")).isNotNull();
        assertThat(appCall("GET", "/api/v1/me/profile", null, null).statusCode()).isEqualTo(401);

        var saved = appCall("PUT", "/api/v1/me/profile", token,
                "{\"nickname\":\"바뀐앱별명\",\"email\":\"appmy@example.com\",\"currentPassword\":\"" + PASSWORD + "\"}");
        assertThat(saved.statusCode()).as(saved.body()).isEqualTo(200);
        assertThat((String) JsonPath.read(saved.body(), "$.profile.profile.nickname")).isEqualTo("바뀐앱별명");
        assertThat((Object) JsonPath.read(saved.body(), "$.tokens")).as("no new tokens without a new password").isNull();

        assertThat(appCall("PUT", "/api/v1/me/username", token,
                "{\"username\":\"appmy-new\",\"password\":\"" + PASSWORD + "\"}").statusCode())
                .as("only a generated SNS username can change").isEqualTo(400);
        assertThat(appCall("PUT", "/api/v1/me/consents", token, "{\"agreed\":[]}").statusCode()).isEqualTo(200);
        assertThat(appCall("PUT", "/api/v1/me/consents", token, "{\"agreed\":[\"marketing\"],\"channels\":[]}").statusCode())
                .as("agreeing to marketing with the ways sent takes one").isEqualTo(400);
        assertThat(appCall("POST", "/api/v1/me/email-verification", token, null).statusCode())
                .as("nothing is waiting for verification").isEqualTo(400);
    }

    /** The app sends what its screen was opened with too; one that does not yet is taken at its word. */
    @Test
    void aConsentWithdrawnElsewhereIsNotGivenAgainByAnOlderScreen() throws Exception {
        siteSettings().set("policy.marketing.enabled", "true");
        var token = appToken("appmy-active", PASSWORD);
        assertThat(consents(token, "{\"agreed\":[\"marketing\"],\"channels\":[\"notification\"]}")).isEqualTo("true [true,false]");
        assertThat(consents(token, "{\"agreed\":[]}")).as("withdrawn, on the web for one").isEqualTo("false [false,false]");

        var older = "\"agreedBefore\":[\"marketing\"],\"channelsBefore\":[\"notification\"]";
        assertThat(consents(token, "{\"agreed\":[\"marketing\"],\"channels\":[\"notification\",\"message\"]," + older + "}"))
                .as("only 쪽지 was changed there").startsWith("false");
        assertThat(consents(token, "{\"agreed\":[\"marketing\"],\"channels\":[\"message\"],\"agreedBefore\":[],\"channelsBefore\":[]}"))
                .as("agreed to on a screen of now").isEqualTo("true [false,true]");
        assertThat(consents(token, "{\"agreed\":[]," + older + "}")).isEqualTo("false [false,false]");
        assertThat(consents(token, "{\"agreed\":[\"marketing\"],\"channels\":[\"notification\"]}")).isEqualTo("true [true,false]");
    }

    /** Sends the consents and gives what the member agrees to by then: 마케팅, and whether by 알림 and 쪽지. */
    private String consents(String token, String json) throws Exception {
        var saved = appCall("PUT", "/api/v1/me/consents", token, json);
        assertThat(saved.statusCode()).as(saved.body()).isEqualTo(200);
        var marketing = "$.consents[?(@.document.id == 'marketing')]";
        return JsonPath.<List<Object>>read(saved.body(), marketing + ".agreed").getFirst() + " "
                + JsonPath.<List<Object>>read(saved.body(), marketing + ".channels[*].chosen");
    }

    @Test
    void aNewPasswordKeepsThisSessionWithNewTokensAndEndsTheOthers() throws Exception {
        var other = appToken("appmy-pass", PASSWORD);
        var token = appToken("appmy-pass", PASSWORD);
        var wrong = appCall("PUT", "/api/v1/me/profile", token, "{\"nickname\":\"앱비번\",\"email\":\"appmy.pass@example.com\","
                + "\"newPassword\":\"Changed!pass2\",\"newPasswordConfirm\":\"Changed!pass2\",\"currentPassword\":\"nope\"}");
        assertThat(wrong.statusCode()).isEqualTo(400);

        var saved = appCall("PUT", "/api/v1/me/profile", token, "{\"nickname\":\"앱비번\",\"email\":\"appmy.pass@example.com\","
                + "\"newPassword\":\"Changed!pass2\",\"newPasswordConfirm\":\"Changed!pass2\",\"currentPassword\":\"" + PASSWORD + "\"}");
        assertThat(saved.statusCode()).as(saved.body()).isEqualTo(200);
        String access = JsonPath.read(saved.body(), "$.tokens.accessToken");
        assertThat((String) JsonPath.read(saved.body(), "$.tokens.refreshToken")).isNotBlank();

        assertThat(appCall("GET", "/api/v1/me/profile", access, null).statusCode()).isEqualTo(200);
        assertThat(appCall("GET", "/api/v1/me/profile", token, null).statusCode()).as("the old token").isEqualTo(401);
        assertThat(appCall("GET", "/api/v1/me/profile", other, null).statusCode()).as("another session").isEqualTo(401);
        assertThat(appSignIn("appmy-pass", "Changed!pass2").statusCode()).isEqualTo(200);
    }

    @Test
    void aMemberSeesPointsPostsAndComments() throws Exception {
        var token = appToken("appmy-active", PASSWORD);
        var created = appCall("POST", "/api/v1/boards/appmy_board/articles", token, "{\"title\":\"내 앱 글\",\"content\":\"본문\"}");
        assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
        long id = ((Number) JsonPath.read(created.body(), "$.id")).longValue();
        assertThat(appCall("POST", "/api/v1/boards/appmy_board/articles/" + id + "/comments", token,
                "{\"content\":\"내 앱 댓글\"}").statusCode()).isEqualTo(201);

        var articles = appCall("GET", "/api/v1/me/articles", token, null);
        assertThat(articles.statusCode()).as(articles.body()).isEqualTo(200);
        assertThat((Integer) JsonPath.read(articles.body(), "$.total")).isEqualTo(1);
        assertThat((String) JsonPath.read(articles.body(), "$.rows[0].title")).isEqualTo("내 앱 글");
        assertThat((String) JsonPath.read(articles.body(), "$.tabs[0].name")).isEqualTo("앱 내 정보 게시판");

        var comments = appCall("GET", "/api/v1/me/comments", token, null);
        assertThat((String) JsonPath.read(comments.body(), "$.rows[0].text")).isEqualTo("내 앱 댓글");
        assertThat((Integer) JsonPath.read(appCall("GET", "/api/v1/me/scraps", token, null).body(), "$.total")).isZero();

        var points = appCall("GET", "/api/v1/me/points", token, null);
        assertThat(points.statusCode()).as(points.body()).isEqualTo(200);
        assertThat((Integer) JsonPath.read(points.body(), "$.page")).isEqualTo(1);
        assertThat(appCall("GET", "/api/v1/me/points", null, null).statusCode()).isEqualTo(401);
    }
}
