package com.javaboard.browser;

import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.security.github.GithubAccounts;
import com.javaboard.support.BrowserTest;
import com.javaboard.support.BrowserTestSupport;
import com.microsoft.playwright.Browser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.mockito.Mockito.when;

/**
 * The 2단계 인증 page and the sign-in step with GitHub offered (2안; GitHub itself is not visited): the GitHub section
 * before and after linking, and the "GitHub로 확인" step, without script or CSP errors.
 */
@BrowserTest
class GithubSecondFactorBrowserTest extends BrowserTestSupport {

    private static final String ADMIN = "browser-github";
    private static final String PASSWORD = "Github!pass12";

    @MockitoBean
    private GithubAccounts github;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AdminUserRepository adminUserRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @BeforeEach
    void offerGithub() {
        when(github.available()).thenReturn(true);
        if (userRepository.findByUsername(ADMIN).isEmpty()) {
            grantAllAdminMenus(adminUserRepository.save(new AdminUser(
                    userRepository.save(new User(ADMIN, passwordEncoder.encode(PASSWORD))), AdminRole.ADMIN)));
        }
        jdbcTemplate.update("UPDATE users SET github_id = NULL, github_login = NULL WHERE username = ?", ADMIN);
        openPage(new Browser.NewContextOptions());
    }

    private void signIn() {
        page.navigate("/admin/login");
        page.locator("#username").fill(ADMIN);
        page.locator("#password").fill(PASSWORD);
        page.locator("button[type=submit]").click();
    }

    @Test
    void theOwnPageOffersGithubAndShowsTheLinkedAccount() {
        signIn();
        page.waitForURL("**/admin/dashboard");
        page.navigate("/admin/otp");
        assertThat(page.locator("main h1")).hasText("2단계 인증");
        assertThat(page.locator("#otp-state")).hasText("사용 안 함");
        assertThat(page.locator("#github-link .github-button")).hasText("GitHub 계정 연결");
        screenshot("admin-2fa-choose");

        jdbcTemplate.update("UPDATE users SET github_id = 4242, github_login = 'octo-admin' WHERE username = ?", ADMIN);
        page.navigate("/admin/otp");
        assertThat(page.locator("#otp-state")).hasText("GitHub 사용 중");
        assertThat(page.locator("#github-account .github-login")).hasText("octo-admin");
        assertThat(page.locator("#github-relink button")).isVisible();
        assertThat(page.locator("#github-unlink button")).isVisible();
        assertThat(page.locator("#otp-switch button")).hasText("OTP로 바꾸기");
        assertThat(page.locator("#otp-enable")).hasCount(0);
        screenshot("admin-2fa-github");
    }

    @Test
    void aLinkedAdministratorIsAskedToConfirmWithGithubAtSignIn() {
        jdbcTemplate.update("UPDATE users SET github_id = 4243, github_login = 'octo-admin' WHERE username = ?", ADMIN);
        signIn();
        page.waitForURL("**/admin/login/otp");
        assertThat(page.locator(".github-button")).hasText("GitHub로 확인");
        assertThat(page.locator("main")).containsText("octo-admin");
        screenshot("admin-login-github");
    }
}
