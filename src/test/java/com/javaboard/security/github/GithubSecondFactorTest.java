package com.javaboard.security.github;

import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.security.LoginAttemptLimiter;
import com.javaboard.security.github.GithubAccounts.Account;
import com.javaboard.security.otp.OtpPolicy;
import com.javaboard.support.WebIntegrationTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/**
 * GitHub as an administrator's second sign-in step (2안), with GitHub itself stood in for: linking on the own page,
 * signing in with the linked account only, accounts without GitHub's own two-factor sign-in, one GitHub account per
 * administrator, trips that do not come back as started, setting it up at sign-in and the super administrator's reset.
 * Usernames start with "gh-" (contexts are shared).
 */
class GithubSecondFactorTest extends WebIntegrationTest {

    private static final String PASSWORD = "Github!pass12";

    @MockitoBean
    private GithubAccounts github;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AdminUserRepository adminUserRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private LoginAttemptLimiter limiter;

    @BeforeEach
    void standInForGithub() {
        when(github.available()).thenReturn(true);
        when(github.authorizeUrl(anyString(), anyString(), anyBoolean()))
                .thenAnswer(call -> "https://github.test/login/oauth/authorize?state=" + call.getArgument(1));
    }

    @AfterEach
    void switchOff() {
        jdbcTemplate.update("UPDATE site_settings SET setting_value = 'false' WHERE setting_key = ?", OtpPolicy.ADMIN_REQUIRED_KEY);
        limiter.clear();
    }

    private AdminUser saveAdmin(String username, AdminRole role) {
        var user = userRepository.save(new User(username, passwordEncoder.encode(PASSWORD)));
        return grantAllAdminMenus(adminUserRepository.save(new AdminUser(user, role)));
    }

    /** GitHub answers {@code code} with this account. */
    private void githubKnows(String code, long id, String login, boolean twoFactor) {
        when(github.account(eq(code), anyString())).thenReturn(Optional.of(new Account(id, login, twoFactor)));
    }

    /** Follows the page that moves on to GitHub (not a redirect: CSP form-action would stop it) and comes back with {@code code}; returns the answer to the callback. */
    private HttpResponse<String> viaGithub(HttpClient browser, HttpResponse<String> leaving, String code) throws Exception {
        assertThat(leaving.statusCode()).as(leaving.body()).isEqualTo(200);
        var link = Pattern.compile("id=\"github-continue\" href=\"([^\"]+)\"[^>]* data-follow-link").matcher(leaving.body());
        assertThat(link.find()).as(leaving.body()).isTrue();
        var to = URI.create(link.group(1));
        assertThat(to.getHost()).isEqualTo("github.test");
        var state = to.getQuery().substring("state=".length());
        return get(browser, GithubFlows.CALLBACK + "?code=" + code + "&state=" + state);
    }

    private Long githubId(String username) {
        return userRepository.findByUsername(username).orElseThrow().getGithubId();
    }

    private int failures(String username) {
        return userRepository.findByUsername(username).orElseThrow().getFailedLoginCount();
    }

