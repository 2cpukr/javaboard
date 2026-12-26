package com.javaboard.security;

import com.javaboard.support.WebIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;

import java.io.ByteArrayInputStream;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The request body size limit ({@link RequestBodySizeLimit}): a body larger than the ceiling is refused with 413
 * before it is read, whether it declares the size or not, so a bot cannot fill the heap with a few large requests.
 * Multipart uploads (their own ceilings) and the admin area are left alone. The MCP endpoint reads the raw body, so
 * it is where this is checked; it answers 404 while MCP is off, which still shows a small body passed the filter.
 */
class RequestBodySizeLimitTest extends WebIntegrationTest {

    private static final String MCP = "/mcp/guest";

    private byte[] body(int bytes) {
        var json = new byte[bytes];
        java.util.Arrays.fill(json, (byte) 'a');
        return json;
    }

    @Test
    void aBodyThatDeclaresMoreThanTheCeilingIsRefused() throws Exception {
        try (var client = HttpClient.newHttpClient()) {
            var response = client.send(request(MCP)
                    .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                    .POST(HttpRequest.BodyPublishers.ofByteArray(body(3 * 1024 * 1024)))
                    .build(), HttpResponse.BodyHandlers.ofString());
            assertThat(response.statusCode()).isEqualTo(413);
            assertThat(response.body()).contains(RequestBodySizeLimit.TOO_LARGE);
        }
    }

    @Test
    void aBodyThatDoesNotDeclareItsLengthIsRefusedOnceItRunsPastTheCeiling() throws Exception {
        try (var client = HttpClient.newHttpClient()) {
            // ofInputStream has no known length, so the client sends it chunked: the capped stream stops it.
            var response = client.send(request(MCP)
                    .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                    .POST(HttpRequest.BodyPublishers.ofInputStream(() -> new ByteArrayInputStream(body(3 * 1024 * 1024))))
                    .build(), HttpResponse.BodyHandlers.ofString());
            assertThat(response.statusCode()).isEqualTo(413);
        }
    }

    @Test
    void aSmallBodyPassesThroughTheFilter() throws Exception {
        try (var client = HttpClient.newHttpClient()) {
            var response = client.send(request(MCP)
                    .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                    .POST(HttpRequest.BodyPublishers.ofString("{}"))
                    .build(), HttpResponse.BodyHandlers.ofString());
            // MCP is off by default, so the endpoint answers 404 — not 413: a small body was not refused.
            assertThat(response.statusCode()).isEqualTo(404);
        }
    }

    @Test
    void multipartUploadsAndTheAdminAreaAreLeftAlone() {
        var filter = new RequestBodySizeLimit(null, RequestBodySizeLimit.DEFAULT_MAX_BYTES);
        assertThat(skipped(filter, "/boards/free/images", "multipart/form-data; boundary=x")).isTrue();
        assertThat(skipped(filter, "/api/admin/settings", MediaType.APPLICATION_JSON_VALUE)).isTrue();
        assertThat(skipped(filter, "/admin/settings", MediaType.APPLICATION_JSON_VALUE)).isTrue();
        assertThat(skipped(filter, MCP, MediaType.APPLICATION_JSON_VALUE)).isFalse();
        assertThat(skipped(filter, "/api/v1/auth/login", MediaType.APPLICATION_JSON_VALUE)).isFalse();
    }

    private static boolean skipped(RequestBodySizeLimit filter, String path, String contentType) {
        var request = new MockHttpServletRequest("POST", path);
        request.setContentType(contentType);
        return filter.shouldNotFilter(request);
    }
}
