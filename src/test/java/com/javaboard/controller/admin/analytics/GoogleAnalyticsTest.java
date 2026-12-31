package com.javaboard.controller.admin.analytics;

import com.javaboard.service.analytics.SiteAnalytics;
import com.javaboard.support.FakeAnalyticsServer;
import com.javaboard.support.WebIntegrationTest;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.net.http.HttpClient;
import java.net.http.HttpResponse;

import static com.javaboard.support.TextOrder.inOrder;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * The Google Analytics screen against a stand-in for Google: what is shown of the numbers, that they are kept, what is
 * said when Google refuses, and that a property is saved only once Google has shown it.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class GoogleAnalyticsTest extends WebIntegrationTest {

    private static final String ADMIN = "ganalytics-admin";
    private static final String PASSWORD = "Ganalytics!pass1";
    private static final String PAGE = "/admin/google-analytics";
    private static final String PROPERTY = "/api/admin/google-analytics/property";
    private static final FakeAnalyticsServer GOOGLE = new FakeAnalyticsServer();

    private HttpClient admin;

    @DynamicPropertySource
    static void google(DynamicPropertyRegistry registry) {
        registry.add("javaboard.analytics.google.credentials-file", () -> GOOGLE.credentials().toString());
        registry.add("javaboard.analytics.google.api-base", GOOGLE::baseUrl);
    }

    @BeforeAll
    void seed() throws Exception {
        menuAdmin(ADMIN, PASSWORD);
        admin = browser();
        login(admin, ADMIN, PASSWORD);
    }

    /** A property of its own first, so nothing kept from another test is shown. */
    @BeforeEach
    void forget() throws Exception {
        GOOGLE.answerAgain();
        siteSettings().set(SiteAnalytics.PROPERTY_KEY, "999999999");
        page("");
        siteSettings().set(SiteAnalytics.PROPERTY_KEY, "");
        GOOGLE.batches.clear();
    }

    @AfterAll
    static void stop() {
        GOOGLE.stop();
    }

    private String page(String query) throws Exception {
        var page = get(admin, PAGE + query);
        assertThat(page.statusCode()).isEqualTo(200);
        return page.body();
    }

    private HttpResponse<String> connect(String property) throws Exception {
        return sendJson("PUT", PROPERTY, ADMIN, PASSWORD, "{\"propertyId\":\"" + property + "\"}");
    }

    private String stored() {
        return jdbcTemplate.queryForObject("SELECT setting_value FROM site_settings WHERE setting_key = ?", String.class, SiteAnalytics.PROPERTY_KEY);
    }

    @Test
    void theNumbersAreShownInKoreanWords() throws Exception {
        siteSettings().set(SiteAnalytics.PROPERTY_KEY, FakeAnalyticsServer.PROPERTY);
        var body = page("");
        assertThat(body).contains("<title>구글 애널리틱스 | Javaboard</title>", "#/p123456789/reports").doesNotContain("id=\"problem\"");
        assertThat(body).satisfies(inOrder("aria-current=\"page\"", ">28일</a>",
                "id=\"visitors\"", ">24,000<", "앞선 28일보다", "▲ 8%", "id=\"new-visitors\"", ">9,840<", "▲ 12%",
                "id=\"views\"", ">96,400<", "▲ 5%", "id=\"stay\"", ">4분 18초<", "▼ 3%",
                "많이 본 글", "중고 서버 랙 처음 살 때 확인할 것</a>", ">자유게시판<", ">2,140<", ">3분 12초<",
                "NAS 전기 요금 &lt;b&gt;한 달&lt;/b&gt; 재 봤습니다</a>", ">글 9</a>", ">회원 게시판<", ">52초<",
                "id=\"sources\"", ">구글 검색<", ">38%<", ">직접 방문<", ">27%<", ">네이버 검색<", ">4,560<", ">19%<", ">다른 사이트 링크<", ">SNS<", ">그 밖<",
                "id=\"devices\"", ">휴대폰<", ">56%<", ">PC<", ">태블릿<", "id=\"browsers\"", ">크롬<", ">사파리<", ">삼성 인터넷<", ">엣지<", ">웨일<", ">그 밖<", ">360<",
                "id=\"regions\"", ">서울<", ">36%<", ">경기<", ">부산<", ">인천<", ">대구<", ">대전<", ">그 밖 국내<", ">3,120<", ">해외<", ">960<",
                "id=\"hours\"", ">월</th>", ">일</th>", "수요일 21시"));
        // A day without anyone is there as 0; an address that is not a post's of this site is not linked.
        assertThat(body.split("class=\"day-row\"", -1)).hasSize(29);
        assertThat(body).contains("방문자 0</title>", "href=\"/boards/free/101\"").doesNotContain("evil.example", "가짜");
    }

    @Test
    void whatWasReadIsKeptAndStaysWhenGoogleFails() throws Exception {
        siteSettings().set(SiteAnalytics.PROPERTY_KEY, FakeAnalyticsServer.PROPERTY);
        page("?days=7");
        page("?days=7");
        assertThat(GOOGLE.batches).as("two requests for a period, none for the second look").hasSize(2);
        assertThat(GOOGLE.batches).allSatisfy(batch -> assertThat(batch.path("requests").size()).as("Google's limit").isLessThanOrEqualTo(5));
        assertThat(GOOGLE.batches.getFirst().path("requests").get(0).path("dateRanges").toString())
                .contains("7daysAgo", "1daysAgo", "14daysAgo", "8daysAgo");
        assertThat(GOOGLE.assertions).as("one access token for all").hasSize(1);
        // A period that is not offered is the usual one.
        assertThat(page("?days=3650")).contains("지난 28일");
    }

    @Test
    void aRefusalIsToldInPlainWords() throws Exception {
        siteSettings().set(SiteAnalytics.PROPERTY_KEY, FakeAnalyticsServer.PROPERTY);
        GOOGLE.failWith(403, "{\"error\":{\"status\":\"PERMISSION_DENIED\",\"details\":[{\"reason\":\"SERVICE_DISABLED\"}]}}");
        assertThat(page("")).contains("숫자를 가져오지 못했습니다", "Google Analytics Data API를 아직 켜지 않았습니다", GOOGLE.email());
        GOOGLE.failWith(429, "{}");
        assertThat(page("")).contains("횟수를 다 썼습니다");
        GOOGLE.failWith(200, "not json");
        assertThat(page("")).contains("구글에서 답을 받지 못했습니다").doesNotContain("not json");
        GOOGLE.answerAgain();
        assertThat(page("")).contains(">24,000<");
    }

    @Test
    void aPropertyIsSavedOnlyOnceGoogleHasShownIt() throws Exception {
        assertThat(page("")).satisfies(inOrder("아직 연결되지 않았습니다", "id=\"step-key\"", "step-done", GOOGLE.email(), "id=\"step-property\""))
                .doesNotContain("private_key", "BEGIN");
        assertThat(connect("G-ABCD1234").body()).contains("G-로 시작하는 측정 ID가 아니라");
        assertThat(connect("555555555").body()).contains("이 속성을 볼 권한이 없습니다", GOOGLE.email());
        assertThat(connect("").statusCode()).isEqualTo(400);
        assertThat(stored()).isEmpty();

        assertThat(connect(" properties/" + FakeAnalyticsServer.PROPERTY + " ").statusCode()).isEqualTo(204);
        assertThat(stored()).isEqualTo(FakeAnalyticsServer.PROPERTY);
        assertThat(lastAudit("SITE_SETTING_UPDATE").toString()).contains(SiteAnalytics.PROPERTY_KEY).doesNotContain(FakeAnalyticsServer.PROPERTY);
        assertThat(page("")).contains(">24,000<");
    }
}