    @Test
    void anAdministratorLinksGithubAndThenSignsInWithThatAccountOnly() throws Exception {
        saveAdmin("gh-admin", AdminRole.ADMIN);
        var first = browser();
        login(first, "gh-admin", PASSWORD);
        // Neither step yet: both struck through in red in the header.
        assertThat(get(first, "/admin/dashboard").body()).contains("class=\"text-red-600 line-through\">OTP</span>",
                "class=\"text-red-600 line-through\">GitHub</span>");
        assertThat(get(first, "/admin/otp").body()).contains("2단계 인증", "1안 OTP 앱", "2안 GitHub 계정", "GitHub 계정 연결");
        githubKnows("gh-admin-own", 9001, "octo-admin", true);
        assertThat(location(viaGithub(first, submitForm(first, "/admin/otp", "/admin/otp/github", Map.of()), "gh-admin-own")))
                .isEqualTo("/admin/otp");
        assertThat(githubId("gh-admin")).isEqualTo(9001L);
        assertThat(lastAudit("ADMIN_GITHUB_LINK").get("DETAIL").toString()).startsWith("username=gh-admin");
        assertThat(get(first, "/admin/otp").body()).contains("octo-admin", "GitHub 사용 중", "다른 계정으로 바꾸기")
                .doesNotContain("id=\"otp-enable\"");
        // The header shows GitHub in use and OTP struck through in gray (user decision 2026-12-21).
        assertThat(get(first, "/admin/dashboard").body()).contains("title=\"2단계 인증: GitHub 사용 중\">GitHub</a>",
                        "class=\"text-slate-400 line-through\">OTP</span>")
                .doesNotContain(">미설정</span>", "otp-off");

        // The password alone no longer signs in; another GitHub account counts like a wrong code.
        var second = browser();
        assertThat(adminLoginRedirect(second, "gh-admin", PASSWORD)).isEqualTo("/admin/login/otp");
        assertThat(get(second, "/admin/login/otp").body()).contains("GitHub로 확인", "octo-admin");
        githubKnows("gh-someone-else", 9002, "octo-other", true);
        var wrong = viaGithub(second, submitForm(second, "/admin/login/otp", GithubFlows.START, Map.of()), "gh-someone-else");
        assertThat(wrong.statusCode()).isEqualTo(200);
        assertThat(wrong.body()).contains(GithubSecondFactor.OTHER_ACCOUNT);
        assertThat(location(get(second, "/admin/dashboard"))).isEqualTo(ADMIN_LOGIN);

        // A trip that was not started here (or is used twice) signs nobody in.
        assertThat(location(get(second, GithubFlows.CALLBACK + "?code=gh-admin-own&state=forged"))).isEqualTo(ADMIN_LOGIN);
        assertThat(location(get(second, "/admin/dashboard"))).isEqualTo(ADMIN_LOGIN);

        var third = browser();
        assertThat(adminLoginRedirect(third, "gh-admin", PASSWORD)).isEqualTo("/admin/login/otp");
        // The right password alone keeps the failed sign-ins counted; GitHub's answer clears them.
        assertThat(failures("gh-admin")).isEqualTo(1);
        var signedIn = viaGithub(third, submitForm(third, "/admin/login/otp", GithubFlows.START, Map.of()), "gh-admin-own");
        assertThat(location(signedIn)).isEqualTo("/admin/dashboard");
        assertThat(failures("gh-admin")).isZero();
        assertThat(get(third, "/admin/dashboard").statusCode()).isEqualTo(200);
        assertThat(lastAudit("ADMIN_LOGIN_SUCCESS")).containsEntry("DETAIL", "otp=github");
    }

    @Test
    void githubAccountsWithoutTheirOwnTwoFactorSignInOrAlreadyLinkedAreRefused() throws Exception {
        saveAdmin("gh-first", AdminRole.ADMIN);
        saveAdmin("gh-second", AdminRole.ADMIN);
        var first = browser();
        login(first, "gh-first", PASSWORD);
        githubKnows("gh-no-2fa", 9101, "octo-plain", false);
        assertThat(location(viaGithub(first, submitForm(first, "/admin/otp", "/admin/otp/github", Map.of()), "gh-no-2fa")))
                .isEqualTo("/admin/otp?github=no-2fa");
        assertThat(get(first, "/admin/otp?github=no-2fa").body()).contains(GithubSecondFactor.NO_TWO_FACTOR);
        assertThat(githubId("gh-first")).isNull();

        githubKnows("gh-shared", 9102, "octo-shared", true);
        viaGithub(first, submitForm(first, "/admin/otp", "/admin/otp/github", Map.of()), "gh-shared");
        assertThat(githubId("gh-first")).isEqualTo(9102L);
        var second = browser();
        login(second, "gh-second", PASSWORD);
        assertThat(location(viaGithub(second, submitForm(second, "/admin/otp", "/admin/otp/github", Map.of()), "gh-shared")))
                .isEqualTo("/admin/otp?github=taken");
        assertThat(githubId("gh-second")).isNull();
    }

