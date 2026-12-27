package com.javaboard.controller.admin.analytics;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.domain.analytics.AppDailyTraffic;
import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.analytics.AppDailyTrafficRepository;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.service.analytics.AppTrafficCounter;
import com.javaboard.service.visitor.AppPlatform;
import com.javaboard.support.WebIntegrationTest;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.time.LocalDate;

import static com.javaboard.support.TextOrder.inOrder;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * App traffic: requests that carry the app's platform are counted per day with the bytes really sent (compressed), and
 * administrators read them for a period on /admin/app-traffic.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AppTrafficTest extends WebIntegrationTest {

    private static final String PASSWORD = "Traffic!pass1";
    private static final long MEGABYTE = 1024 * 1024;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AdminUserRepository adminUserRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private AppDailyTrafficRepository traffic;

    @Autowired
    private AppTrafficCounter counter;

    @Autowired
    private StorageTimeZone storageTimeZone;

    @BeforeAll
    void seed() {
        grantAllAdminMenus(adminUserRepository.save(new AdminUser(
                userRepository.save(new User("traffic-admin", passwordEncoder.encode(PASSWORD))), AdminRole.ADMIN)));
    }

    /** {@code [requests, bytes]} of a platform since the storage day began. */
    private long[] today(AppPlatform platform) {
        counter.flush();
        var today = LocalDate.now(storageTimeZone.zone());
        return traffic.findByStatDateBetween(today, today).stream().filter(row -> row.getPlatform().equals(platform.id()))
                .findFirst().map(row -> new long[]{row.getRequestCount(), row.getSentBytes()}).orElse(new long[]{0, 0});
    }

    /** Asks for the page as an app of {@code platform} does and returns the size of the answer as it came. */
    private long ask(String path, String platform, String encoding) throws Exception {
        var request = htmlRequest(path).setHeader(HttpHeaders.ACCEPT_ENCODING, encoding);
        if (platform != null) {
            request.setHeader(AppPlatform.HEADER, platform);
        }
        return HttpClient.newHttpClient().send(request.GET().build(), HttpResponse.BodyHandlers.ofByteArray()).body().length;
    }

    /** Tomcat counts an answer just after its last byte is out, so the reader may be a moment ahead. */
    private long[] todayOnceCounted(AppPlatform platform, long requests) throws InterruptedException {
        var counted = today(platform);
        for (int i = 0; i < 100 && counted[0] < requests; i++) {
            Thread.sleep(20);
            counted = today(platform);
        }
        return counted;
    }

    @Test
    void theAppsRequestsAreCountedWithTheBytesSent() throws Exception {
        var ios = today(AppPlatform.IOS);
        var android = today(AppPlatform.ANDROID);
        var plain = ask("/login", "ios", "identity");
        var counted = todayOnceCounted(AppPlatform.IOS, ios[0] + 1);
        assertThat(counted[0]).isEqualTo(ios[0] + 1);
        assertThat(counted[1] - ios[1]).as("the lengths of its chunks go over the line too").isBetween(plain, plain + 200);

        var compressed = ask("/login", "ios", "gzip");
        assertThat(compressed).isLessThan(plain);
        var after = todayOnceCounted(AppPlatform.IOS, counted[0] + 1);
        assertThat(after[1] - counted[1]).as("as sent, compressed")
                .isBetween(compressed, compressed + 200).isLessThan(plain);

        ask("/login", null, "identity");
        ask("/login", "windows", "identity");
        ask("/login", "android", "identity");
        assertThat(todayOnceCounted(AppPlatform.ANDROID, android[0] + 1)[0]).isEqualTo(android[0] + 1);
        assertThat(today(AppPlatform.IOS)[0]).as("browsers and unknown platforms count nowhere").isEqualTo(after[0]);
    }

    @Test
    void thePageShowsAPeriodDayByDay() throws Exception {
        traffic.save(new AppDailyTraffic(LocalDate.of(2020, 2, 29), "ios", 999_999, MEGABYTE));
        traffic.save(new AppDailyTraffic(LocalDate.of(2020, 3, 1), "android", 3000, 30 * MEGABYTE));
        traffic.save(new AppDailyTraffic(LocalDate.of(2020, 3, 1), "ios", 1000, 20 * MEGABYTE));
        traffic.save(new AppDailyTraffic(LocalDate.of(2020, 3, 3), "ios", 1000, 10 * MEGABYTE));
        var admin = browser();
        login(admin, "traffic-admin", PASSWORD);

        var page = get(admin, "/admin/app-traffic?from=2020-03-01&to=2020-03-03");
        assertThat(page.statusCode()).isEqualTo(200);
        var body = page.body();
        assertThat(body).contains("<title>앱 트래픽 | Javaboard</title>", "value=\"2020-03-01\"", "value=\"2020-03-03\"",
                "<title>2020-03-01 안드로이드 3,000, 아이폰 1,000</title>", "<title>2020-03-01 안드로이드 30MB, 아이폰 20MB</title>")
                .doesNotContain("999,999");
        assertThat(body.split("class=\"day-row\"", -1)).hasSize(4);
        assertThat(body).satisfies(inOrder("id=\"total-requests\"", ">5,000<", ">60%<", ">40%<",
                "id=\"total-bytes\"", ">60MB<", ">50%<", ">50%<",
                "2020-03-01 ~ 2020-03-03 일별", ">3,000<", ">1,000<", ">4,000<", ">30MB<", ">20MB<", ">50MB<",
                ">2020-03-02<", ">0<", "class=\"total-row\"", ">3,000<", ">2,000<", ">5,000<", ">30MB<", ">30MB<", ">60MB<"));

        assertThat(get(admin, "/admin/app-traffic?from=2019-01-01&to=2019-01-02").body())
                .contains("이 기간에는 앱 요청이 없습니다.");
        assertThat(get(admin, "/admin/app-traffic").body().split("class=\"day-row\"", -1)).as("the last 30 days").hasSize(31);
        assertThat(get(admin, "/admin/app-traffic?from=2020-01-01&to=2999-01-01").body().split("class=\"day-row\"", -1))
                .as("the last 366 days, none to come").hasSize(367);
    }
}
