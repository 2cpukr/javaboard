package com.javaboard.controller.app;

import com.javaboard.support.SocialWebTest;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A linked SNS account signs in to the member's account, so linking from the app needs more than a sign-in of the app
 * (which may be stolen), and an address sent by somebody else must not link by being opened. Usernames start with "applink".
 */
class AppSocialLinkSecurityTest extends SocialWebTest {

    private static final String LINK = "/api/v1/me/social/naver/link";

    private String member(String username) throws Exception {
        var registered = appCall("POST", "/api/v1/auth/register", null, """
                {"username":"%s","password":"Member!pass1","passwordConfirm":"Member!pass1","nickname":"%s-nick",
                 "email":"%s@example.com","agreeTerms":true,"agreeCollection":true,"over14":true}"""
                .formatted(username, username, username));
        assertThat(registered.statusCode()).as(registered.body()).isEqualTo(201);
        return JsonPath.read(registered.body(), "$.tokens.accessToken");
    }

    @Test
    void theAppsSignInAloneNeitherLinksNorUnlinks() throws Exception {
        var token = member("applink-stolen");
        for (var body : List.of("{}", "{\"password\":\"wrong\"}", "{\"reauthTicket\":\"made-up\"}")) {
            assertThat(appCall("POST", LINK, token, body).statusCode()).as(body).isEqualTo(400);
            assertThat(appCall("DELETE", "/api/v1/me/social/naver", token, body).statusCode()).as(body).isEqualTo(400);
        }
        assertThat(appCall("POST", LINK, token, "{\"password\":\"Member!pass1\"}").statusCode()).isEqualTo(200);
    }

    @Test
    void openingTheAddressOnlyAsksAndPostingItNeedsTheSitesOwnPage() throws Exception {
        var token = member("applink-sender");
        String path = JsonPath.read(appCall("POST", LINK, token, "{\"password\":\"Member!pass1\"}").body(), "$.path");
        var reader = browser();
        for (int i = 0; i < 2; i++) {
            var page = get(reader, path);
            assertThat(page.statusCode()).isEqualTo(200);
            assertThat(page.body()).contains("applink-sender").doesNotContain("social-continue");
        }
        var ticket = path.substring(path.indexOf('=') + 1);
        var forged = send(htmlRequest("/app/social/naver/link").header("Content-Type", "application/x-www-form-urlencoded")
                .POST(java.net.http.HttpRequest.BodyPublishers.ofString("ticket=" + ticket)));
        assertThat(forged.body()).as("without the page's CSRF token").doesNotContain("social-continue");
        assertThat(continuesTo(submitForm(reader, path, "/app/social/naver/link",
                Map.of("ticket", java.net.URLDecoder.decode(ticket, java.nio.charset.StandardCharsets.UTF_8)))))
                .isEqualTo("/oauth2/authorization/naver");
        assertThat(get(reader, path).statusCode()).as("used up").isEqualTo(400);
    }
}
