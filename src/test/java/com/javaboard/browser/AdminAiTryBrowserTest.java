package com.javaboard.browser;

import com.javaboard.support.BrowserTest;
import com.microsoft.playwright.Route;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

/** Trying the AIs out, on the screens that do (AI's answers are stand-ins), in headless Chromium. */
@BrowserTest
class AdminAiTryBrowserTest extends AdminBrowserTestSupport {

    /** The user's wish of 2027-01-01: one link after the other is tried, and emptying the box by hand was a nuisance. */
    @ParameterizedTest
    @CsvSource({"link-summary, #try-address", "ad-check, #try-title", "ad-check, #try-text", "ai-answers, #try-query"})
    void theCrossEmptiesTheBoxForTheNextTry(String menu, String field) {
        openFromMenu(menu);
        page.locator(".opt-tabs [data-tab=prompts]").click();
        var box = page.locator(field);
        var cross = page.locator(".clear-box:has(" + field + ") > button");
        assertThat(cross).isHidden();
        box.fill("https://news.example.com/article/055/0001414544?sid=101&very=long-address-that-fills-the-box");
        assertThat(cross).isVisible();
        screenshot("ai-try-" + menu + field.replace('#', '-'));
        cross.click();
        assertThat(box).hasValue("");
        assertThat(box).isFocused();
        assertThat(cross).isHidden();
    }

    @Test
    void whatThePromptLeavesOutIsNotShownAsAnError() {
        openFromMenu("link-summary");
        page.locator(".opt-tabs [data-tab=prompts]").click();
        page.route("**/link-summary/try", route -> route.fulfill(new Route.FulfillOptions().setContentType("application/json").setBody("""
                [{"by":{"name":"OpenAI small (지금 모델)","took":"1.1초"},"lines":[],"failure":"AI가 답하지 않았습니다."},
                {"by":{"name":"Claude small","took":"0.8초"},"source":"네이버 뉴스, 가나신문","title":"국회 본회의, 새해 예산안 처리",
                "summary":"프롬프트에 따라 요약하지 않았습니다.","lines":[],"failure":null}]""")));
        page.locator("#try-address").fill("https://n.news.naver.com/article/055/0001414592");
        page.locator("#try-form button[type=submit]").click();
        var answer = page.locator("#try-form .try-result").nth(1);
        assertThat(answer).containsText("프롬프트에 따라 요약하지 않았습니다.");
        assertThat(answer.locator(".try-failure")).isHidden();
        page.locator("#try-form").screenshot(new com.microsoft.playwright.Locator.ScreenshotOptions().setPath(java.nio.file.Path.of("/tmp/try.png")));
    }
}
