package com.javaboard.service.analytics.google;

import com.javaboard.dto.analytics.GoogleAnalyticsProperty;
import com.javaboard.service.web.WholeAnswer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Google Analytics as the connected account sees it ({@link GoogleAnalyticsAccount}), read-only: reports of a property
 * (Data API v1beta) and the properties there are (Admin API v1beta). Each failure becomes a {@link GoogleAnalyticsRefusal}
 * in plain words; Google's own text is not passed on.
 */
@Component
public class GoogleAnalyticsApi {

    /** Google's limit of reports in one request. */
    static final int BATCH = 5;
    /** Pages of 200 accounts, each with its properties. */
    private static final int MAX_PAGES = 5;
    private static final Logger log = LoggerFactory.getLogger(GoogleAnalyticsApi.class);
    private static final Duration LIMIT = Duration.ofSeconds(15);
    private static final int MAX_BYTES = 4 * 1024 * 1024;

    private final JsonMapper json = JsonMapper.builder().build();
    private final HttpClient client = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER)
            .connectTimeout(Duration.ofSeconds(5)).build();
    private final GoogleAnalyticsAccount account;
    private final String apiBase;
    private final String adminApiBase;

    /** {@code apiBase} and {@code adminApiBase}: other addresses only in tests. */
    public GoogleAnalyticsApi(GoogleAnalyticsAccount account,
                              @Value("${javaboard.analytics.google.api-base:https://analyticsdata.googleapis.com}") String apiBase,
                              @Value("${javaboard.analytics.google.admin-api-base:https://analyticsadmin.googleapis.com}") String adminApiBase) {
        this.account = account;
        this.apiBase = apiBase;
        this.adminApiBase = adminApiBase;
    }

    /** The answers to these reports (at most {@link #BATCH}) of a property, in their order. */
    List<JsonNode> reports(String property, List<Map<String, Object>> requests) {
        var reports = ask("Google Analytics Data API", HttpRequest.newBuilder(URI.create(apiBase + "/v1beta/properties/" + property
                        + ":batchRunReports")).header("Content-Type", "application/json; charset=UTF-8")
                .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(Map.of("requests", requests))))).path("reports");
        if (reports.size() != requests.size()) {
            throw noAnswer("not every report was answered");
        }
        return List.copyOf(reports.values());
    }

    /** The properties the account may view, in Google's order. */
    List<GoogleAnalyticsProperty> properties() {
        var found = new ArrayList<GoogleAnalyticsProperty>();
        var next = "";
        for (int page = 0; page < MAX_PAGES && (page == 0 || !next.isEmpty()); page++) {
            var answer = ask("Google Analytics Admin API", HttpRequest.newBuilder(URI.create(adminApiBase
                    + "/v1beta/accountSummaries?pageSize=200&pageToken=" + URLEncoder.encode(next, StandardCharsets.UTF_8))).GET());
            for (var of : answer.path("accountSummaries")) {
                for (var property : of.path("propertySummaries")) {
                    var id = property.path("property").asString("").replace("properties/", "");
                    found.add(new GoogleAnalyticsProperty(id, property.path("displayName").asString(id)));
                }
            }
            next = answer.path("nextPageToken").asString("");
        }
        return List.copyOf(found);
    }

    private JsonNode ask(String api, HttpRequest.Builder request) {
        try {
            var response = WholeAnswer.of(client, request.timeout(LIMIT).header("Authorization", "Bearer " + account.accessToken()).build(),
                    HttpResponse.BodyHandlers.limiting(HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8), MAX_BYTES), LIMIT);
            if (response.statusCode() != 200) {
                throw refused(api, response.statusCode(), response.body());
            }
            return json.readTree(response.body());
        } catch (GoogleOAuthApp.Refused e) {
            log.warn("Google no longer takes the connected Analytics account: {}", e.getMessage());
            throw new GoogleAnalyticsRefusal.Disconnected();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw noAnswer("interrupted");
        } catch (IOException | JacksonException e) {
            throw noAnswer(e.getClass().getSimpleName());
        }
    }

    private static GoogleAnalyticsRefusal noAnswer(String why) {
        log.warn("Google Analytics did not answer: {}", why);
        return new GoogleAnalyticsRefusal("구글에서 답을 받지 못했습니다. 잠시 뒤 다시 해 보세요.");
    }

    private GoogleAnalyticsRefusal refused(String api, int status, String body) {
        log.warn("{} refused: HTTP {}", api, status);
        if (status == 401) {
            account.forgetToken();
        }
        return new GoogleAnalyticsRefusal(switch (status) {
            case 403 -> body.contains("SERVICE_DISABLED")
                    ? "구글 클라우드에서 " + api + "를 아직 켜지 않았습니다. 방금 켰다면 몇 분 뒤 다시 해 보세요."
                    : "연결한 구글 계정이 이 속성을 볼 권한이 없습니다. 다른 사이트를 고르거나, 볼 수 있는 계정으로 연결하세요.";
            case 400, 404 -> "이 속성 ID를 구글이 모릅니다. 사이트를 다시 고르세요.";
            case 429 -> "오늘 구글에 물어볼 수 있는 횟수를 다 썼습니다. 나중에 다시 해 보세요.";
            default -> "구글에서 답을 받지 못했습니다. 잠시 뒤 다시 해 보세요.";
        });
    }
}
