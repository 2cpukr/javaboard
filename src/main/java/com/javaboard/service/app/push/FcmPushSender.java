package com.javaboard.service.app.push;

import com.javaboard.service.google.GoogleServiceAccount;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.time.Clock;
import java.time.Duration;
import java.util.Map;

/**
 * Firebase Cloud Messaging (HTTP v1 API) with a service account key file from the Firebase console
 * ({@code JAVABOARD_FCM_CREDENTIALS_FILE}, {@link GoogleServiceAccount}): sends each message to
 * {@code /v1/projects/<project>/messages:send}.
 */
public class FcmPushSender implements AppPushSender {

    static final String SCOPE = "https://www.googleapis.com/auth/firebase.messaging";
    private static final Logger log = LoggerFactory.getLogger(FcmPushSender.class);

    private final JsonMapper json = JsonMapper.builder().build();
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final GoogleServiceAccount account;
    private final URI sendUri;

    /** {@code apiBase} is {@code https://fcm.googleapis.com} (another address only in tests). */
    public FcmPushSender(Path credentialsFile, String apiBase, Clock clock) throws IOException, GeneralSecurityException {
        this.account = new GoogleServiceAccount(credentialsFile, SCOPE, clock);
        this.sendUri = URI.create(apiBase + "/v1/projects/" + URLEncoder.encode(account.projectId(), StandardCharsets.UTF_8)
                + "/messages:send");
    }

    @Override
    public boolean configured() {
        return true;
    }

    @Override
    public Result send(String token, String title, String text, Map<String, String> data) {
        try {
            var message = json.createObjectNode();
            var body = message.putObject("message");
            body.put("token", token);
            body.putObject("notification").put("title", title).put("body", text);
            var fields = body.putObject("data");
            data.forEach((name, value) -> {
                if (value != null) {
                    fields.put(name, value);
                }
            });
            var response = client.send(HttpRequest.newBuilder(sendUri).timeout(Duration.ofSeconds(10))
                    .header("Authorization", "Bearer " + account.accessToken())
                    .header("Content-Type", "application/json; charset=UTF-8")
                    .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(message))).build(),
                    HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 200) {
                return Result.SENT;
            }
            if (response.statusCode() == 404 || response.body().contains("UNREGISTERED")) {
                return Result.GONE;
            }
            if (response.statusCode() == 401) {
                account.forgetToken();
            }
            log.warn("FCM refused a push message: HTTP {}", response.statusCode());
            return Result.FAILED;
        } catch (IOException | GeneralSecurityException | RuntimeException e) {
            log.warn("Could not send a push message: {}", e.toString());
            return Result.FAILED;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Result.FAILED;
        }
    }
}
