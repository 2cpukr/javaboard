package com.javaboard.browser;

import com.javaboard.config.PageContentSecurityPolicy;
import com.javaboard.security.turnstile.AppHumanCheck;
import com.javaboard.security.turnstile.TurnstilePass;
import com.javaboard.security.turnstile.TurnstileSettings;
import com.javaboard.support.BrowserTest;
import com.javaboard.support.BrowserTestSupport;
import com.javaboard.support.FakeTurnstileServer;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Route;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * The bot check page (/challenge) in a browser: with Turnstile on for the whole site, a first visit lands on it,
 * Cloudflare's widget (here a stand-in script served at Cloudflare's address, so the page's Content-Security-Policy
 * is the real one) passes, site-ui/challenge.js sends the form, and the visitor is back where they were with a pass
 * cookie; a refused token shows the page again with the notice. Fails on any console error or CSP violation.
 * Opt-in, like every {@link BrowserTestSupport} test.
 */
@BrowserTest
class TurnstileBrowserTest extends BrowserTestSupport {

    private static final String SECRET = "browser-test-secret";
    private static final FakeTurnstileServer CLOUDFLARE = new FakeTurnstileServer(SECRET);

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @DynamicPropertySource
    static void verifyUrl(DynamicPropertyRegistry registry) {
        registry.add("javaboard.turnstile.verify-url", CLOUDFLARE::verifyUrl);
    }

    @AfterAll
    void stopCloudflare() {
        CLOUDFLARE.stop();
    }

    @AfterEach
    void switchOff() {
        set(TurnstileSettings.ENABLED_KEY, "false");
    }

    private void set(String key, String value) {
        siteSettings().set(key, value);
    }

    /**
     * A fresh desktop browser on a site checked everywhere, whose Cloudflare script puts {@code token} in the form and
     * calls the widget's callback (once: not again on a page that says the check failed).
     */
    private void visitWithToken(String token) {
        set(TurnstileSettings.SITE_KEY_KEY, "browser-site-key");
        set(TurnstileSettings.SECRET_KEY_KEY, SECRET);
        set(TurnstileSettings.PLACES_KEY, "SITE");
        set(TurnstileSettings.ENABLED_KEY, "true");
        openPage(new Browser.NewContextOptions().setViewportSize(1280, 800));
        page.route(PageContentSecurityPolicy.TURNSTILE_SCRIPT + "**", route -> route.fulfill(
                new Route.FulfillOptions().setContentType("text/javascript").setBody("""
                        const pass = () => document.querySelectorAll(".cf-turnstile").forEach(box => {
                            const field = document.createElement("input");
                            field.type = "hidden";
                            field.name = "cf-turnstile-response";
                            field.value = "%s";
                            box.append(field);
                            if (!document.querySelector(".challenge-failed")) {
                                window[box.dataset.callback](field.value);
                            }
                        });
                        if (document.readyState === "complete") { pass(); } else { addEventListener("load", pass); }
                        """.formatted(token))));
    }

    @Test
    void aFirstVisitPassesTheCheckAndGoesBack() {
        visitWithToken("good");
        page.navigate("/search?q=browser");
        page.waitForURL(url -> url.endsWith("/search?q=browser"));
        assertThat(page.locator("#challenge-form")).hasCount(0);
        assertThat(context.cookies().stream().anyMatch(cookie -> cookie.name.equals(TurnstilePass.COOKIE)))
                .as("pass cookie").isTrue();

        page.navigate("/");
        assertThat(page.locator("#challenge-form")).hasCount(0);
    }

    @Test
    void aRefusedTokenShowsTheCheckAgain() {
        visitWithToken("refused");
        page.navigate("/");
        assertThat(page.locator(".challenge-failed")).hasText("확인하지 못했습니다. 다시 시도해 주세요.");
        assertThat(page.locator(".cf-turnstile")).hasAttribute("data-sitekey", "browser-site-key");
        assertThat(page.content()).doesNotContain(SECRET);
        screenshot("desktop-challenge-refused");
        assertThat(context.cookies().stream().noneMatch(cookie -> cookie.name.equals(TurnstilePass.COOKIE)))
                .as("no pass").isTrue();
    }

    /** The member app's web view opens a channel by this name; a phone's width, where the app shows the check in a sheet. */
    @Test
    void theAppGetsTheTicketOfItsCheck() {
        visitWithToken("good");
        set(TurnstileSettings.PLACES_KEY, "REGISTER");
        page.setViewportSize(312, 150);
        page.addInitScript("window.JavaboardApp = { postMessage: text => { window.told = text; } };");
        page.navigate(AppHumanCheck.PAGE);
        page.waitForFunction("() => window.told !== undefined");
        assertThat((String) page.evaluate("window.told")).startsWith("{\"type\":\"human\",\"ticket\":\"").doesNotContain("none");
        assertThat(page.locator("#challenge-form")).hasCount(0);
        assertThat(page.evaluate("getComputedStyle(document.documentElement).backgroundColor"))
                .as("the app's own sheet shows behind the widget").isEqualTo("rgba(0, 0, 0, 0)");
    }
}
