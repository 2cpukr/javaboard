package com.javaboard.support;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.TestInstance;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Headless Chromium against the test server, for tests that drive the pages the way people use them.
 * Opt-in: needs the browser from {@code ./gradlew playwrightInstall}, and each subclass carries {@link BrowserTest}
 * (runs only with {@code JAVABOARD_BROWSER_TESTS=true}).
 * Every test fails on a script error or a Content-Security-Policy violation in the browser console.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
public abstract class BrowserTestSupport extends WebIntegrationTest {

    protected static final Path SCREENSHOTS = Path.of("build/browser-screenshots");

    private Playwright playwright;
    protected Browser browser;
    protected BrowserContext context;
    protected Page page;
    private final List<String> consoleErrors = new ArrayList<>();
    /** Parts of console lines the test provokes on purpose. */
    private final List<String> expectedErrors = new ArrayList<>();

    @BeforeAll
    void launchBrowser() {
        playwright = Playwright.create();
        browser = playwright.chromium().launch();
    }

    @AfterAll
    void closeBrowser() {
        if (playwright != null) {
            playwright.close();
        }
    }

    /** A fresh browser context (no cookies) and page on this server, with the given screen options. */
    protected Page openPage(Browser.NewContextOptions options) {
        consoleErrors.clear();
        expectedErrors.clear();
        context = browser.newContext(options.setBaseURL("http://localhost:" + port).setLocale("ko-KR"));
        page = context.newPage();
        page.onConsoleMessage(message -> {
            // Chrome also logs the 400 answers some tests provoke on purpose (field errors); those are expected.
            if ("error".equals(message.type()) && !message.text().contains("status of 400")
                    && expectedErrors.stream().noneMatch(message.text()::contains)) {
                consoleErrors.add(message.text() + " " + message.location());
            }
        });
        page.onPageError(consoleErrors::add);
        page.onDialog(dialog -> dialog.accept());
        return page;
    }

    /** The test provokes this answer on purpose (e.g. a 403 page), so Chrome's console line about it is no error. */
    protected void expectStatus(int status) {
        expectedErrors.add("status of " + status);
    }

    /** The test breaks a request on purpose (no connection), so Chrome's console line about it is no error. */
    protected void expectBrokenRequest() {
        expectedErrors.add("net::ERR_FAILED");
    }

    /** Signs the member in on the sign-in page; the home page opens then. */
    protected void signInAs(String username, String password) {
        page.navigate("/login");
        page.locator("#username").fill(username);
        page.locator("#password").fill(password);
        page.locator("#content button[type=submit]").click();
        page.waitForURL(url -> url.endsWith(":" + port + "/"));
    }

    /** Answers 확인 in the box that asks by the pressed button (site-ui/ask-box.js). */
    protected void agree() {
        page.locator(".ask-box-yes").click();
    }

    /**
     * Opens "…" of {@code part} (a post's .post-actions or a comment), behind which a phone keeps the rarer buttons
     * (site-ui/board.js); nothing on a wide screen, which shows them all, or when they are open.
     */
    protected static void openMore(Locator part) {
        var more = part.locator(".more-button[aria-expanded=false]:visible");
        if (more.count() > 0) {
            more.first().click();
        }
    }

    /** The same for the post on the page. */
    protected void openMore() {
        openMore(page.locator(".post-actions"));
    }

    /**
     * Whether the page hides itself, to be opened anew, when the browser shows it again from what it kept for Back
     * (site-ui/kept-page.js). The headless browser keeps no page, so the page is told so as a browser would.
     */
    protected static boolean hidesWhenShownAgain(Page tab) {
        return (Boolean) tab.evaluate("""
                () => {
                    dispatchEvent(new PageTransitionEvent("pageshow", {persisted: true}));
                    return document.documentElement.hidden;
                }""");
    }

