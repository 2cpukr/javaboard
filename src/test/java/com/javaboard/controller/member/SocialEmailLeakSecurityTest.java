package com.javaboard.controller.member;

import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.support.FakeSocialServer;
import com.javaboard.support.SocialWebTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Security: an SNS account may carry an address its owner never proved (Naver says nothing about one that is not
 * naver.com), so signing in with it tells nothing about the member who has that address. Usernames start with "snsleak-".
 */
class SocialEmailLeakSecurityTest extends SocialWebTest {

    private static final String LINK = "/login/social/link";
    private static final String PASSWORD = "Member!pass1";

    @Autowired
    private UserRepository users;

    @Autowired
    private AdminUserRepository admins;

    private void register(String username) throws Exception {
        var registered = appCall("POST", "/api/v1/auth/register", null, """
                {"username":"%s","password":"%s","passwordConfirm":"%s","nickname":"%s","email":"%s@example.com",
                 "agreeTerms":true,"agreeCollection":true,"over14":true}""".formatted(username, PASSWORD, PASSWORD,
                username.replace("snsleak-", "누출"), username));
        assertThat(registered.statusCode()).as(registered.body()).isEqualTo(201);
    }

    @Test
    void anUnverifiedSnsEmailDoesNotShowTheUsernameOfItsMember() throws Exception {
        register("snsleak-victim");
        var browser = browser();
        assertThat(signInWith(browser, "naver", new FakeSocialServer.User("snsleak-n1", "snsleak-victim@example.com", "공격자")))
                .isEqualTo(LINK);
        assertThat(get(browser, LINK).body()).contains("이미 가입된 계정이 있습니다", "연동하고 로그인")
                .doesNotContain("link-username", "sns***");

        // The member still links it with their password.
        assertThat(location(submitForm(browser, LINK, LINK, Map.of("password", PASSWORD)))).isEqualTo("/");
    }

    @Test
    void anUnverifiedSnsEmailDoesNotTellThatItsAccountIsAnAdministrator() throws Exception {
        register("snsleak-boss");
        admins.save(new AdminUser(users.findByUsername("snsleak-boss").orElseThrow(), AdminRole.SUPER_ADMIN));
        var browser = browser();
        signInWith(browser, "naver", new FakeSocialServer.User("snsleak-n2", "snsleak-boss@example.com", "공격자"));
        assertThat(get(browser, LINK).body()).doesNotContain("관리자 계정");
        assertThat(submitForm(browser, LINK, LINK, Map.of("password", "Wrong!pass9")).body())
                .contains("비밀번호가 올바르지 않습니다.").doesNotContain("관리자 계정");
        submitForm(browser, LINK, LINK, Map.of("password", PASSWORD));
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM user_oauth_accounts WHERE provider_user_id = 'snsleak-n2'",
                Integer.class)).as("an administrator is not linked, even with the password").isZero();
    }
}
