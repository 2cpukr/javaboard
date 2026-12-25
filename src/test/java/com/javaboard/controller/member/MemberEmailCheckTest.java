package com.javaboard.controller.member;

import com.javaboard.service.member.MemberEmailCheck;
import com.javaboard.support.AppSocialWebTest;
import com.javaboard.support.FakeDns;
import com.javaboard.support.FakeSocialServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * An email whose domain takes no mail is refused next to its field where a member types it: sign-up, SNS sign-up and
 * the member's own page, web and app. What the DNS cannot tell is let through, and an email already saved is not asked about.
 */
class MemberEmailCheckTest extends AppSocialWebTest {

    private static final String PASSWORD = "MailCheck!pass1";
    private static final String SOCIAL = "/register/social";
    private static final FakeDns DNS = new FakeDns();

    @DynamicPropertySource
    static void dns(DynamicPropertyRegistry registry) {
        registry.add("javaboard.email-domain-check.enabled", () -> "true");
        registry.add("javaboard.email-domain-check.server", DNS::url);
        registry.add("javaboard.email-domain-check.timeout-ms", () -> "300");
    }

    @AfterAll
    static void close() {
        DNS.close();
    }

    @BeforeEach
    void forget() {
        DNS.asked().clear();
    }

    private HttpResponse<String> register(String username, String email) throws Exception {
        return submitForm(browser(), "/register", "/register", signUpFields(username, PASSWORD, username + "-n", email));
    }

    private HttpResponse<String> appRegister(String username, String email) throws Exception {
        return appSignUp(username, PASSWORD, username + "-n", email);
    }

    private int members(String email) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM user_profiles WHERE email = ?", Integer.class, email);
    }

    @Test
    void signUpRefusesADomainWithoutMail() throws Exception {
        for (var email : new String[]{"kim@missing.test", "kim@nomail.test", "kim@missing"}) {
            var refused = register("mailcheck-web", email);
            assertThat(refused.statusCode()).as(email).isEqualTo(200);
            assertThat(refused.body()).as(email).contains(MemberEmailCheck.NO_MAIL, "id=\"email-error\"");
            assertThat(members(email)).isZero();
        }
        assertThat(location(register("mailcheck-web", "kim@mx.test"))).isEqualTo("/login?registered");
    }

    @Test
    void whatTheDnsCannotTellIsLetThrough() throws Exception {
        assertThat(location(register("mailcheck-broken", "kim@broken.test"))).isEqualTo("/login?registered");
        assertThat(location(register("mailcheck-silent", "kim@silent.test"))).isEqualTo("/login?registered");
    }

    @Test
    void theAppIsRefusedTheSameWay() throws Exception {
        var refused = appRegister("mailcheck-app", "app@missing.test");
        assertThat(refused.statusCode()).as(refused.body()).isEqualTo(400);
        assertThat(refused.body()).contains(MemberEmailCheck.NO_MAIL, "\"email\"");
        assertThat(appRegister("mailcheck-app", "app@mx.test").statusCode()).isEqualTo(201);

        var token = appToken("mailcheck-app", PASSWORD);
        var change = "{\"nickname\":\"mailcheck-app-n\",\"email\":\"%s\",\"currentPassword\":\"" + PASSWORD + "\"}";
        var changed = appCall("PUT", "/api/v1/me/profile", token, change.formatted("app@missing.test"));
        assertThat(changed.statusCode()).as(changed.body()).isEqualTo(400);
        assertThat(changed.body()).contains(MemberEmailCheck.NO_MAIL);
        assertThat(appCall("PUT", "/api/v1/me/profile", token, change.formatted("app2@mx.test")).statusCode()).isEqualTo(200);
    }

    @Test
    void aNewEmailOnTheOwnPageIsCheckedAndTheOldOneIsNot() throws Exception {
        assertThat(location(register("mailcheck-own", "own@mx.test"))).isEqualTo("/login?registered");
        jdbcTemplate.update("UPDATE user_profiles SET email = 'own@missing.test' WHERE email = 'own@mx.test'");
        var member = browser();
        loginMember(member, "mailcheck-own", PASSWORD);
        confirmIdentity(member, PASSWORD);
        DNS.asked().clear();
        assertThat(location(changeEmail(member, "own@missing.test"))).isEqualTo("/my/profile?saved");
        assertThat(DNS.asked()).as("the kept email").isEmpty();

        assertThat(changeEmail(member, "own@nothing.test").body()).contains(MemberEmailCheck.NO_MAIL, "id=\"email-error\"");
        assertThat(members("own@nothing.test")).isZero();
        assertThat(location(changeEmail(member, "own@address.test"))).isEqualTo("/my/profile?saved");
    }

    private HttpResponse<String> changeEmail(HttpClient member, String email) throws Exception {
        return submitForm(member, "/my/profile", "/my/email", Map.of("edit", "email", "email", email));
    }

    @Test
    void snsSignUpChecksATypedEmailButNotOneTheProviderChecked() throws Exception {
        var typed = browser();
        assertThat(signInWith(typed, "google", new FakeSocialServer.User("mailcheck-g1", "sns@mx.test", "메일확인1"))).isEqualTo(SOCIAL);
        assertThat(submitForm(typed, SOCIAL, SOCIAL, socialSignUp("메일확인1", "typed@missing.test")).body())
                .contains(MemberEmailCheck.NO_MAIL, "id=\"email-error\"");
        assertThat(members("typed@missing.test")).isZero();

        var vouched = browser();
        assertThat(signInWith(vouched, "google", new FakeSocialServer.User("mailcheck-g2", "sns2@missing.test", "메일확인2"))).isEqualTo(SOCIAL);
        DNS.asked().clear();
        assertThat(location(submitForm(vouched, SOCIAL, SOCIAL, socialSignUp("메일확인2", "sns2@missing.test")))).isEqualTo("/");
        assertThat(DNS.asked()).isEmpty();
    }

    @Test
    void theAppsSnsSignUpChecksTheTypedEmailTooAndKeepsItsTicket() throws Exception {
        var pkce = Pkce.create();
        var ticket = ticket("google", new FakeSocialServer.User("mailcheck-g3", "sns3@missing.test", "메일확인3"), pkce);
        var refused = signUp(ticket, pkce.verifier(), "메일확인3", "typed3@missing.test");
        assertThat(refused.statusCode()).as(refused.body()).isEqualTo(400);
        assertThat(refused.body()).contains(MemberEmailCheck.NO_MAIL, "\"email\"");
        assertThat(signUp(ticket, pkce.verifier(), "메일확인3", "sns3@missing.test").statusCode())
                .as("the one the provider checked").isEqualTo(201);
    }
}
