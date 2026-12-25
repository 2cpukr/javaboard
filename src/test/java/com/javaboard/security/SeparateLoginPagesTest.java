package com.javaboard.security;

import com.javaboard.config.SecurityConfig;
import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.support.WebIntegrationTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Map;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Administrators sign in at /admin/login and members at /login; each page refuses the other kind like a wrong
 * password. Usernames start with "split-" (contexts are shared).
 */
class SeparateLoginPagesTest extends WebIntegrationTest {

    private static final String PASSWORD = "Split!pass1";

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AdminUserRepository adminUserRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private LoginAttemptLimiter limiter;

    @AfterEach
    void clearLimits() {
        limiter.clear();
    }

    private User saveMember(String username) {
        return userRepository.save(new User(username, passwordEncoder.encode(PASSWORD)));
    }

    private User saveAdmin(String username) {
        return saveAdmin(username, AdminRole.ADMIN);
    }

    private User saveAdmin(String username, AdminRole role) {
        var user = saveMember(username);
        adminUserRepository.save(new AdminUser(user, role));
        return user;
    }

    private int failedLogins(String username) {
        return userRepository.findByUsername(username).orElseThrow().getFailedLoginCount();
    }

    @Test
    void theAdminLoginPageHasOnlyTheUsernameFormAndItsOwnLook() throws Exception {
        var page = get(browser(), ADMIN_LOGIN);
        assertThat(page.statusCode()).isEqualTo(200);
        assertThat(page.headers().firstValue("Content-Security-Policy")).hasValue(SecurityConfig.CONTENT_SECURITY_POLICY);
        assertThat(page.body()).contains("관리자 로그인", "action=\"/admin/login\"", "name=\"username\"", "name=\"password\"",
                "<meta name=\"robots\" content=\"noindex, nofollow\">", "/admin/common-ui/admin-")
                .doesNotContain("/oauth2/authorization/", "/register", "회원가입", "SNS", "/site-ui/site", "site-header");
        // Its stylesheet loads before anyone signs in; the admin scripts still need a signed-in user.
        var css = Pattern.compile("href=\"(/admin/common-ui/admin-[0-9a-f]{32}\\.css)\"").matcher(page.body());
        assertThat(css.find()).isTrue();
        assertThat(get(browser(), css.group(1)).statusCode()).isEqualTo(200);
        assertThat(get(browser(), "/admin/common-ui/api.js").statusCode()).isNotEqualTo(200);

        // The members' page does not point to the admin one.
        assertThat(get(browser(), MEMBER_LOGIN).body()).doesNotContain("/admin/");
    }

    @Test
    void eachPageRefusesTheOtherKindLikeAWrongPassword() throws Exception {
        // The super administrator is an administrator only; other administrators are members too (below).
        saveAdmin("split-admin", AdminRole.SUPER_ADMIN);
        saveMember("split-member");

        var adminOnMemberPage = browser();
        assertThat(loginRedirect(adminOnMemberPage, "split-admin", PASSWORD)).isEqualTo("/login?error=true");
        assertThat(get(adminOnMemberPage, "/login?error=true").body()).contains("아이디 또는 비밀번호가 올바르지 않습니다.");
        assertThat(location(get(adminOnMemberPage, "/admin/dashboard"))).isEqualTo(ADMIN_LOGIN);
        assertThat(failedLogins("split-admin")).isEqualTo(1);
        assertThat(lastAudit("LOGIN_FAILURE")).containsEntry("PATH", "/login").containsEntry("DETAIL", "BAD_CREDENTIALS");

        var memberOnAdminPage = browser();
        assertThat(adminLoginRedirect(memberOnAdminPage, "split-member", PASSWORD)).isEqualTo("/admin/login?error=true");
        assertThat(get(memberOnAdminPage, "/admin/login?error=true").body()).contains("아이디 또는 비밀번호가 올바르지 않습니다.");
        assertThat(location(get(memberOnAdminPage, "/my/profile"))).isEqualTo(MEMBER_LOGIN + "?next=/my/profile");
        assertThat(failedLogins("split-member")).isEqualTo(1);
        assertThat(lastAudit("LOGIN_FAILURE")).containsEntry("PATH", "/admin/login").containsEntry("DETAIL", "BAD_CREDENTIALS");

        // On their own pages both sign in, each audited with its page.
        login(browser(), "split-admin", PASSWORD);
        assertThat(lastAudit("ADMIN_LOGIN_SUCCESS")).containsEntry("PATH", "/admin/login")
                .containsEntry("USER_ID", userRepository.findByUsername("split-admin").orElseThrow().getId());
        loginMember(browser(), "split-member", PASSWORD);
        assertThat(lastAudit("LOGIN_SUCCESS")).containsEntry("PATH", "/login")
                .containsEntry("USER_ID", userRepository.findByUsername("split-member").orElseThrow().getId());
        assertThat(failedLogins("split-admin")).isZero();

        // An ADMIN account signs in on the members' page as a member: no admin screens on that session.
        saveAdmin("split-dual");
        var dual = browser();
        loginMember(dual, "split-dual", PASSWORD);
        assertThat(lastAudit("LOGIN_SUCCESS")).containsEntry("PATH", "/login")
                .containsEntry("USER_ID", userRepository.findByUsername("split-dual").orElseThrow().getId());
        assertThat(location(get(dual, "/admin/dashboard"))).isEqualTo(ADMIN_LOGIN);
    }

    @Test
    void pagesSendSignedOutBrowsersToTheirOwnLoginPage() throws Exception {
        assertThat(location(get(browser(), "/admin/dashboard"))).isEqualTo(ADMIN_LOGIN);
        assertThat(location(get(browser(), "/admin/members"))).isEqualTo(ADMIN_LOGIN + "?next=/admin/members");
        assertThat(location(get(browser(), "/my/profile"))).isEqualTo(MEMBER_LOGIN + "?next=/my/profile");
    }

    @Test
    void administratorsLogOutBackToTheAdminLoginPage() throws Exception {
        saveAdmin("split-logout");
        var browser = browser();
        login(browser, "split-logout", PASSWORD);
        var dashboard = get(browser, "/admin/dashboard").body();
        assertThat(dashboard).contains("action=\"/admin/logout\"");

        assertThat(location(submitForm(browser, "/admin/dashboard", "/admin/logout", Map.of())))
                .isEqualTo("/admin/login?logout");
        assertThat(get(browser, "/admin/login?logout").body()).contains("로그아웃되었습니다.");
        assertThat(location(get(browser, "/admin/dashboard"))).isEqualTo(ADMIN_LOGIN);
    }
}
