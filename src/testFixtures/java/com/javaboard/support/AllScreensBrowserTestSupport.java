package com.javaboard.support;

import com.javaboard.domain.security.AdminRole;
import com.microsoft.playwright.Browser;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Every screen that opens without choosing a thing first ({@link SiteAddresses#screens}), for a visitor, a member and
 * the top administrator, on a desktop and a phone: it fits the width, no link, button or field is cut off where nobody
 * can scroll to it, the rows of an admin table are rows, and every picture, link, button and field says what it is to a screen reader. A script error or a
 * CSP violation fails too ({@link BrowserTestSupport}). A new screen is covered without a change here. A site repository
 * extends it too (with {@link BrowserTest} on its class), so its theme and templates are looked at. Usernames start with
 * "every-".
 */
public abstract class AllScreensBrowserTestSupport extends BrowserTestSupport {

    private static final String PASSWORD = "Every!pass1";

    /** What a person who cannot see the screen would meet without a name. */
    private static final String NAMELESS = """
            () => {
              const shown = element => element.getClientRects().length > 0 && !element.closest('[aria-hidden=true]');
              const text = element => (element.getAttribute('aria-label') || element.textContent || element.title || '').trim()
                || [...element.querySelectorAll('img[alt], svg[aria-label], svg title')]
                    .map(each => each.getAttribute('alt') || each.getAttribute('aria-label') || each.textContent).join('').trim();
              const labelled = field => field.getAttribute('aria-label') || field.getAttribute('aria-labelledby') || field.title
                || (field.labels && field.labels.length > 0);
              return [
                ...[...document.querySelectorAll('img:not([alt])')],
                ...[...document.querySelectorAll('a[href], button')].filter(shown).filter(element =>
                    !element.getAttribute('aria-labelledby') && !text(element)),
                ...[...document.querySelectorAll('input:not([type=hidden]), select, textarea')].filter(shown).filter(field =>
                    !labelled(field)),
              ].map(element => element.outerHTML.slice(0, 160));
            }""";

    /** Links, buttons and fields past the right edge, outside every box that scrolls sideways; folded parts are opened. */
    private static final String CUT_OFF = """
            () => {
              document.querySelectorAll('main details').forEach(folded => { folded.open = true; });
              const scrolls = element => {
                for (let box = element.parentElement; box; box = box.parentElement) {
                  if (['auto', 'scroll'].includes(getComputedStyle(box).overflowX)) return true;
                }
                return false;
              };
              return [...document.querySelectorAll('main a[href], main button, main input, main select, main textarea')]
                .filter(element => element.getClientRects().length > 0)
                .filter(element => element.getBoundingClientRect().right > window.innerWidth + 1 && !scrolls(element))
                .map(element => element.outerHTML.slice(0, 160));
            }""";

    /**
     * Text boxes, selects and buttons side by side in an admin screen's forms whose heights differ: the row looks uneven
     * (search rows use the class {@code admin-filter}, which gives them one height). Boxes to tick are left out.
     */
    private static final String UNEVEN = """
            () => {
              const uneven = [];
              for (const form of document.querySelectorAll('#content form')) {
                const boxes = [...form.querySelectorAll('input:not([type=hidden], [type=checkbox], [type=radio], [type=file], [type=color]), select, button')]
                  .filter(element => element.getClientRects().length > 0)
                  .map(element => ({ element, box: element.getBoundingClientRect() }));
                if (!boxes.some(({ element }) => element.matches('input, select'))) continue;
                const first = boxes.find((one, i) => boxes.slice(i + 1).some(other => Math.abs(one.box.height - other.box.height) > 1
                  && one.box.top < other.box.bottom - 4 && other.box.top < one.box.bottom - 4
                  && one.element.matches('input, select') ));
                if (first) uneven.push(boxes.map(({ element, box }) => `${element.name || element.id || element.textContent.trim()}=${Math.round(box.height)}`).join(' ').slice(0, 200));
              }
              return uneven;
            }""";

    /**
     * Words of an admin screen, also in its closed dialogs, that are not 12, 14 or 24px (admin.css, --jb-text-size). The
     * sign-in fields on a phone are 16px, or iOS zooms in.
     */
    private static final String ODD_SIZE = """
            () => {
              const odd = new Set();
              const check = (element, words) => {
                const size = getComputedStyle(element).fontSize;
                if (!['12px', '14px', '24px'].includes(size) && !element.closest('script, style, template, .sr-only')) {
                  odd.add(`${size} ${words.trim().slice(0, 60)}`);
                }
              };
              const content = document.querySelector('#content');
              if (!content) return [];
              const texts = document.createTreeWalker(content, NodeFilter.SHOW_TEXT);
              while (texts.nextNode()) if (texts.currentNode.data.trim()) check(texts.currentNode.parentElement, texts.currentNode.data);
              const signIn = !document.body.classList.contains('admin-body') && window.innerWidth < 1024;
              if (!signIn) content.querySelectorAll('input:not([type=hidden], [type=checkbox], [type=radio]), select, textarea')
                .forEach(field => check(field, `field ${field.name || field.id}`));
              return [...odd];
            }""";

    /** Rows of a table another style turned into something else: their cells no longer line up with the headings. */
    private static final String BROKEN_ROWS = """
            () => [...document.querySelectorAll('main table tr')]
              .filter(row => row.getClientRects().length > 0 && getComputedStyle(row).display !== 'table-row'
                && getComputedStyle(row.closest('table')).display === 'table')
              .map(row => `${getComputedStyle(row).display} ${row.outerHTML.slice(0, 120)}`)""";

    @Autowired
    private ApplicationContext application;

    @BeforeAll
    void seed() {
        members().member("every-member", PASSWORD, "모든화면회원");
        members().admin("every-admin", PASSWORD, AdminRole.SUPER_ADMIN);
        for (var feature : List.of("point.enabled", "point.gift_enabled", "minigame.snail.enabled", "minigame.sutda.enabled", "minigame.vote.enabled",
                "member.collection_enabled", "site.collection_enabled")) {
            siteSettings().put(feature, "true");
        }
    }

    @ParameterizedTest
    @CsvSource({"visitor,1280", "visitor,360", "member,1280", "member,360", "admin,1280", "admin,360"})
    void everyScreenFitsAndNamesWhatItShows(String who, int width) {
        openPage(new Browser.NewContextOptions().setViewportSize(width, 800));
        if (!who.equals("visitor")) {
            page.navigate(who.equals("admin") ? ADMIN_LOGIN : MEMBER_LOGIN);
            page.fill("#username", "every-" + who);
            page.fill("#password", PASSWORD);
            page.press("#password", "Enter");
            page.waitForURL(url -> !url.contains("/login"));
        }
        // Screens of a feature that is off here answer 404 with the site's own page, which is looked at too.
        expectStatus(404);
        expectStatus(406);
        var problems = new ArrayList<String>();
        for (var path : SiteAddresses.screens(application, who.equals("admin"))) {
            var answer = page.navigate(path);
            if (answer == null || !answer.headers().getOrDefault("content-type", "").startsWith("text/html")) {
                continue;
            }
            if (answer.status() >= 500) {
                problems.add(path + ": " + answer.status());
            }
            if (!(Boolean) page.evaluate("document.documentElement.scrollWidth <= window.innerWidth")) {
                problems.add(path + ": scrolls sideways");
            }
            for (var cutOff : (List<?>) page.evaluate(CUT_OFF)) {
                problems.add(path + ": cut off: " + cutOff);
            }
            for (var broken : who.equals("admin") ? (List<?>) page.evaluate(BROKEN_ROWS) : List.of()) {
                problems.add(path + ": table row: " + broken);
            }
            for (var uneven : who.equals("admin") ? (List<?>) page.evaluate(UNEVEN) : List.of()) {
                problems.add(path + ": uneven heights: " + uneven);
            }
            for (var odd : who.equals("admin") ? (List<?>) page.evaluate(ODD_SIZE) : List.of()) {
                problems.add(path + ": text size: " + odd);
            }
            for (var nameless : (List<?>) page.evaluate(NAMELESS)) {
                problems.add(path + ": no name: " + nameless);
            }
        }
        assertThat(problems).as(who + " " + width).isEmpty();
    }
}
