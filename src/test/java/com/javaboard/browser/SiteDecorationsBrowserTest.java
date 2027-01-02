package com.javaboard.browser;

import com.javaboard.support.BrowserTest;
import com.javaboard.support.TestPictures;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.options.FilePayload;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

/** 명절 장식: pictures are hung in the dialog and lie over the site without moving it, covering words or taking a press. */
@BrowserTest
class SiteDecorationsBrowserTest extends AdminBrowserTestSupport {

    /** Where the header's links and boxes are, and whether a press in their middle reaches them. */
    private static final String HEADER = """
            () => [...document.querySelectorAll('#site-header a, #site-header button, #site-header input')].filter(one => one.checkVisibility())
                .map(one => { const box = one.getBoundingClientRect();
                    const hit = document.elementFromPoint(box.x + box.width / 2, box.y + box.height / 2);
                    return [box.x, box.y, box.width, one.contains(hit)].join() }).join(' ')""";

    @AfterEach
    void removeDecorations() {
        jdbcTemplate.update("DELETE FROM site_decorations");
    }

    private void pick(Locator form, String slot, int width, int height) {
        form.locator("[name=" + slot + "Upload]").setInputFiles(new FilePayload(slot + ".png", "image/png", TestPictures.png(width, height)));
        assertThat(form.locator("[data-slot=" + slot + "] img")).isVisible();
    }

    private void open(int width) {
        context.close();
        openPage(new Browser.NewContextOptions().setViewportSize(width, 700));
        page.navigate("/");
    }

    @Test
    void picturesAreHungOverTheSite() {
        page.setViewportSize(1600, 700);
        page.navigate("/");
        String before = (String) page.evaluate(HEADER);
        int content = (Integer) page.locator("#content").evaluate("one => Math.round(one.getBoundingClientRect().top)");

        page.setViewportSize(1280, 900);
        page.navigate("/admin/site-decorations");
        page.locator("#open-create").click();
        var form = page.locator("#decoration-form");
        form.locator("[name=name]").fill("설날");
        page.locator("#decoration-submit").click();
        assertThat(page.locator(".field-tip")).hasText("맨 위나 본문 양옆 가운데 한 곳은 그림을 올려 주세요.");
        pick(form, "top", 1920, 120);
        pick(form, "topPhone", 390, 48);
        pick(form, "left", 110, 300);
        pick(form, "right", 150, 140);
        screenshot("admin-site-decoration");
        page.locator("#decoration-submit").click();
        expectSaved(form);
        form.locator("[data-close]").click();
        var row = page.locator("tr.decoration-row");
        assertThat(row).hasCount(1);
        assertThat(row.locator("img")).hasCount(3);

        // Taken off again, and a copy keeps the pictures but not the days.
        row.locator(".edit-decoration").click();
        form.locator("[data-slot=topPhone] .picture-remove").click();
        assertThat(form.locator("[data-slot=topPhone] img")).isHidden();
        page.locator("#decoration-submit").click();
        expectSaved(form);
        form.locator("[data-close]").click();
        row.locator(".copy-decoration").click();
        assertThat(form.locator("[data-slot=left] img")).isVisible();
        assertThat(form.locator("[data-slot=topPhone] img")).isHidden();
        form.locator("[data-close]").click();
        screenshot("admin-site-decorations");

        open(1600);
        assertThat(page.locator("#site-header > .top-picture")).isVisible();
        assertThat(page.evaluate(HEADER)).isEqualTo(before);
        assertThat(page.locator("#content").evaluate("one => Math.round(one.getBoundingClientRect().top)")).isEqualTo(content);
        for (var side : new String[]{"is-left", "is-right"}) {
            var picture = page.locator(".side-pictures > ." + side + " img");
            assertThat(picture).isVisible();
            assertThat(picture.evaluate("""
                    one => { const box = one.getBoundingClientRect(), site = document.querySelector('#site-columns').getBoundingClientRect();
                        return box.width > 60 && (box.right <= site.left || box.left >= site.right)
                            && box.top >= document.querySelector('#site-header').getBoundingClientRect().bottom }""")).isEqualTo(true);
        }
        screenshot("site-decoration-1600");

        // No room beside the content: only the top; a phone too. Nothing makes the page wider than the screen.
        for (int width : new int[]{1600, 1280, 360}) {
            open(width);
            assertThat(page.locator("#site-header > .top-picture")).isVisible();
            if (width < 1600) {
                assertThat(page.locator(".side-pictures")).not().isVisible();
            }
            assertThat((String) page.evaluate(HEADER)).doesNotContain("false");
            assertThat(page.evaluate("document.documentElement.scrollWidth <= window.innerWidth")).isEqualTo(true);
            screenshot("site-decoration-" + width);
        }
    }
}
