package com.javaboard.browser;

import com.javaboard.domain.member.User;
import com.javaboard.domain.member.UserProfile;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.service.attendance.AttendanceSettings;
import com.javaboard.service.minigame.snail.SnailSettings;
import com.javaboard.support.BrowserTest;
import com.javaboard.support.BrowserTestSupport;
import com.microsoft.playwright.Browser;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Map;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

/**
 * Site features in headless Chromium: a popup notice opens as a new window on a desktop and as a layer on a phone,
 * a member checks in on the attendance page, a member bets on the snail race and watches it run, and an administrator whose session ended sees the refusal in the dialog
 * instead of a silent failure (today the CSRF check answers first: 403 "요청에 대한 접근이 거부되었습니다.", not a
 * sign-in prompt — left for a decision). Usernames start with "browser-site-".
 */
@BrowserTest
class SiteFeaturesBrowserTest extends BrowserTestSupport {

    private static final String PASSWORD = "Br0wser!site";
    private static final String ADMIN = "browser-site-admin";

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AdminUserRepository adminUserRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeAll
    void seed() {
        transactionTemplate.executeWithoutResult(status -> {
            var member = userRepository.save(new User("browser-site-member", passwordEncoder.encode(PASSWORD)));
            entityManager.persist(new UserProfile(member, "출석회원"));
        });
        grantAllAdminMenus(adminUserRepository.save(new AdminUser(
                userRepository.save(new User(ADMIN, passwordEncoder.encode(PASSWORD))), AdminRole.ADMIN)));
    }

    @AfterEach
    void removePopups() {
        jdbcTemplate.update("DELETE FROM popup_daily_stats");
        jdbcTemplate.update("DELETE FROM popups");
    }

    private void set(Map<String, String> values) {
        values.forEach((key, value) -> org.assertj.core.api.Assertions.assertThat(jdbcTemplate.update(
                "UPDATE site_settings SET setting_value = ? WHERE setting_key = ?", value, key)).as(key).isEqualTo(1));
    }

    private void open(boolean phone) {
        if (context != null) {
            context.close();
        }
        openPage(phone
                ? new Browser.NewContextOptions().setViewportSize(360, 740).setIsMobile(true).setHasTouch(true)
                : new Browser.NewContextOptions().setViewportSize(1280, 800));
    }

    private void signIn(String loginPath, String username, String landing) {
        page.navigate(loginPath);
        page.locator("#username").fill(username);
        page.locator("#password").fill(PASSWORD);
        page.locator("main button[type=submit]").first().click();
        page.waitForURL("**" + landing);
    }

    private void windowPopup() throws Exception {
        var created = sendJson("POST", "/api/admin/popups", ADMIN, PASSWORD, """
                {"name":"새 창 공지","type":"WINDOW","width":420,"height":360,"contentFormat":"TEXT",
                 "content":"새 창으로 여는 공지","hideDays":1,"sortOrder":0,"active":true}""");
        org.assertj.core.api.Assertions.assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
    }

    @Test
    void aWindowPopupOpensANewWindowOnADesktopAndALayerOnAPhone() throws Exception {
        windowPopup();
        open(false);
        var window = page.waitForPopup(() -> page.navigate("/"));
        window.waitForLoadState();
        assertThat(window.locator("body")).containsText("새 창으로 여는 공지");
        window.close();

        open(true);
        page.navigate("/");
        var layer = page.locator("dialog[open]");
        assertThat(layer).containsText("새 창으로 여는 공지");
        expectNoSidewaysScroll("popup-layer-mobile");
        screenshot("popup-layer-mobile");
        layer.locator("button", new com.microsoft.playwright.Locator.LocatorOptions().setHasText("닫기")).first().click();
        assertThat(page.locator("dialog[open]")).hasCount(0);
    }

