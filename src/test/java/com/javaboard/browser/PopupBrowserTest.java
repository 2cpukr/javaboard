package com.javaboard.browser;

import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.domain.member.User;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.service.popup.PopupCounter;
import com.javaboard.support.BrowserTest;
import com.javaboard.support.BrowserTestSupport;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Locator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.support.TransactionTemplate;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Popup notices (site-ui/popup.js) as a visitor meets them: once closed a popup stays closed for the visit, none covers
 * a form, 닫기 stays on the screen, Esc keeps what is checked, and a link in the body is counted.
 */
@BrowserTest
class PopupBrowserTest extends BrowserTestSupport {

    /** A headless browser names itself so and is not counted, like a robot. */
    private static final String PC_BROWSER = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) Chrome/140.0.0.0 Safari/537.36";
    private static final String PASSWORD = "Br0wser!popup";
    private static final String ADMIN = "browser-popup-admin";

    @Autowired
    private UserRepository userRepository;
    @Autowired
    private AdminUserRepository adminUserRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private TransactionTemplate transactionTemplate;
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private PopupCounter popupCounter;

    @BeforeAll
    void seed() {
        transactionTemplate.executeWithoutResult(status -> grantAllAdminMenus(adminUserRepository.save(new AdminUser(
                userRepository.save(new User(ADMIN, passwordEncoder.encode(PASSWORD))), AdminRole.ADMIN))));
    }

    @AfterEach
    void removePopups() {
        popupCounter.flush();
        jdbcTemplate.update("DELETE FROM popup_daily_stats");
        jdbcTemplate.update("DELETE FROM popups");
    }

    /** A popup of every page; {@code values}: what else it is, as JSON members. */
    private void popup(String name, String values) throws Exception {
        var created = sendJson("POST", "/api/admin/popups", ADMIN, PASSWORD, """
                {"name":"%s","width":420,"height":360,"placement":"ALL","hideDays":1,"active":true,%s}""".formatted(name, values));
        assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
    }

    private static String text(String type) {
        return "\"type\":\"" + type + "\",\"contentFormat\":\"TEXT\",\"content\":\"알립니다\"";
    }

    private void open(int width, int height) {
        openPage(new Browser.NewContextOptions().setViewportSize(width, height).setUserAgent(PC_BROWSER));
    }

    private Locator layer() {
        return page.locator("dialog.site-popup");
    }

    @Test
    void aClosedPopupStaysClosedForTheVisitInEveryTab() throws Exception {
        popup("모든 화면 공지", text("LAYER"));
        popup("모든 화면 띠", text("TOP_BAR"));
        open(1280, 800);
        page.navigate("/");
        assertThat(layer()).isVisible();
        layer().locator(".popup-close").click();
        page.locator(".site-popup-top .popup-close").click();
        for (var path : new String[]{"/latest", "/search", "/"}) {
            page.navigate(path);
            assertThat(layer()).isHidden();
            assertThat(page.locator(".site-popup-top")).isHidden();
        }
        var tab = page.context().newPage();
        tab.navigate("http://localhost:" + port + "/latest");
        assertThat(tab.locator("dialog.site-popup")).isHidden();
        tab.close();

        // The visit is over: no page with the popup for an hour.
        page.evaluate("""
                () => Object.keys(localStorage).filter(key => key.startsWith("javaboard.popup.closed."))
                    .forEach(key => localStorage.setItem(key, String(Date.now() - 1)))""");
        page.navigate("/latest");
        assertThat(layer()).isVisible();
        assertThat(page.locator(".site-popup-top")).isVisible();
    }

    @Test
    void aPopupDoesNotCoverAFormButABarStays() throws Exception {
        popup("모든 화면 공지", text("LAYER"));
        popup("모든 화면 띠", text("TOP_BAR"));
        open(1280, 800);
        page.navigate("/login");
        assertThat(page.locator(".site-popup-top")).isVisible();
        assertThat(layer()).isHidden();
        page.keyboard().type("typed-id");
        assertThat(page.locator("#username")).hasValue("typed-id");
        page.navigate("/register");
        assertThat(page.locator(".site-popup-top")).isVisible();
        assertThat(layer()).isHidden();
        page.navigate("/latest");
        assertThat(layer()).isVisible();
    }

    @Test
    void theCloseButtonStaysOnAScreenThatIsTurnedOrMadeSmaller() throws Exception {
        popup("모든 화면 공지", text("LAYER").replace("알립니다", "알립니다 ".repeat(200)));
        open(390, 844);
        page.navigate("/");
        var close = layer().locator(".popup-close");
        for (int[] size : new int[][]{{844, 390}, {390, 844}, {1280, 300}, {1280, 800}}) {
            page.setViewportSize(size[0], size[1]);
            page.waitForCondition(() -> {
                var box = layer().boundingBox();
                return box.x >= 0 && box.y >= 0 && box.x + box.width <= size[0] && box.y + box.height <= size[1];
            });
            var button = close.boundingBox();
            assertThat(button.y + button.height).as(size[0] + "x" + size[1]).isLessThanOrEqualTo(size[1]);
        }
        assertThat(layer().boundingBox().height).as("its own size again").isEqualTo(360);
    }

    @Test
    void escKeepsTheCheckedBoxLikeTheCloseButton() throws Exception {
        popup("모든 화면 공지", text("LAYER"));
        open(1280, 800);
        page.navigate("/");
        layer().locator(".popup-hide").check();
        page.waitForResponse(response -> response.url().endsWith("/hidden"), () -> page.keyboard().press("Escape"));
        assertThat(layer()).isHidden();
        assertThat((Boolean) page.evaluate("""
                () => Object.keys(localStorage).some(key => key.startsWith("javaboard.popup.hidden.")
                    && Number(localStorage.getItem(key)) > Date.now())""")).isTrue();
    }

    @Test
    void aLinkWrittenInTheBodyIsCountedOnceADay() throws Exception {
        popup("링크 공지", """
                "type":"LAYER","contentFormat":"RICH","contentDoc":"%s\"""".formatted("""
                {"type":"doc","content":[{"type":"paragraph","content":[{"type":"text","text":"행사 보기",
                 "marks":[{"type":"link","attrs":{"href":"http://localhost:%d/latest"}}]}]}]}""".formatted(port)
                .replace("\"", "\\\"").replace("\n", " ")));
        open(1280, 800);
        page.waitForResponse(response -> response.url().endsWith("/seen") && response.status() == 204, () -> page.navigate("/"));
        page.waitForRequest(request -> request.url().endsWith("/clicked"),
                () -> layer().locator("a", new Locator.LocatorOptions().setHasText("행사 보기")).evaluate(
                        "link => { link.target = '_blank'; link.click(); link.click(); }"));
        page.waitForCondition(() -> {
            popupCounter.flush();
            return jdbcTemplate.queryForObject("SELECT COALESCE(SUM(clicks), 0) FROM popup_daily_stats", Integer.class) == 1;
        });
        page.navigate("/");
        assertThat(layer()).isHidden(); // Followed on this visit.
    }
}
