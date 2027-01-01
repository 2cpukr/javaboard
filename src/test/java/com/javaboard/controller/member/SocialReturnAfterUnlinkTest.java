package com.javaboard.controller.member;

import com.javaboard.repository.member.UserOAuthAccountRepository;
import com.javaboard.support.FakeSocialServer;
import com.javaboard.support.RecordingMail;
import com.javaboard.support.SocialWebTest;
import com.javaboard.support.WithRecordedMail;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.net.http.HttpResponse;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A member who only signs in with an SNS left it and has a new account there: an administrator puts in the new email
 * and unlinks the old one, and the member gets back into the same account. SNS ids start with "ret-".
 */
@WithRecordedMail
class SocialReturnAfterUnlinkTest extends SocialWebTest {

    private static final String PASSWORD = "Member!pass1";

    @Autowired
    private UserOAuthAccountRepository links;

    private static FakeSocialServer.User naver(String id) {
        return new FakeSocialServer.User(id, id + "@example.com", "돌아온" + id);
    }

    private Long signedUp(String id) throws Exception {
        var browser = browser();
        assertThat(signInWith(browser, "naver", naver(id))).isEqualTo("/register/social");
        assertThat(location(submitForm(browser, "/register/social", "/register/social",
                socialSignUp("돌아온" + id, id + "@example.com")))).isEqualTo("/");
        return links.findByProviderAndProviderUserId("naver", id).orElseThrow().getUser().getId();
    }

    private HttpResponse<String> admin(String method, String path, String json) throws Exception {
        return sendJson(method, "/api/admin/members/" + path, "ret-boss", PASSWORD, json);
    }

    @Test
    void withTheNewEmailTheMemberFindsAPasswordAndLinksTheNewSnsAccount() throws Exception {
        menuAdmin("ret-boss", PASSWORD);
        var id = signedUp("ret-old");
        var username = jdbcTemplate.queryForObject("SELECT username FROM users WHERE id = ?", String.class, id);

        // Somebody who signed up anew with the new SNS account holds its email: that account has to go first.
        signedUp("ret-taken");
        assertThat(admin("PUT", "" + id, "{\"nickname\":\"돌아온회원\",\"email\":\"ret-taken@example.com\"}").statusCode()).isEqualTo(409);

        assertThat(admin("PUT", "" + id, "{\"nickname\":\"돌아온회원\",\"email\":\"ret-new@example.com\"}").statusCode()).isEqualTo(200);
        var account = JsonPath.parse(admin("GET", id + "/account", "").body());
        assertThat(account.read("$.emailVerified", Boolean.class)).as("a changed email is not verified").isFalse();
        assertThat(account.read("$.canResetPassword", Boolean.class)).isFalse();
        account = JsonPath.parse(admin("PUT", id + "/email-verified", "{\"verified\":true}").body());
        assertThat(account.read("$.canResetPassword", Boolean.class)).isTrue();
        assertThat(admin("DELETE", id + "/social/naver", "").statusCode()).isEqualTo(200);

        // Found by the new email: the username, then a first password.
        RecordingMail.clear();
        submitForm(browser(), "/find-id", "/find-id", Map.of("email", "ret-new@example.com"));
        assertThat(RecordingMail.to("ret-new@example.com").getText()).contains(username);
        RecordingMail.clear();
        submitForm(browser(), "/find-password", "/find-password", Map.of("username", username, "email", "ret-new@example.com"));
        var path = RecordingMail.path(RecordingMail.to("ret-new@example.com"));
        assertThat(location(submitForm(browser(), path, "/reset-password", Map.of("token", path.substring(path.indexOf("token=") + 6),
                "password", PASSWORD, "passwordConfirm", PASSWORD)))).isEqualTo("/login?reset");

        // The new SNS account leads to the same member by its email, and the password links it.
        var browser = browser();
        assertThat(signInWith(browser, "naver", naver("ret-new"))).isEqualTo("/login/social/link");
        assertThat(location(submitForm(browser, "/login/social/link", "/login/social/link", Map.of("password", PASSWORD)))).isEqualTo("/");
        assertThat(links.findByProviderAndProviderUserId("naver", "ret-new").orElseThrow().getUser().getId()).isEqualTo(id);
        assertThat(signInWith(browser(), "naver", naver("ret-new"))).as("from then on").isEqualTo("/");
    }
}
