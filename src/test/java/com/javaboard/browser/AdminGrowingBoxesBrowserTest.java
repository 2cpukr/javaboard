package com.javaboard.browser;

import com.javaboard.support.BrowserTest;
import com.microsoft.playwright.Locator;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/** The boxes of several lines on the admin screens grow with what is written in them, in headless Chromium. */
@BrowserTest
class AdminGrowingBoxesBrowserTest extends AdminBrowserTestSupport {

    private static double height(Locator box) {
        return box.boundingBox().height;
    }

    private static boolean scrolls(Locator box) {
        return (Boolean) box.evaluate("box => box.scrollHeight > box.clientHeight + 1");
    }

    @Test
    void aBoxGrowsWithItsLinesAndStopsBelowTheWindow() {
        openFromMenu("link-summary");
        var box = page.locator("#link-excluded");
        var empty = height(box);
        assertThat(empty).as("its three rows").isCloseTo(3 * 24 + 18, within(1.0));
        box.fill("clien.net");
        assertThat(height(box)).isEqualTo(empty);
        box.fill("example.com\n".repeat(8));
        assertThat(height(box)).as("nine lines").isCloseTo(9 * 24 + 18, within(1.0));
        assertThat(scrolls(box)).isFalse();
        screenshot("grow-after");
        box.fill("example.com\n".repeat(200));
        assertThat(height(box)).as("not past most of the window").isLessThanOrEqualTo(page.viewportSize().height * 0.7 + 1);
        assertThat(scrolls(box)).isTrue();
        screenshot("grow-long");
        box.fill("");
        assertThat(height(box)).isEqualTo(empty);
    }

    /** The bar with "저장" stays at the foot of the window and must not lie on the line being written. */
    @Test
    void theLineBeingWrittenStaysAboveTheSaveBar() {
        openFromMenu("link-summary");
        page.setViewportSize(1280, 600);
        page.locator("#link-excluded").click();
        for (int i = 0; i < 12; i++) {
            page.keyboard().type("example.com");
            page.keyboard().press("Enter");
        }
        page.waitForTimeout(300);
        screenshot("grow-typing");
        var box = page.locator("#link-excluded").boundingBox();
        var bar = page.locator(".opt-bar:visible").boundingBox();
        assertThat(box.y + box.height).isLessThanOrEqualTo(bar.y + 12);
    }
}
