package com.javaboard.security.restriction;

import com.javaboard.service.restriction.SiteRestrictions;
import com.javaboard.support.AppSocialWebTest;
import com.javaboard.support.FakeSocialServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** While signing up is closed an SNS account nobody has here gets no account, on the site or in the app; one a member has signs in. */
class SocialSignupClosedTest extends AppSocialWebTest {

    @AfterEach
    void open() {
        siteSettings().restore();
    }

    @Test
    void aNewSnsAccountIsRefusedAndAMembersSignsIn() throws Exception {
        var known = new FakeSocialServer.User("990001", "rstsns.known@example.com", "제한SNS회원");
        signedUp("kakao", known);
        var waitingUser = new FakeSocialServer.User("990002", "rstsns.wait@example.com", "제한SNS대기");
        var pkce = Pkce.create();
        var ticket = ticket("kakao", waitingUser, pkce);
        var waitingBrowser = browser();
        assertThat(signInWith(waitingBrowser, "kakao", waitingUser)).isEqualTo("/register/social");
        siteSettings().set(SiteRestrictions.SIGNUP_CLOSED_KEY, true);

        // On the site: before and after the form was opened.
        assertThat(signInWith(browser(), "kakao", new FakeSocialServer.User("990003", "rstsns.new@example.com", "제한SNS새")))
                .isEqualTo("/register");
        assertThat(location(get(waitingBrowser, "/register/social"))).isEqualTo("/register");
        assertThat(location(submitForm(waitingBrowser, "/login", "/register/social",
                socialSignUp("제한SNS대기", "rstsns.wait@example.com")))).isEqualTo("/register");

        // In the app, with a ticket given before.
        assertThat(waiting(ticket, pkce.verifier()).statusCode()).isEqualTo(403);
        var refused = signUp(ticket, pkce.verifier(), "제한SNS대기", "rstsns.wait@example.com");
        assertThat(refused.statusCode()).as(refused.body()).isEqualTo(403);
        assertThat(refused.body()).contains("SIGNUP_CLOSED", SiteRestrictions.SIGNUP_CLOSED);
        assertThat(links("990002") + links("990003")).isZero();

        assertThat(signInWith(browser(), "kakao", known)).isEqualTo("/");
    }

    @Test
    void whileMembersMayNotSignInAnSnsAccountDoesNotEither() throws Exception {
        siteSettings().set(SiteRestrictions.SIGN_IN_CLOSED_KEY, true);
        assertThat(location(get(browser(), "/oauth2/authorization/kakao"))).isEqualTo("/login");
        assertThat(location(get(browser(), "/app/social/kakao?challenge=" + Pkce.create().challenge()))).isEqualTo("/login");
        assertThat(page()).doesNotContain("/oauth2/authorization/");
    }

    private String page() throws Exception {
        return get(browser(), "/login").body();
    }
}