    @Test
    void aTopBarPushesThePageDownUntilItIsClosedForTheDay() throws Exception {
        var created = sendJson("POST", "/api/admin/popups", ADMIN, PASSWORD, """
                {"name":"맨 위 띠","type":"TOP_BAR","width":420,"height":360,"contentFormat":"TEXT",
                 "content":"맨 위 띠 공지","hideDays":1,"sortOrder":0,"active":true}""");
        org.assertj.core.api.Assertions.assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
        open(false);
        page.navigate("/");
        var bar = page.locator(".site-popup-top");
        assertThat(bar).isVisible();
        assertThat(bar).containsText("맨 위 띠 공지");
        // The bar is the first thing on the page, above the header.
        org.assertj.core.api.Assertions.assertThat(page.evaluate("document.body.firstElementChild.classList.contains('site-popup-top')"))
                .isEqualTo(true);
        screenshot("popup-top-bar");
        bar.locator(".popup-hide").check();
        bar.locator(".popup-close").click();
        assertThat(page.locator(".site-popup-top")).hasCount(0);
        page.navigate("/");
        assertThat(page.locator(".site-popup-top")).isHidden();
    }

    @Test
    void aMemberBetsOnTheSnailRaceAndWatchesItRun() {
        set(Map.of("point.enabled", "true", SnailSettings.ENABLED_KEY, "true"));
        jdbcTemplate.update("UPDATE users SET points = 5000 WHERE username = 'browser-site-member'");
        try {
            open(true);
            signIn("/login", "browser-site-member", ":" + port + "/");
            page.locator("#games-link").click();
            page.locator(".game-row a").first().click();
            page.locator(".snail-pick").nth(2).click();
            page.locator("#bet").fill("300");
            page.locator(".snail-form button[type=submit]").click();
            page.waitForURL("**/games/snail");
            // The result shows once every snail has reached the line (a few seconds of running).
            var result = page.locator("#snail-result");
            assertThat(result).isHidden();
            page.waitForTimeout(1500);
            screenshot("snail-running");
            assertThat(result).isVisible(new com.microsoft.playwright.assertions.LocatorAssertions.IsVisibleOptions().setTimeout(15_000));
            assertThat(result).containsText("3번 달팽이가");
            assertThat(page.locator(".snail-place").first()).isVisible();
            expectNoSidewaysScroll("snail-mobile");
            screenshot("snail-mobile");
            open(false);
            signIn("/login", "browser-site-member", ":" + port + "/");
            page.navigate("/games/snail");
            screenshot("snail-desktop");
        } finally {
            set(Map.of(SnailSettings.ENABLED_KEY, "false"));
        }
    }

    @Test
    void aMemberChecksInOnTheAttendancePage() {
        set(Map.of("point.enabled", "true", AttendanceSettings.ENABLED_KEY, "true",
                AttendanceSettings.MIN_POINTS_KEY, "3", AttendanceSettings.MAX_POINTS_KEY, "3",
                AttendanceSettings.GREETING_LENGTH_KEY, "20"));
        open(true);
        signIn("/login", "browser-site-member", ":" + port + "/");
        page.navigate("/attendance");
        assertThat(page.locator(".attendance-calendar")).isVisible();
        page.locator("#greeting").fill("좋은 아침");
        page.locator(".attendance-form button[type=submit]").click();
        assertThat(page.locator(".attendance-result")).isVisible();
        assertThat(page.locator("section[aria-labelledby=attendance-greetings]")).containsText("좋은 아침");
        assertThat(page.locator("[aria-labelledby=attendance-ranking]")).containsText("출석회원");
        expectNoSidewaysScroll("attendance-mobile");
        screenshot("attendance-mobile");
    }

    @Test
    void anAdministratorWhoseSessionEndedSeesTheRefusalInTheDialog() {
        open(false);
        signIn("/admin/login", ADMIN, "/admin/dashboard");
        page.navigate("/admin/member-groups");
        page.locator("#open-create").click();
        var dialog = page.locator("#group-dialog");
        dialog.locator("input[name=code]").fill("SESSION_END");
        dialog.locator("input[name=name]").fill("세션 종료");
        context.clearCookies();
        expectStatus(403);
        page.locator("#group-submit").click();
        assertThat(page.locator("#group-errors")).isVisible();
        assertThat(page.locator("#group-errors")).containsText("요청에 대한 접근이 거부되었습니다.");
        assertThat(dialog).isVisible();
        screenshot("admin-session-ended");
    }
}
