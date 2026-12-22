package com.javaboard.support;

import com.jayway.jsonpath.JsonPath;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * HTTP tests of SNS sign-in through the real OAuth 2.0 / OpenID Connect flow, against {@link FakeSocialServer}
 * standing in for Naver, Kakao, Google and Apple: start at the site, let the fake provider answer, follow it back.
 */
public abstract class SocialWebTest extends WebIntegrationTest {

    protected static final FakeSocialServer PROVIDERS = FakeSocialServer.shared();

    /** How long the site waits for a provider here ({@code javaboard.social.timeout}). */
    protected static final Duration TIMEOUT = Duration.ofSeconds(3);

    @DynamicPropertySource
    static void providers(DynamicPropertyRegistry registry) {
        registry.add("javaboard.social.timeout", TIMEOUT::toString);
        PROVIDERS.register(registry);
    }

    /** The SNS sign-up page's fields: nickname, email and both required agreements. */
    protected static Map<String, String> socialSignUp(String nickname, String email) {
        var fields = new LinkedHashMap<String, String>();
        fields.put("nickname", nickname);
        fields.put("email", email);
        fields.put("agreeTerms", "true");
        fields.put("agreeCollection", "true");
        return fields;
    }

    /**
     * Starts the provider's sign-in like the browser, lets the fake provider answer for {@code user} and returns where
     * the site sends the browser after the provider's answer (path and query). Apple answers with a cross-site POST
     * (form_post), sent here without the site's cookies, as a browser would with SameSite=Lax.
     */
    protected String signInWith(HttpClient browser, String provider, FakeSocialServer.User user) throws Exception {
        PROVIDERS.nextUser(provider, user);
        return finishAtProvider(browser, "/oauth2/authorization/" + provider);
    }

    /**
     * Where a member's form that starts an SNS sign-in (re-check, link) sends the browser: not a redirect, which CSP
     * form-action would stop, but a page of the site whose link a script follows ({@code SocialStart}).
     */
    protected static String continuesTo(HttpResponse<String> response) {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        var matcher = Pattern.compile("id=\"social-continue\" href=\"([^\"]+)\" data-follow-link").matcher(response.body());
        assertThat(matcher.find()).as(response.body()).isTrue();
        return matcher.group(1);
    }

    protected String finishAtProvider(HttpClient browser, String startPath) throws Exception {
        return location(providerAnswer(browser, startPath));
    }

    /** Like {@link #finishAtProvider} but returns the site's whole answer to the provider's redirect. */
    protected HttpResponse<String> providerAnswer(HttpClient browser, String startPath) throws Exception {
        var start = browser.send(htmlRequest(startPath).GET().build(), HttpResponse.BodyHandlers.ofString());
        assertThat(start.statusCode()).as(start.body()).isEqualTo(302);
        var authorize = URI.create(start.headers().firstValue(HttpHeaders.LOCATION).orElseThrow());
        assertThat(authorize.toString()).startsWith(PROVIDERS.baseUrl());
        URI callback;
        try (var provider = HttpClient.newHttpClient()) {
            var answer = provider.send(HttpRequest.newBuilder(authorize).GET().build(), HttpResponse.BodyHandlers.ofString());
            if (answer.statusCode() == 200) {
                Map<String, String> fields = JsonPath.parse(answer.body()).json();
                var form = new StringBuilder();
                for (var name : new String[] {"code", "state", "error"}) {
                    if (fields.get(name) != null) {
                        form.append(name).append('=').append(URLEncoder.encode(fields.get(name), StandardCharsets.UTF_8)).append('&');
                    }
                }
                // Apple adds the person's name on the first sign-in; it is not carried over.
                form.append("user=").append(URLEncoder.encode("{\"name\":{\"firstName\":\"x\"}}", StandardCharsets.UTF_8));
                var post = provider.send(HttpRequest.newBuilder(URI.create(fields.get("redirect_uri")))
                        .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_FORM_URLENCODED_VALUE)
                        .POST(HttpRequest.BodyPublishers.ofString(form.toString())).build(),
                        HttpResponse.BodyHandlers.ofString());
                assertThat(post.statusCode()).as("the cross-site POST becomes a GET").isEqualTo(303);
                var target = post.headers().firstValue(HttpHeaders.LOCATION).orElseThrow();
                assertThat(target).startsWith("/login/oauth2/code/").doesNotContain("user=");
                callback = URI.create("http://localhost:" + port + target);
            } else {
                assertThat(answer.statusCode()).isEqualTo(302);
                callback = URI.create(answer.headers().firstValue(HttpHeaders.LOCATION).orElseThrow());
            }
        }
        return browser.send(HttpRequest.newBuilder(callback).header(HttpHeaders.ACCEPT, MediaType.TEXT_HTML_VALUE)
                .GET().build(), HttpResponse.BodyHandlers.ofString());
    }
}
