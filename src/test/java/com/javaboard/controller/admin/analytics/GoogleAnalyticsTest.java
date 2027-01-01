package com.javaboard.controller.admin.analytics;

import com.javaboard.service.analytics.SiteAnalytics;
import com.javaboard.support.FakeAnalyticsServer;
import com.javaboard.support.WebIntegrationTest;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static com.javaboard.support.TextOrder.inOrder;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * The Google Analytics screen against a stand-in for Google: what is shown of the numbers, that they are kept, what is
 * said when Google refuses, how an administrator connects and disconnects a Google account, and that a property is saved
 * only once Google has shown it.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class GoogleAnalyticsTest extends WebIntegrationTest {

    private static final String ADMIN = "ganalytics-admin";
    private static final String PASSWORD = "Ganalytics!pass1";
    private static final String PAGE = "/admin/google-analytics";
    private static final String PROPERTY = "/api/admin/google-analytics/property";
    private static final String CONNECTION = "/api/admin/google-analytics/connection";
    private static final FakeAnalyticsServer GOOGLE = new FakeAnalyticsServer();

    private HttpClient admin;

    @DynamicPropertySource
    static void google(DynamicPropertyRegistry registry) {
        GOOGLE.register(registry);
    }

    @BeforeAll
    void seed() throws Exception {
        menuAdmin(ADMIN, PASSWORD);
        admin = browser();
        login(admin, ADMIN, PASSWORD);
    }

    /** Connected anew, so nothing kept from another test is shown. */
    @BeforeEach
    void connectAnew() throws Exception {
        GOOGLE.answerAgain();
        GOOGLE.takeBack(false);
        GOOGLE.propertyName = "내 <b>사이트</b>";
        GOOGLE.allow("openid " + FakeAnalyticsServer.SCOPE);
        disconnect();
        assertThat(comeBack(leave())).isEqualTo(PAGE);
        siteSettings().set(SiteAnalytics.PROPERTY_KEY, "");
        GOOGLE.batches.clear();
        GOOGLE.tokens.clear();
        GOOGLE.revoked.clear();
    }

    /** Presses "구글 계정으로 연결" and allows it at Google; the address Google sends the browser back to. */
    private URI leave() throws Exception {
        var answer = change("POST");
        assertThat(answer.statusCode()).isEqualTo(200);
        var consent = JsonPath.parse(answer.body()).read("$.url", String.class);
        var back = send(HttpRequest.newBuilder(URI.create(consent)).GET());
        return URI.create(back.headers().firstValue("Location").orElseThrow());
    }

    /** Follows that address in the administrator's browser; where the site then goes. */
    private String comeBack(URI back) throws Exception {
        var answer = get(admin, back.getPath() + "?" + back.getRawQuery());
        assertThat(answer.statusCode()).isEqualTo(302);
        return answer.headers().firstValue("Location").orElseThrow().replaceFirst("^http://localhost:\\d+", "");
    }

    private HttpResponse<String> disconnect() throws Exception {
        return change("DELETE");
    }

    private HttpResponse<String> change(String method) throws Exception {
        return admin.send(request(CONNECTION).header("X-XSRF-TOKEN", xsrfToken(admin))
                .method(method, HttpRequest.BodyPublishers.noBody()).build(), HttpResponse.BodyHandlers.ofString());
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
        assertThat(GOOGLE.tokens).as("one access token for all").hasSize(1);
        // A period that is not offered is the usual one.
        assertThat(page("?days=3650")).contains("지난 28일");
    }

    @Test
    void aRefusalIsToldInPlainWords() throws Exception {
        siteSettings().set(SiteAnalytics.PROPERTY_KEY, FakeAnalyticsServer.PROPERTY);
        GOOGLE.failWith(403, "{\"error\":{\"status\":\"PERMISSION_DENIED\",\"details\":[{\"reason\":\"SERVICE_DISABLED\"}]}}");
        assertThat(page("")).contains("숫자를 가져오지 못했습니다", "Google Analytics Data API를 아직 켜지 않았습니다", "볼 사이트 고르기");
        GOOGLE.failWith(429, "{}");
        assertThat(page("")).contains("횟수를 다 썼습니다");
        GOOGLE.failWith(200, "not json");
        assertThat(page("")).contains("구글에서 답을 받지 못했습니다").doesNotContain("not json");
        GOOGLE.answerAgain();
        assertThat(page("")).contains(">24,000<");
    }

    @Test
    void aPropertyIsPickedFromTheAccountsListAndSavedOnlyOnceGoogleHasShownIt() throws Exception {
        assertThat(page("")).satisfies(inOrder("볼 사이트를 고르세요", "id=\"step-connect\"", "step-done", FakeAnalyticsServer.EMAIL,
                "id=\"step-property\"", "value=\"123456789\"", "내 &lt;b&gt;사이트&lt;/b&gt;", "value=\"555555555\"", "개인 블로그"));
        assertThat(connect("G-ABCD1234").body()).contains("G-로 시작하는 측정 ID가 아니라");
        assertThat(connect("555555555").body()).contains("이 속성을 볼 권한이 없습니다");
        assertThat(connect("").statusCode()).isEqualTo(400);
        assertThat(stored()).isEmpty();

        assertThat(connect(" properties/" + FakeAnalyticsServer.PROPERTY + " ").statusCode()).isEqualTo(204);
        assertThat(stored()).isEqualTo(FakeAnalyticsServer.PROPERTY);
        assertThat(lastAudit("SITE_SETTING_UPDATE").toString()).contains(SiteAnalytics.PROPERTY_KEY).doesNotContain(FakeAnalyticsServer.PROPERTY);
        assertThat(page("")).satisfies(inOrder(">24,000<", "id=\"connection\"", "myname@gmail.com 계정의 &#39;내 &lt;b&gt;사이트&lt;/b&gt;&#39; 통계를", "choose=true", "연결 끊기"));
        // Another one may be chosen, with the present one marked.
        assertThat(page("?choose=true")).satisfies(inOrder("볼 사이트를 고르세요", "value=\"123456789\" checked", "개인 블로그")).doesNotContain(">24,000<");
    }

    /** Only reading is asked for, and the token is of no use in the database and nowhere on the screen or in the records. */
    @Test
    void theStoredTokenIsSealedAndOnlyReadingIsAskedFor() throws Exception {
        assertThat(GOOGLE.consents.getLast()).containsEntry("scope", "openid email " + FakeAnalyticsServer.SCOPE)
                .containsEntry("access_type", "offline").containsEntry("response_type", "code")
                .hasEntrySatisfying("redirect_uri", uri -> assertThat(uri).endsWith("/admin/google-analytics/callback"));
        var token = jdbcTemplate.queryForObject("SELECT refresh_token FROM google_analytics_connections", String.class);
        assertThat(token).startsWith("v1:").doesNotContain("fake");
        assertThat(page("")).doesNotContain(token, FakeAnalyticsServer.REFRESH_TOKEN, FakeAnalyticsServer.SECRET);
        assertThat(lastAudit("GOOGLE_ANALYTICS_CONNECT").toString()).doesNotContain(FakeAnalyticsServer.EMAIL, "fake");
    }

    @Test
    void disconnectingForgetsTheAccountHereAndAtGoogle() throws Exception {
        connect(FakeAnalyticsServer.PROPERTY);
        assertThat(page("")).contains(">24,000<");
        assertThat(disconnect().body()).contains("\"told\":true");
        assertThat(GOOGLE.revoked).containsExactly(FakeAnalyticsServer.REFRESH_TOKEN);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM google_analytics_connections", Long.class)).isZero();
        assertThat(stored()).isEmpty();
        assertThat(lastAudit("GOOGLE_ANALYTICS_DISCONNECT").toString()).doesNotContain(FakeAnalyticsServer.EMAIL);
        assertThat(page("")).contains("아직 연결되지 않았습니다", "id=\"connect\"").doesNotContain("step-property", FakeAnalyticsServer.EMAIL, ">24,000<");
    }

    /** A link made by someone else, or used twice, connects nothing: the administrator would read a stranger's numbers. */
    @Test
    void onlyTheBrowserThatLeftFinishesTheConnectionOnce() throws Exception {
        disconnect();
        assertThat(comeBack(URI.create(PAGE + "/callback?code=" + FakeAnalyticsServer.CODE + "&state=x"))).isEqualTo(PAGE + "?outcome=EXPIRED");
        var back = leave();
        assertThat(comeBack(URI.create(PAGE + "/callback?code=" + FakeAnalyticsServer.CODE + "&state=x"))).isEqualTo(PAGE + "?outcome=EXPIRED");
        assertThat(comeBack(back)).as("a wrong answer ends the trip").isEqualTo(PAGE + "?outcome=EXPIRED");
        assertThat(GOOGLE.tokens).isEmpty();
        assertThat(page("?outcome=EXPIRED")).contains("연결하는 시간이 지났거나");
        assertThat(page("?outcome=%3Cb%3E")).doesNotContain("connect-problem");
    }

    @Test
    void whatWasNotAllowedIsToldAndNothingIsConnected() throws Exception {
        disconnect();
        var back = leave();
        assertThat(comeBack(URI.create(back.getPath() + "?error=access_denied&state=" + back.getRawQuery().replaceFirst(".*state=", ""))))
                .isEqualTo(PAGE + "?outcome=DENIED");
        GOOGLE.allow("openid");
        assertThat(comeBack(leave())).isEqualTo(PAGE + "?outcome=NOT_ALLOWED");
        assertThat(page("?outcome=NOT_ALLOWED")).contains("애널리틱스를 보는 권한이 빠져", "id=\"connect\"");
        back = leave();
        GOOGLE.takeBack(true);
        assertThat(comeBack(back)).isEqualTo(PAGE + "?outcome=FAILED");
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM google_analytics_connections", Long.class)).isZero();
    }

    /** Taken back at Google: the screen asks to connect again, and then shows the same property without choosing it anew. */
    @Test
    void aConnectionEndedAtGoogleIsConnectedAgain() throws Exception {
        siteSettings().set(SiteAnalytics.PROPERTY_KEY, FakeAnalyticsServer.PROPERTY);
        GOOGLE.takeBack(true);
        assertThat(page("")).contains("숫자를 가져오지 못했습니다", "연결이 끊겼습니다", "id=\"connect\"").doesNotContain("step-property");
        GOOGLE.takeBack(false);
        assertThat(comeBack(leave())).isEqualTo(PAGE);
        assertThat(page("")).contains(">24,000<");
    }
}
