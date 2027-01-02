package com.javaboard.browser;

import com.javaboard.domain.member.User;
import com.javaboard.domain.member.UserProfile;
import com.javaboard.domain.ranking.MemberRanking;
import com.javaboard.domain.ranking.MemberRankingPeriod;
import com.javaboard.domain.ranking.RankingCategory;
import com.javaboard.domain.ranking.RankingPeriod;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.service.attendance.AttendanceGames;
import com.javaboard.service.attendance.AttendanceSettings;
import com.javaboard.service.minigame.snail.SnailSettings;
import com.javaboard.service.minigame.sutda.SutdaSettings;
import com.javaboard.support.BrowserTest;
import com.javaboard.support.BrowserTestSupport;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.Page;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * Site features in headless Chromium: a popup notice is counted once a day in each browser,
 * a banner is counted and an AdSense unit filled only once it takes up room on the screen, a member checks in on the attendance page, a member bets on the snail race and watches it run, or plays a round of 섯다, and an administrator whose session ended sees the refusal in the dialog
 * instead of a silent failure: 403 without the session's cookie, 401 with it, and signed in again in another tab it saves what was typed.
 * Usernames start with "browser-site-".
 */
@BrowserTest
class SiteFeaturesBrowserTest extends BrowserTestSupport {
    /** A headless browser names itself so and is not counted, like a robot. */
    private static final String PC_BROWSER = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) Chrome/140.0.0.0 Safari/537.36";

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
            entityManager.persist(new UserProfile(userRepository.save(
                    new User("browser-site-picker", passwordEncoder.encode(PASSWORD))), "덕담회원"));
        });
        grantAllAdminMenus(adminUserRepository.save(new AdminUser(
                userRepository.save(new User(ADMIN, passwordEncoder.encode(PASSWORD))), AdminRole.ADMIN)));
    }

    @Autowired
    private com.javaboard.service.popup.PopupCounter popupCounter;
    @Autowired
    private com.javaboard.service.banner.BannerCounter bannerCounter;

    @AfterEach
    void removePopups() {
        jdbcTemplate.update("DELETE FROM popup_daily_stats");
        jdbcTemplate.update("DELETE FROM popups");
    }

    private void set(Map<String, String> values) {
        values.forEach(siteSettings()::set);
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

    /** Seen, clicked and hidden count once a day per browser, two browsers behind one address each for themselves. */
    @Test
    void aPopupCountsOnceADayInEachBrowser() throws Exception {
        var created = sendJson("POST", "/api/admin/popups", ADMIN, PASSWORD, """
                {"name":"세는 팝업","type":"LAYER","width":420,"height":360,"contentFormat":"TEXT","content":"하루 한 번 세는 공지",
                 "linkUrl":"http://localhost:%d/latest","hideDays":1,"active":true}""".formatted(port));
        org.assertj.core.api.Assertions.assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
        for (int browser = 0; browser < 2; browser++) {
            openPage(new Browser.NewContextOptions().setUserAgent(PC_BROWSER));
            var layer = page.locator("dialog.site-popup");
            for (int visit = 0; visit < 2; visit++) {
                if (visit == 0) {
                    page.waitForResponse(response -> response.url().endsWith("/seen") && response.status() == 204,
                            () -> page.navigate("/"));
                } else {
                    page.navigate("/");
                }
                layer.locator(".popup-body").click();
                page.waitForURL("**/latest");
                // Later the same day: a followed popup stays away for the rest of the visit.
                page.evaluate("Object.keys(localStorage).filter(key => key.startsWith('javaboard.popup.closed.')).forEach(key => localStorage.removeItem(key))");
            }
            page.navigate("/");
            layer.locator(".popup-hide").check();
            // Answered before the browser is closed, so the report is not lost.
            page.waitForResponse(response -> response.url().endsWith("/hidden"), () -> layer.locator(".popup-close").click());
        }
        popupCounter.flush();
        org.assertj.core.api.Assertions.assertThat(jdbcTemplate.queryForMap(
                "SELECT SUM(impressions) AS seen, SUM(clicks) AS clicked, SUM(hides) AS hidden FROM popup_daily_stats").values())
                .extracting(count -> ((Number) count).intValue()).containsExactly(2, 2, 2);
    }

    @Test
    void aTopBarPushesThePageDownUntilItIsClosedForTheDay() throws Exception {
        var created = sendJson("POST", "/api/admin/popups", ADMIN, PASSWORD, """
                {"name":"맨 위 띠","type":"TOP_BAR","width":420,"height":360,"contentFormat":"TEXT",
                 "content":"맨 위 띠 공지","hideDays":1,"active":true}""");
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

    /**
     * The points on the profile card: only the number, in ordinary text like the username, at the right end of the first
     * name line (beside the level). It opens the history. A phone has them beside the member on 마이페이지.
     */
    @Test
    void theCardShowsThePointsAsANumberAtTheRightEndOfItsFirstLine() {
        set(Map.of("point.enabled", "true"));
        open(false);
        signIn("/login", "browser-site-member", ":" + port + "/"); // May earn the points of a day's first one.
        jdbcTemplate.update("UPDATE users SET points = 1234567 WHERE username = 'browser-site-member'");
        page.reload();
        openProfileCard(page);
        var link = page.locator("#profile-card .point-link");
        var username = page.locator("#profile-card .profile-username");
        assertThat(link).hasText("1,234,567");
        assertThat(link).hasAccessibleName("포인트 1,234,567점");
        screenshot("card-points");
        for (var look : List.of("color", "fontSize", "fontWeight")) {
            assertThat(style(link.locator(".point-balance"), look)).as(look).isEqualTo(style(username, look));
        }
        var number = link.locator(".point-balance").boundingBox();
        var level = page.locator("#profile-card .level-mark").boundingBox();
        var line = username.boundingBox();
        assertThat(number.x + number.width).as("right end").isCloseTo(line.x + line.width, within(0.5));
        assertThat(number.y + number.height).as("on the level's line").isCloseTo(level.y + level.height, within(1.5));
        link.click();
        page.waitForURL("**/my/points");

        open(true);
        signIn("/login", "browser-site-member", ":" + port + "/");
        page.navigate("/my");
        assertThat(page.locator(".my-who-points")).containsText("1,234,567");
        expectNoSidewaysScroll("my points on a phone");
        screenshot("my-points-mobile");
        page.locator(".my-who-points").click();
        page.waitForURL("**/my/points");
    }

    @Test
    void aMemberPlaysARoundOfSutda() {
        set(Map.of("point.enabled", "true", SutdaSettings.ENABLED_KEY, "true"));
        jdbcTemplate.update("UPDATE users SET points = 5000 WHERE username = 'browser-site-member'");
        try {
            open(true);
            signIn("/login", "browser-site-member", ":" + port + "/");
            openPhoneMenu();
            page.locator("#quick-icons [data-game=sutda]").click();
            assertThat(rules()).isHidden();
            page.locator("[aria-controls=sutda-rules]").click();
            assertThat(rules()).isVisible();
            assertThat(style(rules(), "backgroundColor")).as("a box over the table").isNotEqualTo("rgba(0, 0, 0, 0)");
            screenshot("sutda-rules-mobile");
            page.keyboard().press("Escape");
            assertThat(rules()).isHidden();

            page.locator("#bet").fill("300");
            page.locator(".sutda-form button[type=submit]").click();
            assertThat(page.locator(".sutda-go")).hasText("가기 (300점 더)");
            assertThat(page.locator(".sutda-mine [role=img]")).hasCount(2);
            assertThat(page.locator(".sutda-computers [role=img]")).hasCount(0);
            assertThat((Boolean) page.evaluate("""
                    () => fetch(document.querySelector(".sutda-card use").getAttribute("href").split("#")[0])
                        .then(answer => answer.text()).then(drawn => [...document.querySelectorAll(".sutda-card use")]
                            .every(use => drawn.includes(`id="${use.getAttribute("href").split("#")[1]}"`)))"""))
                    .as("every card has its picture").isTrue();
            page.waitForTimeout(2200);
            expectNoSidewaysScroll("sutda-choice-mobile");
            screenshot("sutda-choice-mobile");
            // Pressed twice it still shows how the round ended.
            page.locator(".sutda-go").dblclick();
            assertThat(page.locator(".sutda-computers [role=img]")).hasCount(2);
            assertThat(page.locator(".sutda-say")).containsText("요.");
            assertThat(page.locator(".sutda-refused")).hasCount(0);
            assertThat(page.locator("#bet")).hasValue("300");
            page.waitForTimeout(2200);
            screenshot("sutda-result-mobile");

            open(false);
            signIn("/login", "browser-site-member", ":" + port + "/");
            page.navigate("/games/sutda");
            assertThat(rules()).isVisible();
            page.locator(".sutda-form button[type=submit]").click();
            page.locator(".sutda-fold").click();
            assertThat(page.locator(".sutda-say")).containsText("죽었어요.");
            page.waitForTimeout(2200);
            assertThat((String) page.evaluate("""
                    () => [...new Set([...document.querySelectorAll("#content *")].filter(part => part.offsetParent
                        && (part.matches("input") || [...part.childNodes].some(node => node.nodeType === 3 && node.data.trim())))
                        .map(part => getComputedStyle(part).fontSize))].join()""")).as("one text size, as on the other pages").isEqualTo("14px");
            assertThat((Boolean) page.evaluate("""
                    () => { const [have, bet, again] = [".sutda-have", "#bet", ".sutda-go"].map(part => document.querySelector(part).getBoundingClientRect());
                        return have.right < bet.left && bet.right < again.left && Math.abs(bet.top - again.top) < 1; }"""))
                    .as("what is left first, the bet and the button at the right end").isTrue();
            assertThat(rankingBesideTheGame()).as("beside the game on a PC").isTrue();
            screenshot("sutda-desktop");
        } finally {
            set(Map.of(SutdaSettings.ENABLED_KEY, "false"));
        }
    }

    /** Whether 게임 순위 stands right of the game's own box, level with it. */
    private boolean rankingBesideTheGame() {
        return (Boolean) page.evaluate("""
                () => { const [game, ranking] = [".game-top > section", ".game-ranking"].map(part => document.querySelector(part).getBoundingClientRect());
                    return game.right < ranking.left && Math.abs(game.top - ranking.top) < 1; }""");
    }

    private com.microsoft.playwright.Locator rules() {
        return page.locator("#sutda-rules");
    }

    @Test
    void aMemberBetsOnTheSnailRaceAndWatchesItRun() {
        set(Map.of("point.enabled", "true", SnailSettings.ENABLED_KEY, "true"));
        jdbcTemplate.update("UPDATE users SET points = 5000 WHERE username = 'browser-site-member'");
        try {
            open(true);
            signIn("/login", "browser-site-member", ":" + port + "/");
            openPhoneMenu();
            page.locator("#quick-icons [data-game=snail]").click();
            // The rules wait behind the question mark by the name, which stands where 섯다's does.
            var how = page.locator("#snail-rules");
            assertThat(how).isHidden();
            page.locator("[aria-controls=snail-rules]").click();
            assertThat(how).isVisible();
            assertThat(style(how, "backgroundColor")).as("a box over the race").isNotEqualTo("rgba(0, 0, 0, 0)");
            expectNoSidewaysScroll("snail-rules-mobile");
            screenshot("snail-rules-mobile");
            page.keyboard().press("Escape");
            assertThat(how).isHidden();
            assertThat(page.locator("#snail-title").boundingBox().x).isCloseTo(page.locator(".snail-form").boundingBox().x, within(1.0));
            assertThat(page.locator(".snail-pick input:checked")).hasCount(1); // Picked when the page opened.
            page.locator(".snail-pick").nth(2).click();
            assertThat(style(page.locator(".snail-pick").nth(2), "backgroundColor")).as("the picked number is tinted")
                    .isNotEqualTo(style(page.locator(".snail-pick").first(), "backgroundColor"));
            // The least bet waits in the box; a points button fills it, and points of one's own press none.
            var bets = page.locator(".snail-bet");
            assertThat(page.locator("#bet")).hasValue("200");
            bets.nth(1).click();
            assertThat(page.locator("#bet")).hasValue("300");
            assertThat(bets.nth(1)).hasAttribute("aria-pressed", "true");
            assertThat(bets.first()).hasAttribute("aria-pressed", "false");
            page.locator("#bet").fill("350");
            assertThat(page.locator(".snail-bet[aria-pressed=true]")).hasCount(0);
            screenshot("snail-bet-mobile");
            bets.nth(1).click();
            // A phone whose animations are off runs them all the same: the run is the game.
            page.emulateMedia(new com.microsoft.playwright.Page.EmulateMediaOptions()
                    .setReducedMotion(com.microsoft.playwright.options.ReducedMotion.REDUCE));
            page.locator(".snail-form button[type=submit]").click();
            page.waitForURL("**/games/snail");
            // The result shows once every snail has reached the line (a few seconds of running).
            var result = page.locator("#snail-result");
            assertThat(result).isHidden();
            assertThat(fastestSnail()).as("slower on a phone").isGreaterThanOrEqualTo(5000);
            page.waitForTimeout(1500);
            screenshot("snail-running");
            assertThat(page.locator(".snail-pick input:checked")).hasValue("3");
            page.evaluate("() => { Math.random = () => 0.99; }"); // The next race's snail: the last one.
            assertThat(result).isVisible(new com.microsoft.playwright.assertions.LocatorAssertions.IsVisibleOptions().setTimeout(15_000));
            assertThat(result).containsText("3번 달팽이가");
            assertThat(page.locator(".snail-place").first()).isVisible();
            assertThat(page.locator(".snail-pick input:checked")).hasValue("5");
            // 게임 순위: today first, last week by its button.
            var ranking = page.locator(".game-ranking");
            assertThat(ranking.locator("[data-list=today]")).isVisible();
            assertThat(ranking.locator("[data-list=week]")).isHidden();
            ranking.getByText("지난주", new com.microsoft.playwright.Locator.GetByTextOptions().setExact(true)).click();
            assertThat(ranking.locator("[data-list=today]")).isHidden();
            assertThat(ranking.locator("[data-list=week]")).hasText("지난주에는 게임을 한 회원이 없어요.");
            assertThat(rankingBesideTheGame()).as("under the game on a phone").isFalse();
            expectNoSidewaysScroll("snail-mobile");
            screenshot("snail-mobile");
            open(false);
            signIn("/login", "browser-site-member", ":" + port + "/");
            page.navigate("/games/snail");
            assertThat((Boolean) page.evaluate("""
                    () => new Set([".snail-bet", "#bet", ".snail-form button[type=submit]"].map(part =>
                        Math.round(document.querySelector(part).getBoundingClientRect().top))).size === 1""")).as("the points in one row").isTrue();
            assertThat(rankingBesideTheGame()).as("beside the game on a PC").isTrue();
            screenshot("snail-desktop");
        } finally {
            set(Map.of(SnailSettings.ENABLED_KEY, "false"));
        }
    }

    /** How long the winner of the race on the page takes to the line, in milliseconds. */
    private double fastestSnail() {
        return ((Number) page.evaluate("""
                () => Math.min(...[...document.querySelectorAll(".snail-runner")]
                    .flatMap(runner => runner.getAnimations()).map(run => run.effect.getTiming().duration))""")).doubleValue();
    }

    @Test
    void aMemberChecksInOnTheAttendancePage() {
        set(Map.of("point.enabled", "true", AttendanceSettings.ENABLED_KEY, "true",
                AttendanceSettings.MIN_POINTS_KEY, "3", AttendanceSettings.MAX_POINTS_KEY, "3",
                AttendanceGames.MODE_KEY, "greeting"));
        open(true);
        signIn("/login", "browser-site-member", ":" + port + "/");
        page.navigate("/attendance");
        assertThat(page.locator(".attendance-calendar")).isVisible();
        expectOneTextSizeOnTheAttendancePage();
        expectTheAttendanceCardsToStartLevel();
        page.locator("#greeting").fill("좋은 아침");
        page.locator(".attendance-form button[type=submit]").click();
        assertThat(page.locator(".attendance-result")).isVisible();
        assertThat(page.locator("section[aria-labelledby=attendance-greetings]")).containsText("좋은 아침");
        assertThat(page.locator("[aria-labelledby=attendance-ranking]")).containsText("출석회원");
        assertThat(page.locator(".hall-row[data-rank='1'] > .place-mark")).hasCSS("background-color", "rgb(240, 213, 140)");
        expectOneTextSizeOnTheAttendancePage();
        expectNoSidewaysScroll("attendance-mobile");
        screenshot("attendance-mobile");
        expectTheAttendanceCardsToStartLevel();
    }

    /** The ready phrases all show again after one is picked, and one's own words still go in. */
    @Test
    void theGreetingsToPickAllShowAgainAfterOneIsPicked() {
        set(Map.of("point.enabled", "true", AttendanceSettings.ENABLED_KEY, "true", AttendanceGames.MODE_KEY, "rps"));
        for (boolean phone : new boolean[] {false, true}) {
            open(phone);
            signIn("/login", "browser-site-picker", ":" + port + "/");
            page.navigate("/attendance");
            expectOneTextSizeOnTheAttendancePage();
            var box = page.locator("#greeting");
            var phrases = page.locator(".pick-list [role=option]");
            int all = phrases.count();
            org.assertj.core.api.Assertions.assertThat(all).isGreaterThan(2);
            assertThat(phrases.first()).isHidden();

            box.click();
            assertThat(phrases.last()).isVisible();
            String second = phrases.nth(1).textContent();
            phrases.nth(1).click();
            assertThat(box).hasValue(second);
            assertThat(phrases.first()).isHidden();

            page.locator(".pick-arrow").click();
            assertThat(page.locator(".pick-list [role=option]:visible")).hasCount(all);
            assertThat(page.locator(".pick-list [aria-selected=true]")).hasText(second);
            expectNoSidewaysScroll("attendance-phrases");
            page.locator("#attendance-today").click();
            assertThat(phrases.first()).isHidden();

            box.click();
            box.press("ArrowDown");
            box.press("Enter");
            assertThat(box).hasValue(phrases.nth(2).textContent());
            box.fill("직접 쓴\n덕담");
            assertThat(phrases.first()).isHidden();
            assertThat(box).hasValue("직접 쓴 덕담");
            box.fill("가".repeat(20));
            assertThat(box).hasJSProperty("scrollTop", 0);
            org.assertj.core.api.Assertions.assertThat(box.evaluate("box => box.scrollHeight <= box.clientHeight"))
                    .as("the longest greeting shows whole").isEqualTo(true);
            assertThat(page.locator(".rps-hand input:checked")).hasCount(1); // Picked when the page opened.
            page.locator(".rps-hand").nth(1).click();
            assertThat(page.locator(".rps-hand input:checked")).hasValue("SCISSORS");
            box.fill("가");
            box.press("Enter"); // Sends, with too short a greeting.
            assertThat(page.locator(".attendance-form [role=alert]")).isVisible();
            assertThat(box).hasValue("가");
            assertThat(page.locator(".rps-hand input:checked")).hasValue("SCISSORS");
        }
    }

    /** Side by side on a PC, the three cards' titles, the lines under them and what follows start at the same height. */
    private void expectTheAttendanceCardsToStartLevel() {
        var phone = page.viewportSize();
        page.setViewportSize(1366, 800);
        Object tops = page.evaluate("""
                () => {
                    const first = {'attendance-month': 'th', 'attendance-today': 'form label, .attendance-points-line', 'attendance-ranking': 'li > span'};
                    const middle = box => box.top + box.height / 2;
                    const rows = Object.entries(first).map(([title, content]) => {
                        const card = document.querySelector(`section[aria-labelledby=${title}]`);
                        const at = card.querySelector(content);
                        return [middle(document.getElementById(title).getBoundingClientRect()),
                                card.firstElementChild.getBoundingClientRect().bottom,
                                at ? at.getBoundingClientRect().top : null];
                    });
                    return [0, 1, 2].map(part => rows.map(row => row[part]).filter(top => top !== null))
                            .map(part => Math.max(...part) - Math.min(...part)).filter(gap => gap > 3).join(', ');
                }""");
        assertThat((String) tops).as("gaps between the heights of the attendance cards").isEmpty();
        Object roomLeft = page.evaluate("""
                () => {
                    const row = document.querySelector('.hall-row');
                    if (!row) return true;
                    const body = document.querySelector('section[aria-labelledby=attendance-month] > div');
                    return row.offsetHeight * 10 + row.parentElement.offsetHeight - row.offsetHeight * row.parentElement.children.length <= body.offsetHeight;
                }""");
        org.assertj.core.api.Assertions.assertThat(roomLeft).as("ten members fit beside the calendar").isEqualTo(true);
        page.setViewportSize(phone.width, phone.height);
    }

    /** Every text of the page has the size of the box titles, but the smaller line under a greeting, the game's name and the greeting box's label; the month arrows, level marks and emoji are signs. */
    private void expectOneTextSizeOnTheAttendancePage() {
        Object others = page.evaluate("""
                () => {
                    const main = document.querySelector('main');
                    const size = getComputedStyle(main.querySelector('.box-title')).fontSize;
                    const texts = document.createTreeWalker(main, NodeFilter.SHOW_TEXT);
                    const others = [];
                    while (texts.nextNode()) {
                        const text = texts.currentNode.data.trim();
                        const at = texts.currentNode.parentElement;
                        if (!text || at.closest('.sr-only, .level-mark, .calendar-previous, .calendar-next, [aria-hidden=true]')) continue;
                        const small = at.closest('.greeting-line, .attendance-game, label[for=greeting]') !== null;
                        if (small ? parseFloat(getComputedStyle(at).fontSize) >= parseFloat(size) : getComputedStyle(at).fontSize !== size) others.push(text);
                    }
                    return others.join(', ');
                }""");
        assertThat((String) others).as("text of another size on the attendance page").isEmpty();
    }

    /** 회원순위: three lists beside each other on a PC, one at a time on a phone, picked by touch or the arrow keys. */
    @Test
    void theRankingsShowThreeListsOnAPcAndOneAtATimeOnAPhone() {
        var period = transactionTemplate.execute(status -> {
            var counted = new MemberRankingPeriod(RankingPeriod.MONTH, LocalDate.of(2090, 1, 1));
            entityManager.persist(counted);
            long first = userRepository.findByUsername("browser-site-member").orElseThrow().getId();
            long second = userRepository.findByUsername("browser-site-picker").orElseThrow().getId();
            for (var category : RankingCategory.values()) {
                entityManager.persist(new MemberRanking(counted.getId(), category, 1, first, 1200));
                entityManager.persist(new MemberRanking(counted.getId(), category, 2, second, 800));
            }
            return counted.getId();
        });
        try {
            for (boolean phone : new boolean[] {false, true}) {
                open(phone);
                signIn("/login", "browser-site-member", ":" + port + "/");
                page.navigate("/rankings?period=month");
                assertThat(page.locator("#ranking-points .ranking-row").first()).containsText("출석회원");
                assertThat(page.locator(".ranking-lists > section:visible")).hasCount(phone ? 1 : 3);
                // On a PC the first one's score stands over the name, which has the width to itself.
                assertThat((String) page.locator("#ranking-points .ranking-row").first().evaluate("""
                        row => {
                            const [name, score] = ['.ranking-name', '.ranking-score'].map(part => row.querySelector(part).getBoundingClientRect());
                            return `${score.bottom <= name.top + 1} ${Math.round(score.right - name.right)}`;
                        }""")).as(phone ? "beside the name" : "over the name").matches(phone ? "false [1-9]\\d*" : "true 0");
                expectNoSidewaysScroll("rankings");
                screenshot(phone ? "rankings-phone" : "rankings");
                if (phone) {
                    page.locator(".ranking-picks label").nth(2).click();
                    assertThat(page.locator("#ranking-comments")).isVisible();
                    assertThat(page.locator("#ranking-points")).isHidden();
                    page.keyboard().press("ArrowLeft");
                    assertThat(page.locator("#ranking-articles")).isVisible();
                }
            }
        } finally {
            jdbcTemplate.update("DELETE FROM member_rankings WHERE period_id = ?", period);
            jdbcTemplate.update("DELETE FROM member_ranking_periods WHERE id = ?", period);
        }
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

    /** The session ran out while the dialog stood open: refused with 401, nothing typed is lost, and signed in again in another tab it is saved. */
    @Test
    void anAdministratorWhoseSessionRanOutSignsInInANewTabAndSavesWhatWasTyped() {
        open(false);
        fillAGroupAndEndTheSession("SIGNED_AGAIN_1", "다시 저장");
        saveRefusedForTheEndedSession();
        screenshot("admin-session-ran-out");

        var tab = context.newPage();
        tab.navigate("/admin/login");
        signInAgainAndSave(tab, "SIGNED_AGAIN_1", "다시 저장");
    }

    /** Without the CSRF cookie too (ExpiredAdminSessionHandler), the dialog itself leads to the sign-in page, on a phone as well. */
    @Test
    void theRefusedDialogOffersToSignInAgainInANewTab() {
        open(true);
        fillAGroupAndEndTheSession("SIGNED_AGAIN_2", "휴대폰에서 다시 저장");
        context.clearCookies(new BrowserContext.ClearCookiesOptions().setName("XSRF-TOKEN"));
        saveRefusedForTheEndedSession();
        var errors = page.locator("#group-errors");
        assertThat(errors).containsText("로그인이 끊겨 저장하지 못했습니다.");
        var again = errors.locator("a:text-is('새 탭에서 다시 로그인하기')");
        again.scrollIntoViewIfNeeded();
        assertThat(again).isInViewport();
        expectNoSidewaysScroll("admin-signed-out");
        screenshot("admin-signed-out-phone");

        signInAgainAndSave(page.waitForPopup(again::tap), "SIGNED_AGAIN_2", "휴대폰에서 다시 저장");
    }

    /** A new member group typed into its dialog; then the server no longer has the session, as after half an hour without a request. */
    private void fillAGroupAndEndTheSession(String code, String name) {
        signIn("/admin/login", ADMIN, "/admin/dashboard");
        page.navigate("/admin/member-groups");
        page.locator("#open-create").click();
        page.locator("#group-dialog input[name=code]").fill(code);
        page.locator("#group-dialog input[name=name]").fill(name);
        assertThat(jdbcTemplate.update("DELETE FROM spring_session WHERE principal_name = ?", ADMIN)).isPositive();
    }

    private void saveRefusedForTheEndedSession() {
        expectStatus(401);
        var refused = page.waitForResponse("**/api/admin/**", () -> page.locator("#group-submit").click());
        assertThat(refused.status()).isEqualTo(401);
        assertThat(page.locator("#group-errors")).isVisible();
        assertThat(page.locator("#group-dialog")).isVisible();
    }

    /** Signs in on the sign-in page open in {@code tab}, then saves the dialog that waited with what was typed. */
    private void signInAgainAndSave(Page tab, String code, String name) {
        tab.locator("#username").fill(ADMIN);
        tab.locator("#password").fill(PASSWORD);
        tab.locator("main button[type=submit]").first().click();
        tab.waitForURL("**/admin/dashboard");
        tab.close();
        assertThat(page.locator("#group-dialog input[name=name]")).hasValue(name);
        page.locator("#group-submit").click();
        assertThat(page.locator("#group-dialog")).isHidden();
        assertThat(page.locator("tr", new Page.LocatorOptions().setHasText(code))).containsText(name);
    }

    /** Seen and clicked twice in each of two browsers behind one address: each browser counts once. */
    @Test
    void aBannerCountsOnceADayInEachBrowser() throws Exception {
        var group = sendJson("POST", "/api/admin/banner-groups", ADMIN, PASSWORD,
                "{\"code\":\"browser_count\",\"name\":\"세는 배너\",\"slots\":[\"HOME_TOP\"],\"active\":true}");
        org.assertj.core.api.Assertions.assertThat(group.statusCode()).as(group.body()).isEqualTo(201);
        var image = com.jayway.jsonpath.JsonPath.parse(uploadFile("/api/admin/banners/images", ADMIN, PASSWORD, "count.png",
                "image/png", com.javaboard.support.GpsPhotos.encoded("png")).body()).read("$.imageFile", String.class);
        var banner = sendJson("POST", "/api/admin/banners", ADMIN, PASSWORD, """
                {"groupId":%d,"name":"세는 배너","type":"IMAGE","imageFile":"%s","linkUrl":"http://localhost:%d/latest",
                 "openInNewWindow":false,"sortOrder":0,"active":true}"""
                .formatted(com.jayway.jsonpath.JsonPath.parse(group.body()).read("$.id", Long.class), image, port));
        org.assertj.core.api.Assertions.assertThat(banner.statusCode()).as(banner.body()).isEqualTo(201);
        try {
            for (int browser = 0; browser < 2; browser++) {
                openPage(new Browser.NewContextOptions().setUserAgent(PC_BROWSER));
                // Answered before the page is left, so the report is not lost.
                page.waitForResponse(response -> response.url().contains("/go/seen") && response.status() == 204, () -> page.navigate("/"));
                for (int visit = 0; visit < 2; visit++) {
                    page.navigate("/");
                    page.locator(".site-slot a.slot-item").click();
                    page.waitForURL("**/latest");
                }
            }
            bannerCounter.flush();
            org.assertj.core.api.Assertions.assertThat(jdbcTemplate.queryForMap(
                    "SELECT SUM(impressions) AS seen, SUM(clicks) AS clicked FROM banner_daily_stats").values())
                    .extracting(count -> ((Number) count).intValue()).containsExactly(2, 2);
        } finally {
            jdbcTemplate.update("DELETE FROM banner_daily_stats");
            jdbcTemplate.update("DELETE FROM banners");
            jdbcTemplate.update("DELETE FROM banner_group_slots");
            jdbcTemplate.update("DELETE FROM banner_groups");
        }
    }

    @Test
    void aBannerIsCountedAndAnAdSenseUnitFilledOnlyOnceItShows() throws Exception {
        var group = sendJson("POST", "/api/admin/banner-groups", ADMIN, PASSWORD,
                "{\"code\":\"browser_slot\",\"name\":\"브라우저 배너\",\"slots\":[\"HOME_TOP\"],\"active\":true}");
        org.assertj.core.api.Assertions.assertThat(group.statusCode()).as(group.body()).isEqualTo(201);
        long groupId = com.jayway.jsonpath.JsonPath.parse(group.body()).read("$.id", Long.class);
        var unit = sendJson("POST", "/api/admin/banners", ADMIN, PASSWORD, """
                {"groupId":%d,"name":"광고 칸","type":"ADSENSE","adsenseClient":"ca-pub-1234567890123456",
                 "adsenseSlot":"9876543210","sortOrder":0,"active":true}""".formatted(groupId));
        org.assertj.core.api.Assertions.assertThat(unit.statusCode()).as(unit.body()).isEqualTo(201);
        long unitId = com.jayway.jsonpath.JsonPath.parse(unit.body()).read("$.id", Long.class);
        try {
            open(false);
            // Google's script is not fetched in tests; the page only queues the unit (window.adsbygoogle).
            context.route("https://pagead2.googlesyndication.com/**", route -> route.fulfill(
                    new com.microsoft.playwright.Route.FulfillOptions().setStatus(200).setContentType("text/javascript").setBody("")));
            var reports = new java.util.ArrayList<String>();
            page.onRequest(request -> {
                if (request.url().contains("/go/seen")) {
                    reports.add(request.url());
                }
            });
            // The slot is hidden as a narrow screen hides a wide banner, until the test shows it.
            page.addInitScript("new MutationObserver(() => document.querySelectorAll('.site-slot:not([data-test-shown])')"
                    + ".forEach(slot => { slot.style.display = 'none'; })).observe(document, {childList: true, subtree: true});");
            page.navigate("/");
            page.waitForTimeout(500);
            org.assertj.core.api.Assertions.assertThat(reports).as("a hidden banner is not reported").isEmpty();
            org.assertj.core.api.Assertions.assertThat(page.evaluate("(window.adsbygoogle || []).length")).isEqualTo(0);

            page.waitForRequest("**/go/seen**", () -> page.evaluate("document.querySelectorAll('.site-slot').forEach(slot => {"
                    + " slot.dataset.testShown = ''; slot.style.display = ''; }); window.dispatchEvent(new Event('resize'));"));
            org.assertj.core.api.Assertions.assertThat(reports).hasSize(1);
            org.assertj.core.api.Assertions.assertThat(reports.get(0)).endsWith("/go/seen?i=" + unitId + "-HOME_TOP");
            org.assertj.core.api.Assertions.assertThat(page.evaluate("window.adsbygoogle.length")).isEqualTo(1);

            // Once per page: a later change of width reports and fills nothing again.
            page.evaluate("window.dispatchEvent(new Event('resize'))");
            page.waitForTimeout(500);
            org.assertj.core.api.Assertions.assertThat(reports).hasSize(1);
            org.assertj.core.api.Assertions.assertThat(page.evaluate("window.adsbygoogle.length")).isEqualTo(1);
        } finally {
            jdbcTemplate.update("DELETE FROM banner_daily_stats");
            jdbcTemplate.update("DELETE FROM banners");
            jdbcTemplate.update("DELETE FROM banner_group_slots");
            jdbcTemplate.update("DELETE FROM banner_groups");
        }
    }

    /**
     * An ad blocker's ways to block AdSense, each beside what is no blocking: only a blocked unit gives its place to the
     * slot's own picture, or to one line on the whole page, and only a unit that came is counted.
     */
    @Test
    void aBlockedAdSenseUnitGivesItsPlaceToTheSlotsOwnPictureOrOneLine() throws Exception {
        long top = blockedGroup("browser_blocked_top", "HOME_TOP");
        long side = blockedGroup("browser_blocked_side", "SIDEBAR_BOTTOM");
        try {
            var imitation = "document.querySelectorAll('ins.adsbygoogle').forEach((unit, at) => { const frame = document.createElement('iframe');"
                    + " frame.id = 'aswift_' + at; frame.style.cssText = 'width:0!important;height:0!important;border:0'; unit.append(frame);"
                    + " unit.dataset.adStatus = 'filled'; });";
            var google = "document.querySelectorAll('ins.adsbygoogle').forEach((unit, at) => { const host = document.createElement('div');"
                    + " host.id = 'aswift_' + at + '_host'; unit.append(host); unit.dataset.adStatus = '%s'; });";
            openPage(new Browser.NewContextOptions().setUserAgent(PC_BROWSER));
            assertThat(notesWhen("filled", google.formatted("filled"))).isZero();
            assertThat(reported).as("both units, once each").hasSize(1);
            assertThat(reported.getFirst()).contains("-HOME_TOP", "-SIDEBAR_BOTTOM");

            openPage(new Browser.NewContextOptions().setUserAgent(PC_BROWSER));
            assertThat(notesWhen("left empty by Google", google.formatted("unfilled"))).isZero();
            assertThat(notesWhen("no answer yet", "")).isZero();

            openPage(new Browser.NewContextOptions().setUserAgent(PC_BROWSER));
            expectBrokenRequest();
            assertThat(notesWhen("not fetched", null)).as("one line though two units are blocked").isEqualTo(1);
            assertThat(notesWhen("imitated", imitation)).isEqualTo(1);
            context.addInitScript("addEventListener('DOMContentLoaded', () => { const style = new CSSStyleSheet();"
                    + " style.replaceSync('ins.adsbygoogle { display: none !important }'); document.adoptedStyleSheets = [style]; });");
            assertThat(notesWhen("hidden", google.formatted("filled"))).isEqualTo(1);
            assertThat(reported).as("a blocked unit is not counted").isEmpty();

            // The link shows how, this browser's way first, and Escape gives the page back.
            var how = page.locator(".slot-note button");
            assertThat(how.textContent()).isEqualTo("해제 방법");
            how.click();
            var help = page.locator("dialog.slot-help");
            help.waitFor();
            assertThat(help.locator("button[aria-pressed=true]").textContent()).isEqualTo("크롬");
            help.getByText("사파리").click();
            assertThat(help.textContent()).contains("콘텐츠 차단기 끄기").doesNotContain("uBlock");
            page.keyboard().press("Escape");
            assertThat(help).hasCount(0);

            // With pictures of its own in the slot, its place shows one, and that one counts.
            var image = com.jayway.jsonpath.JsonPath.parse(uploadFile("/api/admin/banners/images", ADMIN, PASSWORD, "own.png",
                    "image/png", com.javaboard.support.GpsPhotos.encoded("png")).body()).read("$.imageFile", String.class);
            for (long group : new long[] {top, side}) {
                assertThat(sendJson("POST", "/api/admin/banners", ADMIN, PASSWORD, """
                        {"groupId":%d,"name":"직접 받은 배너","type":"IMAGE","imageFile":"%s","openInNewWindow":false,"sortOrder":1,"active":true}"""
                        .formatted(group, image)).statusCode()).isEqualTo(201);
            }
            for (var slot : java.util.List.of("HOME_TOP", "SIDEBAR_BOTTOM")) {
                sendJson("PUT", "/api/admin/banner-slots/" + slot + "/turns", ADMIN, PASSWORD, "{\"turns\":false}");
            }
            assertThat(notesWhen("own pictures", null)).isZero();
            assertThat(page.locator(".site-slot div.slot-item img").count()).isEqualTo(2);
            assertThat(reported).as("the pictures, not the units").hasSize(1);
        } finally {
            for (var slot : java.util.List.of("HOME_TOP", "SIDEBAR_BOTTOM")) {
                sendJson("PUT", "/api/admin/banner-slots/" + slot + "/turns", ADMIN, PASSWORD, "{\"turns\":true}");
            }
            removeBanners();
        }
    }

    private final java.util.List<String> reported = new java.util.ArrayList<>();

    /** A group in {@code slot} with one AdSense unit. */
    private long blockedGroup(String code, String slot) throws Exception {
        var group = sendJson("POST", "/api/admin/banner-groups", ADMIN, PASSWORD,
                "{\"code\":\"%s\",\"name\":\"%s\",\"slots\":[\"%s\"],\"active\":true}".formatted(code, code, slot));
        assertThat(group.statusCode()).as(group.body()).isEqualTo(201);
        long id = com.jayway.jsonpath.JsonPath.parse(group.body()).read("$.id", Long.class);
        assertThat(sendJson("POST", "/api/admin/banners", ADMIN, PASSWORD, """
                {"groupId":%d,"name":"막힐 광고","type":"ADSENSE","adsenseClient":"ca-pub-1234567890123456",
                 "adsenseSlot":"9876543210","sortOrder":0,"active":true}""".formatted(id)).statusCode()).isEqualTo(201);
        return id;
    }

    /** How many lines ask to allow the site once the home page has settled; Google's script is {@code script}, or blocked. */
    private int notesWhen(String what, String script) {
        context.unrouteAll();
        context.route("https://pagead2.googlesyndication.com/**", route -> {
            if (script == null) {
                route.abort();
            } else {
                route.fulfill(new com.microsoft.playwright.Route.FulfillOptions().setStatus(200)
                        .setContentType("text/javascript").setHeaders(java.util.Map.of("Access-Control-Allow-Origin", "*")).setBody(script));
            }
        });
        reported.clear();
        page.onRequest(request -> {
            if (request.url().contains("/go/seen") && !reported.contains(request.url())) {
                reported.add(request.url());
            }
        });
        page.navigate("/");
        assertThat(page.locator("ins.adsbygoogle").count()).as(what).isEqualTo(2);
        page.waitForTimeout(1800);
        return page.locator(".slot-note").count();
    }

    /** A member who ticked "한 화면에 하나만 보기" in 내 정보 keeps the unit over the page's content; another slot shows its own picture or goes. */
    @Test
    void aMemberWhoChoseSoSeesOneAdSenseUnit() throws Exception {
        blockedGroup("browser_one_top", "HOME_TOP");
        long side = blockedGroup("browser_one_side", "SIDEBAR_BOTTOM");
        blockedGroup("browser_one_header", "HEADER_SMALL");
        try {
            openPage(new Browser.NewContextOptions().setUserAgent(PC_BROWSER).setViewportSize(1280, 800));
            context.route("https://pagead2.googlesyndication.com/**", route -> route.fulfill(new com.microsoft.playwright.Route.FulfillOptions()
                    .setContentType("text/javascript").setHeaders(Map.of("Access-Control-Allow-Origin", "*")).setBody("")));
            signIn("/login", "browser-site-member", "/");
            page.navigate("/");
            assertThat(page.locator("ins.adsbygoogle")).hasCount(3);

            page.navigate("/my/profile");
            assertThat(page.locator("#one-unit")).not().isChecked();
            page.locator("#my-account").screenshot(new com.microsoft.playwright.Locator.ScreenshotOptions()
                    .setPath(java.nio.file.Path.of("build/browser-screenshots/one-unit-row.png")));
            page.waitForNavigation(() -> page.getByText("한 화면에 하나만 보기").click());
            assertThat(page.locator("#one-unit")).isChecked();

            page.navigate("/");
            assertThat(page.locator("ins.adsbygoogle")).hasCount(1);
            assertThat(page.locator("[data-slot=HOME_TOP] ins.adsbygoogle")).hasCount(1);
            assertThat(page.locator(".site-slot")).hasCount(1);

            var image = com.jayway.jsonpath.JsonPath.parse(uploadFile("/api/admin/banners/images", ADMIN, PASSWORD, "one.png",
                    "image/png", com.javaboard.support.GpsPhotos.encoded("png")).body()).read("$.imageFile", String.class);
            assertThat(sendJson("POST", "/api/admin/banners", ADMIN, PASSWORD, """
                    {"groupId":%d,"name":"직접 받은 배너","type":"IMAGE","imageFile":"%s","openInNewWindow":false,"sortOrder":1,"active":true}"""
                    .formatted(side, image)).statusCode()).isEqualTo(201);
            sendJson("PUT", "/api/admin/banner-slots/SIDEBAR_BOTTOM/turns", ADMIN, PASSWORD, "{\"turns\":false}");
            page.navigate("/");
            assertThat(page.locator("ins.adsbygoogle")).hasCount(1);
            assertThat(page.locator("[data-slot=SIDEBAR_BOTTOM] div.slot-item img")).isVisible();
        } finally {
            sendJson("PUT", "/api/admin/banner-slots/SIDEBAR_BOTTOM/turns", ADMIN, PASSWORD, "{\"turns\":true}");
            jdbcTemplate.update("UPDATE user_profiles SET one_adsense = FALSE");
            removeBanners();
        }
    }

    private void removeBanners() {
        bannerCounter.flush();
        jdbcTemplate.update("DELETE FROM banner_daily_stats");
        jdbcTemplate.update("DELETE FROM banners");
        jdbcTemplate.update("DELETE FROM banner_group_slots");
        jdbcTemplate.update("DELETE FROM banner_groups");
    }
}
