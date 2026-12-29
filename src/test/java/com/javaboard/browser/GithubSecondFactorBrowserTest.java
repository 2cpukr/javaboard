package com.javaboard.browser;

import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.security.github.GithubAccounts;
import com.javaboard.security.otp.OtpSecretCipher;
import com.javaboard.support.BrowserTest;
import com.javaboard.support.BrowserTestSupport;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.assertions.LocatorAssertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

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

    @MockitoSpyBean
    private OtpSecretCipher otpKey;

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
    void withoutTheServerSettingTheHeaderStillShowsGithubAndOpensTheGuide() {
        when(github.available()).thenReturn(false);
        signIn();
        page.waitForURL("**/admin/dashboard");
        page.locator("header .github-link").click();
        page.waitForURL("**/admin/otp#github-account");
        assertThat(page.locator("#github-account .github-unavailable")).containsText("최고 관리자에게");
        assertThat(page.locator("#github-setup")).hasCount(0);
        screenshot("admin-2fa-github-not-set-admin");

        jdbcTemplate.update("UPDATE admin_users SET admin_role = 'SUPER_ADMIN' WHERE user_id = (SELECT id FROM users WHERE username = ?)", ADMIN);
        try {
            page.context().clearCookies();
            signIn();
            page.waitForURL("**/admin/dashboard");
            page.navigate("/admin/otp#github-account");
            assertThat(page.locator("#github-setup .github-new-app")).isVisible();
            assertThat(page.locator("#github-setup .github-callback")).containsText("/admin/login/github/callback");
            screenshot("admin-2fa-github-not-set");
            page.setViewportSize(360, 740);
            page.navigate("/admin/otp#github-account");
            // On a phone the header keeps both links and the sign-out button within the screen.
            assertThat(page.locator("header form.logout button")).isInViewport(
                    new LocatorAssertions.IsInViewportOptions().setRatio(1));
        } finally {
            jdbcTemplate.update("UPDATE admin_users SET admin_role = 'ADMIN' WHERE user_id = (SELECT id FROM users WHERE username = ?)", ADMIN);
        }
    }

    @Test
    void withoutTheServerKeyTheOtpBoxSaysHowToSetItUp() {
        when(otpKey.available()).thenReturn(false);
        signIn();
        page.waitForURL("**/admin/dashboard");
        page.locator("header a[href$='#otp-app']").click();
        page.waitForURL("**/admin/otp#otp-app");
        assertThat(page.locator("#otp-app .otp-unavailable")).containsText("최고 관리자에게");
        assertThat(page.locator("#otp-setup")).hasCount(0);
        assertThat(page.locator("#otp-enable")).hasCount(0);
        screenshot("admin-otp-no-key-admin");

        jdbcTemplate.update("UPDATE admin_users SET admin_role = 'SUPER_ADMIN' WHERE user_id = (SELECT id FROM users WHERE username = ?)", ADMIN);
        try {
            page.context().clearCookies();
            signIn();
            page.waitForURL("**/admin/dashboard");
            page.navigate("/admin/otp#otp-app");
            assertThat(page.locator("#otp-setup")).containsText("JAVABOARD_OTP_ENCRYPTION_KEY=");
            screenshot("admin-otp-no-key");
            when(otpKey.available()).thenReturn(true);
            page.reload();
            assertThat(page.locator("#otp-setup")).hasCount(0);
            assertThat(page.locator("#otp-app .otp-steps img")).isVisible();
            screenshot("admin-otp-steps");
            page.setViewportSize(360, 740);
            screenshot("admin-otp-steps-phone");
        } finally {
            jdbcTemplate.update("UPDATE admin_users SET admin_role = 'ADMIN' WHERE user_id = (SELECT id FROM users WHERE username = ?)", ADMIN);
        }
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
