package com.javaboard.service.analytics.google;

import com.javaboard.service.google.GoogleServiceAccount;
import com.javaboard.service.web.WholeAnswer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The Google Analytics Data API (v1beta) with a service account's key file ({@code JAVABOARD_GA_CREDENTIALS_FILE}),
 * read-only. The file is read when it is first needed and again until it is there and right, so a file put right does not
 * need a restart. Each failure becomes a {@link GoogleAnalyticsRefusal} in plain words; Google's own text is not passed on.
 */
@Component
public class GoogleAnalyticsApi {

    static final String SCOPE = "https://www.googleapis.com/auth/analytics.readonly";
    /** Google's limit of reports in one request. */
    static final int BATCH = 5;
    private static final Logger log = LoggerFactory.getLogger(GoogleAnalyticsApi.class);
    private static final Duration LIMIT = Duration.ofSeconds(15);
    private static final int MAX_BYTES = 4 * 1024 * 1024;

    private final JsonMapper json = JsonMapper.builder().build();
    private final HttpClient client = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER)
            .connectTimeout(Duration.ofSeconds(5)).build();
    private final String keyFile;
    private final String apiBase;
    private volatile GoogleServiceAccount account;

    /** {@code apiBase}: another address only in tests. */
    public GoogleAnalyticsApi(@Value("${javaboard.analytics.google.credentials-file:}") String keyFile,
                              @Value("${javaboard.analytics.google.api-base:https://analyticsdata.googleapis.com}") String apiBase) {
        this.keyFile = keyFile == null ? "" : keyFile.strip();
        this.apiBase = apiBase;
    }

    /** Whether the server names a key file, readable or not. */
    public boolean keyNamed() {
        return !keyFile.isEmpty();
    }

    /** The account of the key file; empty when none is named or it cannot be read. */
    public Optional<GoogleServiceAccount> account() {
        if (account == null && keyNamed()) {
            try {
                account = new GoogleServiceAccount(Path.of(keyFile), SCOPE, Clock.systemUTC());
            } catch (IOException | GeneralSecurityException | RuntimeException e) {
                // Only the kind: a parser's message may quote the file.
                log.warn("The Google Analytics key file (JAVABOARD_GA_CREDENTIALS_FILE) cannot be read: {}", e.getClass().getSimpleName());
            }
        }
        return Optional.ofNullable(account);
    }

    /** The answers to these reports (at most {@link #BATCH}) of a property, in their order. */
    List<JsonNode> reports(String property, List<Map<String, Object>> requests) {
        var signedIn = account().orElseThrow(() -> new GoogleAnalyticsRefusal("서버의 열쇠 파일을 읽지 못했습니다."));
        try {
            var response = WholeAnswer.of(client, HttpRequest.newBuilder(URI.create(apiBase + "/v1beta/properties/" + property
                            + ":batchRunReports")).timeout(LIMIT)
                    .header("Authorization", "Bearer " + signedIn.accessToken())
                    .header("Content-Type", "application/json; charset=UTF-8")
                    .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(Map.of("requests", requests)))).build(),
                    HttpResponse.BodyHandlers.limiting(HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8), MAX_BYTES), LIMIT);
            if (response.statusCode() != 200) {
                throw refused(response.statusCode(), response.body(), signedIn);
            }
            var reports = json.readTree(response.body()).path("reports");
            if (reports.size() != requests.size()) {
                throw new IOException("not every report was answered");
            }
            return List.copyOf(reports.values());
        } catch (GoogleServiceAccount.KeyRefused e) {
            throw new GoogleAnalyticsRefusal("구글이 열쇠 파일을 받지 않았습니다. 구글 클라우드에서 지운 열쇠이거나 서버 시각이 틀렸습니다.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw noAnswer(e);
        } catch (IOException | GeneralSecurityException | tools.jackson.core.JacksonException e) {
            throw noAnswer(e);
        }
    }

    private static GoogleAnalyticsRefusal noAnswer(Exception e) {
        log.warn("Google Analytics did not answer: {}", e.getClass().getSimpleName());
        return new GoogleAnalyticsRefusal("구글에서 답을 받지 못했습니다. 잠시 뒤 다시 해 보세요.");
    }

    private static GoogleAnalyticsRefusal refused(int status, String body, GoogleServiceAccount account) {
        log.warn("Google Analytics refused a report: HTTP {}", status);
        if (status == 401) {
            account.forgetToken();
        }
        return new GoogleAnalyticsRefusal(switch (status) {
            case 403 -> body.contains("SERVICE_DISABLED")
                    ? "구글 클라우드에서 Google Analytics Data API를 아직 켜지 않았습니다. 방금 켰다면 몇 분 뒤 다시 해 보세요."
                    : "이 속성을 볼 권한이 없습니다. 속성 ID가 맞는지, " + account.email() + " 주소를 그 속성에 뷰어로 더했는지 확인하세요.";
            case 400, 404 -> "이 속성 ID를 구글이 모릅니다. 숫자를 다시 확인하세요.";
            case 429 -> "오늘 구글에 물어볼 수 있는 횟수를 다 썼습니다. 나중에 다시 해 보세요.";
            default -> "구글에서 답을 받지 못했습니다. 잠시 뒤 다시 해 보세요.";
        });
    }
}