    /**
     * Shows the page again as {@link #hidesWhenShownAgain} does, and says whether a page with forms goes to be opened anew
     * (site-ui/stored-forms.js).
     */
    protected static boolean opensAnew(Page tab) {
        return (Boolean) tab.evaluate("""
                () => {
                    window.asItWasLeft = true;
                    dispatchEvent(new PageTransitionEvent("pageshow", {persisted: true}));
                    return document.body.inert;
                }""");
    }

    /** Shows the page again, and waits until it was opened anew. */
    protected static void showAgain(Page tab) {
        assertThat(opensAnew(tab)).as("a page shown again by Back is opened anew").isTrue();
        tab.waitForFunction("() => !window.asItWasLeft && document.readyState === 'complete'");
    }

    /**
     * Goes back to the page before, which is asked from the server again (here the browser keeps none), and waits until the
     * browser has put back what its boxes held when it was left: that comes last, after the page's scripts.
     */
    protected static void comeBack(Page tab) {
        tab.goBack();
        tab.waitForFunction("() => performance.getEntriesByType('navigation')[0].loadEventEnd > 0");
    }

    /** What was typed on pages left since and waits for them in this tab (site-ui/stored-forms.js), as it stands there. */
    protected static String typedAndWaiting(Page tab) {
        return (String) tab.evaluate("sessionStorage.getItem('javaboard-typed') ?? ''");
    }

    /** Saves a full-page screenshot as build/browser-screenshots/{@code name}.png. */
    protected void screenshot(String name) {
        page.screenshot(new Page.ScreenshotOptions().setPath(SCREENSHOTS.resolve(name + ".png")).setFullPage(true));
    }

    /** Unfolds the profile card of a wide screen: folded it is one line with the nickname, messages and notifications. */
    protected static void openProfileCard(Page tab) {
        tab.locator("#profile-card > .profile-toggle").click(new Locator.ClickOptions().setPosition(5, 5));
        tab.locator("#profile-card > .member-actions form").waitFor();
    }

    /**
     * Opens the menu on a phone, where the sidebar's sign-in or profile card, the shortcut icons and 사이트 정보 are
     * folded into it (게시판 on the bar at the bottom); does nothing on a wide screen, where they are always shown.
     */
    protected void openPhoneMenu() {
        var toggle = page.locator("#board-menu-toggle");
        if (toggle.isVisible() && "false".equals(toggle.getAttribute("aria-expanded"))) {
            toggle.click();
        }
    }

    /** The page fits the screen's width: nothing scrolls sideways. */
    protected void expectNoSidewaysScroll(String name) {
        assertThat((Boolean) page.evaluate("document.documentElement.scrollWidth <= window.innerWidth"))
                .as(name + ": no horizontal scroll").isTrue();
    }

    /** What the browser makes of a CSS property of {@code element}, such as {@code fontSize} or {@code color}. */
    protected static String style(Locator element, String property) {
        return (String) element.evaluate("(element, property) => getComputedStyle(element)[property]", property);
    }

    /** The "N" of what is new (.fresh-mark): a small letter set high after the words it belongs to, with no box. */
    protected static void expectASmallLetterHighAfter(Locator words, Locator mark) {
        assertThat(style(mark, "backgroundColor")).as("no box").isEqualTo("rgba(0, 0, 0, 0)");
        assertThat((Boolean) mark.evaluate("""
                (mark, words) => {
                    const line = [...words.getClientRects()].at(-1), letter = mark.getBoundingClientRect();
                    const size = element => parseFloat(getComputedStyle(element).fontSize);
                    return size(mark) < size(words) && letter.left >= line.right
                        && (letter.top + letter.bottom) / 2 < (line.top + line.bottom) / 2 - 2;
                }""", words.elementHandle())).as("small, after the words, above their middle").isTrue();
    }

    @AfterEach
    protected void closePageAndCheckTheConsole() {
        if (context != null) {
            context.close();
            context = null;
        }
        assertThat(consoleErrors).as("browser console errors (scripts or Content-Security-Policy)").isEmpty();
    }
}
