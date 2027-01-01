package com.javaboard.service.analytics.google;

import com.javaboard.domain.analytics.GoogleAnalyticsConnection;
import com.javaboard.dto.analytics.GoogleAnalyticsProperty;
import com.javaboard.security.SecretBox;
import com.javaboard.service.analytics.SiteAnalytics;
import com.javaboard.support.FakeAnalyticsServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** What the Google Analytics screen keeps, the account it reads with, and Google's names in Korean. */
class GoogleAnalyticsScreenTest {

    private final FakeAnalyticsServer google = new FakeAnalyticsServer();

    @AfterEach
    void stop() {
        google.stop();
    }

    /** The API with an account whose access token the stand-in takes. */
    private GoogleAnalyticsApi api() {
        var account = new GoogleAnalyticsAccount(new GoogleOAuthApp("", "", "", ""), null) {
            @Override
            String accessToken() {
                return "fake-access-token";
            }
        };
        return new GoogleAnalyticsApi(account, google.baseUrl(), google.baseUrl());
    }

    private GoogleAnalyticsScreen screen(Duration keep) {
        var api = api();
        return new GoogleAnalyticsScreen(null, null, api, new GoogleAnalyticsReader(api), null, keep);
    }

    @Test
    void theLastNumbersStayWithTheReasonWhenGoogleFailsLater() throws Exception {
        var screen = screen(Duration.ofMillis(1));
        var first = screen.numbers(FakeAnalyticsServer.PROPERTY, 28);
        assertThat(first.problem()).isNull();
        Thread.sleep(5);
        google.failWith(500, "");
        var second = screen.numbers(FakeAnalyticsServer.PROPERTY, 28);
        assertThat(second.view()).isSameAs(first.view());
        assertThat(second.problem()).contains("구글에서 답을 받지 못했습니다");
        // Another property never sees these numbers.
        assertThatThrownBy(() -> screen.numbers("555555555", 28)).isInstanceOf(GoogleAnalyticsRefusal.class);
    }

    @Test
    void aTokenSealedWithAnotherSecretAsksToConnectAgain() {
        var stored = new GoogleAnalyticsConnection("a@example.com", new SecretBox("old".getBytes(), "javaboard-google-analytics").seal("id", "token"));
        var connections = new GoogleAnalyticsConnections(null, null, null, null) {
            @Override
            public Optional<GoogleAnalyticsConnection> current() {
                return Optional.of(stored);
            }
        };
        var account = new GoogleAnalyticsAccount(new GoogleOAuthApp("id", "new", "", google.baseUrl()), connections);
        assertThatThrownBy(account::accessToken).isInstanceOf(GoogleAnalyticsRefusal.Disconnected.class);
        // Without the client nothing is connected, whatever is stored.
        assertThat(new GoogleAnalyticsAccount(new GoogleOAuthApp(" ", "", "", ""), connections).email()).isEmpty();
    }

    @Test
    void placesAndSourcesAreCalledByTheirKoreanNames() {
        assertThat(GoogleAnalyticsNames.region("KR", "Chungcheongbuk-do")).isEqualTo("충북");
        assertThat(GoogleAnalyticsNames.region("KR", "South Jeolla Province")).isEqualTo("전남");
        assertThat(GoogleAnalyticsNames.region("KR", "Gyeongsangnam-do")).isEqualTo("경남");
        assertThat(GoogleAnalyticsNames.region("KR", "Gwangju")).isEqualTo("광주");
        assertThat(GoogleAnalyticsNames.region("KR", "")).isEqualTo("그 밖 국내");
        assertThat(GoogleAnalyticsNames.region("US", "Georgia")).isEqualTo("해외");
        assertThat(GoogleAnalyticsNames.region("(not set)", "(not set)")).isEqualTo("알 수 없음");
        assertThat(GoogleAnalyticsNames.source("Organic Search", "bing")).isEqualTo("다른 검색");
        assertThat(GoogleAnalyticsNames.source("Email", "newsletter")).isEqualTo("그 밖");
        assertThat(GoogleAnalyticsReader.duration(59.6)).isEqualTo("1분 00초");
        assertThat(GoogleAnalyticsReader.duration(0)).isEqualTo("0초");
        assertThat(SiteAnalytics.requirePropertyId("123456789")).isEqualTo("123456789");
    }

    /** A new property has nobody yet: every part is there, empty. */
    @Test
    void aPropertyWithoutVisitorsIsEmptyNotBroken() throws Exception {
        var api = new GoogleAnalyticsApi(null, google.baseUrl(), google.baseUrl()) {
            @Override
            List<GoogleAnalyticsProperty> properties() {
                return List.of();
            }

            @Override
            List<JsonNode> reports(String property, List<Map<String, Object>> requests) {
                return requests.stream().map(asked -> (JsonNode) JsonMapper.builder().build().createObjectNode()).toList();
            }
        };
        var view = new GoogleAnalyticsReader(api).read("1", 7);
        assertThat(view.visitors().value()).isEqualTo("0");
        assertThat(view.visitors().change()).isNull();
        assertThat(view.byDay()).hasSize(7);
        assertThat(view.sources()).isEmpty();
        assertThat(view.week()).hasSize(7);
        assertThat(view.busiest()).isNull();
    }
}