    @Test
    void anAdministratorWithoutASecondStepSetsGithubUpAtSignInWhileItIsRequired() throws Exception {
        saveAdmin("gh-setup", AdminRole.ADMIN);
        jdbcTemplate.update("UPDATE site_settings SET setting_value = 'true' WHERE setting_key = ?", OtpPolicy.ADMIN_REQUIRED_KEY);
        var browser = browser();
        assertThat(adminLoginRedirect(browser, "gh-setup", PASSWORD)).isEqualTo("/admin/login/otp");
        assertThat(location(get(browser, "/admin/login/otp"))).isEqualTo("/admin/login/otp-setup");
        assertThat(get(browser, "/admin/login/otp-setup").body()).contains("GitHub 계정 연결");
        githubKnows("gh-setup-own", 9201, "octo-setup", true);
        var done = viaGithub(browser, submitForm(browser, "/admin/login/otp-setup", GithubFlows.START, Map.of()), "gh-setup-own");
        assertThat(location(done)).isEqualTo("/admin/dashboard");
        assertThat(githubId("gh-setup")).isEqualTo(9201L);
        assertThat(lastAudit("ADMIN_LOGIN_SUCCESS")).containsEntry("DETAIL", "otp=github-setup");
        // While required it cannot be taken off, only switched.
        assertThat(get(browser, "/admin/otp").body()).doesNotContain("id=\"github-unlink\"").contains("OTP로 바꾸기");
    }

    @Test
    void anotherGithubAccountIsLinkedAfterProvingTheLinkedOne() throws Exception {
        saveAdmin("gh-relink", AdminRole.ADMIN);
        var browser = browser();
        login(browser, "gh-relink", PASSWORD);
        githubKnows("gh-relink-old", 9401, "octo-old", true);
        viaGithub(browser, submitForm(browser, "/admin/otp", "/admin/otp/github", Map.of()), "gh-relink-old");
        assertThat(githubId("gh-relink")).isEqualTo(9401L);

        githubKnows("gh-relink-new", 9402, "octo-new", true);
        var proven = viaGithub(browser, submitForm(browser, "/admin/otp", "/admin/otp/github/confirm?then=relink", Map.of()), "gh-relink-old");
        // Straight on to GitHub again, for the other account.
        assertThat(location(viaGithub(browser, proven, "gh-relink-new"))).isEqualTo("/admin/otp");
        assertThat(githubId("gh-relink")).isEqualTo(9402L);
    }

    @Test
    void aSuperAdministratorsResetAlsoUnlinksGithub() throws Exception {
        var lost = saveAdmin("gh-lost", AdminRole.ADMIN);
        saveAdmin("gh-boss", AdminRole.SUPER_ADMIN);
        var owner = browser();
        login(owner, "gh-lost", PASSWORD);
        githubKnows("gh-lost-own", 9301, "octo-lost", true);
        viaGithub(owner, submitForm(owner, "/admin/otp", "/admin/otp/github", Map.of()), "gh-lost-own");
        assertThat(githubId("gh-lost")).isEqualTo(9301L);

        var boss = browser();
        login(boss, "gh-boss", PASSWORD);
        assertThat(get(boss, "/admin/users").body()).contains("github-badge", "2단계 인증 초기화");
        var reset = boss.send(request("/api/admin/users/" + lost.getId() + "/otp")
                .header("X-XSRF-TOKEN", xsrfToken(boss)).DELETE().build(), HttpResponse.BodyHandlers.ofString());
        assertThat(reset.statusCode()).isEqualTo(204);
        assertThat(githubId("gh-lost")).isNull();
        assertThat(userRepository.findByUsername("gh-lost").orElseThrow().getGithubLogin()).isNull();
        login(browser(), "gh-lost", PASSWORD);
    }
}
