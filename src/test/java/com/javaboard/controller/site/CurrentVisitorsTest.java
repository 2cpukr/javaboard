package com.javaboard.controller.site;

import com.javaboard.domain.member.User;
import com.javaboard.domain.member.UserProfile;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.service.presence.CurrentVisitors;
import com.javaboard.service.presence.PresenceStore;
import com.javaboard.support.WebIntegrationTest;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionTemplate;

import java.net.http.HttpClient;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The current visitors count in the sidebar: site page requests count once per member or per guest browser and IP,
 * robots and admin pages do not, only visitors within the administrators' window count, and the store keeps hashed
 * keys only.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class CurrentVisitorsTest extends WebIntegrationTest {

    private static final String PASSWORD = "Visitor!pass1";
    private static final Pattern COUNT = Pattern.compile("class=\"current-visitors-count[^\"]*\">([\\d,]+)</strong>");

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
    private PresenceStore store;

    @Autowired
    private CurrentVisitors currentVisitors;

    @BeforeAll
    void seed() {
        transactionTemplate.executeWithoutResult(status -> entityManager.persist(new UserProfile(
                userRepository.save(new User("visitor-member", passwordEncoder.encode(PASSWORD))), "접속회원")));
        grantAllAdminMenus(adminUserRepository.save(new AdminUser(
                userRepository.save(new User("visitor-admin", passwordEncoder.encode(PASSWORD))), AdminRole.ADMIN)));
    }

    @BeforeEach
    void clear() {
        jdbcTemplate.update("DELETE FROM current_visitors");
    }

    private int rows() {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM current_visitors", Integer.class);
    }

    /** The home page as a browser with its own User-Agent (a new guest each time), and the count it shows. */
    private long homeAs(HttpClient client, String userAgent) throws Exception {
        var page = client.send(htmlRequest("/").setHeader(HttpHeaders.USER_AGENT, userAgent).GET().build(),
                java.net.http.HttpResponse.BodyHandlers.ofString());
        assertThat(page.statusCode()).isEqualTo(200);
        var matcher = COUNT.matcher(page.body());
        assertThat(matcher.find()).as("current visitors in the sidebar").isTrue();
        assertThat(page.body()).contains("id=\"current-visitors\"", "현재 접속자");
        return Long.parseLong(matcher.group(1).replace(",", ""));
    }

    private static String newBrowser() {
        return "Mozilla/5.0 Test-" + UUID.randomUUID();
    }

    @Test
    void eachGuestBrowserCountsOnceAndRobotsDoNot() throws Exception {
        var first = newBrowser();
        assertThat(homeAs(browser(), first)).isEqualTo(1);
        assertThat(homeAs(browser(), first)).as("same browser and IP").isEqualTo(1);
        assertThat(homeAs(browser(), newBrowser())).isEqualTo(2);
        assertThat(homeAs(browser(), "Mozilla/5.0 (compatible; Googlebot/2.1; +http://www.google.com/bot.html)")).isEqualTo(2);
        assertThat(rows()).isEqualTo(2);
        // Only hashes are stored: no IP address or browser name.
        assertThat(jdbcTemplate.queryForList("SELECT visitor_key FROM current_visitors", String.class))
                .allSatisfy(key -> assertThat(key).matches("[0-9a-f]{64}"));
    }

    @Test
    void aMemberCountsOnceWhateverBrowserTheyUse() throws Exception {
        var phone = browser();
        var laptop = browser();
        loginMember(phone, "visitor-member", PASSWORD);
        loginMember(laptop, "visitor-member", PASSWORD);
        clear(); // the login page counted the browsers as a guest before they signed in
        assertThat(homeAs(phone, newBrowser())).isEqualTo(1);
        assertThat(homeAs(laptop, newBrowser())).isEqualTo(1);
        assertThat(rows()).isEqualTo(1);
        // A member's key is marked so the administrators' dashboard can show the members among the visitors.
        assertThat(jdbcTemplate.queryForObject("SELECT visitor_key FROM current_visitors", String.class))
                .matches("m[0-9a-f]{63}");
        assertThat(currentVisitors.currentMembers()).isEqualTo(1);
    }

    @Test
    void adminPagesAndApisAreNotCounted() throws Exception {
        var admin = browser();
        login(admin, "visitor-admin", PASSWORD);
        assertThat(get(admin, "/admin/dashboard").statusCode()).isEqualTo(200);
        assertThat(get(admin, "/admin/settings").body()).doesNotContain("id=\"current-visitors\"");
        assertThat(rows()).isZero();
    }

    @Test
    void onlyVisitorsWithinTheAdministratorsWindowCount() throws Exception {
        // The settings calls below read their CSRF token from the sign-in page, a site page: open it once first, so
        // this test client is already counted (and not written again) when the rows are cleared. An earlier class of
        // this server may have counted it just under a minute ago, which would run out during the test: forgotten first.
        ((Map<?, ?>) ReflectionTestUtils.getField(currentVisitors, "written")).clear();
        assertThat(send(htmlRequest("/login")).statusCode()).isEqualTo(200);
        clear();
        var now = Instant.now();
        store.touch("a".repeat(64), now.minus(Duration.ofMinutes(4)));
        store.touch("b".repeat(64), now.minus(Duration.ofMinutes(6)));
        assertThat(currentVisitors.window()).isEqualTo(Duration.ofMinutes(5));
        assertThat(currentVisitors.current()).isEqualTo(1);

        var widened = sendJson("PUT", "/api/admin/settings", "visitor-admin", PASSWORD, """
                {"settingKey":"presence.window_minutes","settingValue":" 10 ","valueType":"NUMBER"}""");
        assertThat(widened.statusCode()).as(widened.body()).isEqualTo(200);
        try {
            assertThat(currentVisitors.window()).isEqualTo(Duration.ofMinutes(10));
            assertThat(currentVisitors.current()).isEqualTo(2);
            assertThat(lastAudit("SITE_SETTING_UPDATE")).containsEntry("target_id", "presence.window_minutes");
            for (var invalid : new String[]{"0", "61", "abc"}) {
                var refused = sendJson("PUT", "/api/admin/settings", "visitor-admin", PASSWORD, """
                        {"settingKey":"presence.window_minutes","settingValue":"%s","valueType":"NUMBER"}""".formatted(invalid));
                assertThat(refused.statusCode()).as(invalid).isEqualTo(400);
            }

            // Rows outside the window are deleted by the cleanup job.
            store.touch("c".repeat(64), now.minus(Duration.ofMinutes(30)));
            currentVisitors.removeExpired();
            assertThat(jdbcTemplate.queryForList("SELECT visitor_key FROM current_visitors", String.class))
                    .containsExactlyInAnyOrder("a".repeat(64), "b".repeat(64));
        } finally {
            sendJson("PUT", "/api/admin/settings", "visitor-admin", PASSWORD, """
                    {"settingKey":"presence.window_minutes","settingValue":"5","valueType":"NUMBER"}""");
        }
        assertThat(currentVisitors.window()).isEqualTo(Duration.ofMinutes(5));
    }
}
