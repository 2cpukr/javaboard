package com.javaboard.security;

import com.javaboard.support.WebIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** An admin screen saving after its sign-in ran out is told to sign in again; any other refusal stays a bare 403. */
class ExpiredAdminSessionTest extends WebIntegrationTest {

    private static final String PATH = "/api/admin/members/1/profile";

    @Test
    void savingWithAnEndedSessionAsksToSignInAgain() throws Exception {
        var response = put(PATH, endedSession());

        var problem = assertProblemAt(response, 401, PATH);
        assertThat(problem.read("$.detail", String.class)).isEqualTo(ExpiredAdminSessionHandler.DETAIL);
        assertThat(problem.read("$.signedOut", Boolean.class)).isTrue();
    }

    @Test
    void withoutASessionCookieItStaysForbidden() throws Exception {
        var response = put(PATH, null);

        assertProblemAt(response, 403, PATH);
        assertThat(response.body()).doesNotContain("signedOut");
    }

    @Test
    void outsideTheAdminApiItStaysForbidden() throws Exception {
        var response = put("/api/my/profile", endedSession());

        assertThat(response.statusCode()).isEqualTo(403);
        assertThat(response.body()).doesNotContain("signedOut");
    }

    @Test
    void theScreensOfferTheSignInLink() throws Exception {
        var script = Files.readString(Path.of("src/main/resources/static/admin/common-ui/api.js"));

        assertThat(script).contains("signedOut").contains("새 탭에서 다시 로그인하기").contains("logout$/, \"login\"");
    }

    private HttpResponse<String> put(String path, String cookie) throws Exception {
        var request = request(path).header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .PUT(HttpRequest.BodyPublishers.ofString("{}"));
        if (cookie != null) {
            request.header(HttpHeaders.COOKIE, cookie);
        }
        return send(request);
    }

    /** The cookie of a session the server no longer has (Spring Session sends its id base64-encoded). */
    private static String endedSession() {
        return "SESSION=" + Base64.getEncoder().encodeToString(UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8));
    }
}
