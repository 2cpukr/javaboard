package com.javaboard.controller.admin.analytics;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.domain.analytics.AppDailyScreen;
import com.javaboard.domain.analytics.AppDailyTraffic;
import com.javaboard.domain.analytics.AppVisitLog;
import com.javaboard.repository.analytics.AppDailyScreenRepository;
import com.javaboard.repository.analytics.AppDailyTrafficRepository;
import com.javaboard.repository.analytics.AppVisitLogRepository;
import com.javaboard.service.analytics.AppTrafficCounter;
import com.javaboard.service.analytics.AppUseCounter;
import com.javaboard.service.presence.AppScreen;
import com.javaboard.service.visitor.AppPlatform;
import com.javaboard.service.visitor.SeenToday;
import com.javaboard.support.WebIntegrationTest;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.test.util.ReflectionTestUtils;

import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.util.Locale;

import static com.javaboard.support.TextOrder.inOrder;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * App statistics: each person counts once a day for each platform they use the app on, every screen they open counts,
 * nothing tells who opened what, and administrators read both for a period on /admin/app-traffic.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AppUseTest extends WebIntegrationTest {

    private static final String PASSWORD = "AppUse!pass1";

    @Autowired
    private AppDailyTrafficRepository traffic;

    @Autowired
    private AppDailyScreenRepository screens;

    @Autowired
    private AppVisitLogRepository visits;

    @Autowired
    private AppUseCounter counter;

    @Autowired
    private AppTrafficCounter trafficCounter;

    @Autowired
    private StorageTimeZone storageTimeZone;

    @BeforeAll
    void seed() {
        menuAdmin("appuse-admin", PASSWORD);
        members().member("appuse-member", PASSWORD, "앱통계회원");
    }

    private LocalDate today() {
        return LocalDate.now(storageTimeZone.zone());
    }

    private void app(String path, String token, String platform) throws Exception {
        var request = request(path).setHeader(HttpHeaders.USER_AGENT, "Dart/3.10 (dart:io)").header(AppPlatform.HEADER, platform);
        if (token != null) {
            request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        }
        HttpClient.newHttpClient().send(request.GET().build(), HttpResponse.BodyHandlers.discarding());
    }

    private long visitors(AppPlatform platform) {
        trafficCounter.flush();
        return traffic.findByStatDateBetween(today(), today()).stream().filter(row -> row.getPlatform().equals(platform.id()))
                .mapToLong(AppDailyTraffic::getVisitorCount).sum();
    }

    private long views(AppScreen screen, AppPlatform platform) {
        counter.flush();
        return screens.viewsByScreen(today(), today()).stream()
                .filter(row -> row.screen().equals(screen.name()) && row.platform().equals(platform.id()))
                .mapToLong(AppDailyScreenRepository.ScreenViews::views).sum();
    }

    @Test
    void aPersonCountsOnceADayOnEachPlatform() throws Exception {
        var token = appToken("appuse-member", PASSWORD);
        long ios = visitors(AppPlatform.IOS);
        long android = visitors(AppPlatform.ANDROID);
        app("/api/v1/home", token, "ios");
        app("/api/v1/notifications", token, "ios");
        app("/api/v1/home", token, "android");
        assertThat(visitors(AppPlatform.IOS)).isEqualTo(ios + 1);
        assertThat(visitors(AppPlatform.ANDROID)).isEqualTo(android + 1);

        // Another server, or this one started again, remembers nobody; the database does.
        ReflectionTestUtils.setField(counter, "counted", new SeenToday(1000));
        app("/api/v1/home", token, "ios");
        assertThat(visitors(AppPlatform.IOS)).isEqualTo(ios + 1);
        assertThat(jdbcTemplate.queryForList("SELECT * FROM app_visit_logs")).isNotEmpty().allSatisfy(row ->
                assertThat(row.keySet()).map(column -> column.toLowerCase(Locale.ROOT))
                        .containsExactlyInAnyOrder("id", "visit_date", "platform", "visitor_key"));
    }

    @Test
    void openedScreensCountButNotWhatFillsThem() throws Exception {
        long home = views(AppScreen.HOME, AppPlatform.IOS);
        long list = views(AppScreen.BOARD, AppPlatform.IOS);
        long search = views(AppScreen.SEARCH, AppPlatform.IOS);
        app("/api/v1/home", null, "ios");
        app("/api/v1/home", null, "ios");
        app("/api/v1/app", null, "ios"); // settings
        app("/api/v1/boards/appuse-none/articles?page=1", null, "ios");
        app("/api/v1/boards/appuse-none/articles?page=2", null, "ios"); // scrolling on
        app("/api/v1/boards/appuse-none/articles", null, "ios"); // a favourite board on the first screen
        app("/api/v1/search?q=apple", null, "ios");
        assertThat(views(AppScreen.HOME, AppPlatform.IOS)).isEqualTo(home + 2);
        assertThat(views(AppScreen.BOARD, AppPlatform.IOS)).isEqualTo(list + 1);
        assertThat(views(AppScreen.SEARCH, AppPlatform.IOS)).isEqualTo(search + 1);
    }

    @Test
    void theKeysOfPastDaysGo() {
        visits.save(new AppVisitLog(today().minusDays(2), "ios", "a".repeat(64)));
        visits.save(new AppVisitLog(today().minusDays(1), "ios", "b".repeat(64)));
        counter.removeOldVisits();
        assertThat(jdbcTemplate.queryForList("SELECT visitor_key FROM app_visit_logs", String.class))
                .contains("b".repeat(64)).doesNotContain("a".repeat(64));
    }

    @Test
    void thePageShowsVisitorsAndScreensOfAPeriod() throws Exception {
        traffic.save(new AppDailyTraffic(LocalDate.of(2021, 3, 2), "android", 1, 1, 30));
        traffic.save(new AppDailyTraffic(LocalDate.of(2021, 3, 2), "ios", 1, 1, 10));
        traffic.save(new AppDailyTraffic(LocalDate.of(2021, 3, 3), "ios", 1, 1, 20));
        screens.save(new AppDailyScreen(LocalDate.of(2021, 3, 2), "android", "HOME", 100));
        screens.save(new AppDailyScreen(LocalDate.of(2021, 3, 2), "android", "ARTICLE", 1500));
        screens.save(new AppDailyScreen(LocalDate.of(2021, 3, 3), "ios", "ARTICLE", 500));
        screens.save(new AppDailyScreen(LocalDate.of(2021, 3, 9), "ios", "SEARCH", 9999));
        var admin = browser();
        login(admin, "appuse-admin", PASSWORD);

        var body = get(admin, "/admin/app-traffic?from=2021-03-01&to=2021-03-03").body();
        assertThat(body).contains("<title>앱 통계 | Javaboard</title>",
                "<title>2021-03-02 안드로이드 30, 아이폰 10</title>", "<title>2021-03-02 안드로이드 1,600, 아이폰 0</title>")
                .doesNotContain("9,999", ">검색</th>");
        assertThat(body.split("class=\"day-row\"", -1)).hasSize(4);
        // The average starts at the first day with visitors: 60 over two days.
        assertThat(body).satisfies(inOrder("aria-current=\"page\"", ">방문자와 화면</a>", ">트래픽</a>",
                "id=\"average-visitors\"", ">30명<", ">50%<", ">50%<", "id=\"total-views\"", ">2,100<", ">76%<", ">24%<",
                "많이 본 화면", ">게시글 보기<", ">1,500<", ">500<", ">2,000<", ">첫 화면<", ">100<", ">0<", ">100<",
                "2021-03-01 ~ 2021-03-03 일별", ">2021-03-02<", ">30<", ">10<", ">40<", ">1,600<", ">0<", ">1,600<",
                "class=\"total-row\"", ">30<", ">30<", ">60<", ">1,600<", ">500<", ">2,100<"));

        assertThat(get(admin, "/admin/app-traffic?from=2019-01-01&to=2019-01-02").body())
                .contains("이 기간에는 기록이 없습니다.").doesNotContain("많이 본 화면");
    }
}
