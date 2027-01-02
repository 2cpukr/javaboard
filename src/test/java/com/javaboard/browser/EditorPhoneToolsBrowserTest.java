package com.javaboard.browser;

import com.javaboard.support.BrowserTest;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Locator;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * The editor's tools on a phone: one row with the ones chosen (site setting {@code editor.phone_tools}), undo and
 * "더보기" with all the others behind it. The page the app opens is used, so the browser and the app are one test; what the
 * administrators choose with is {@link EditorPhonePickerBrowserTest}.
 */
@BrowserTest
class EditorPhoneToolsBrowserTest extends EditorBrowserTestSupport {

    private static final List<String> ROW = List.of("이미지 넣기", "굵게", "링크", "유튜브 동영상 넣기", "글머리 목록", "실행 취소", "더보기");

    private static final String DOCUMENT = """
            {"type":"doc","content":[
              {"type":"paragraph","content":[{"type":"text","text":"빨간 글","marks":[{"type":"textColor","attrs":{"color":"red"}}]}]},
              {"type":"table","content":[{"type":"tableRow","content":[
                {"type":"tableHeader","content":[{"type":"paragraph","content":[{"type":"text","text":"부품"}]}]}]}]},
              {"type":"paragraph","content":[{"type":"text","text":"끝"}]}]}""";

    private void openEditor(int width, int height, boolean touch) {
        openPage(new Browser.NewContextOptions().setViewportSize(width, height).setIsMobile(touch).setHasTouch(touch));
        page.navigate("/app/editor");
        page.waitForFunction("() => window.javaboardApp");
        page.evaluate("""
                (doc) => javaboardApp.open({ features: ['bold', 'italic', 'underline', 'strike', 'code', 'heading', 'bulletList',
                    'orderedList', 'blockquote', 'codeBlock', 'horizontalRule', 'table', 'highlight', 'taskList', 'details',
                    'textAlign', 'textColor', 'link', 'image', 'youtube', 'tiktok'], colors: ['red:빨강', 'blue:파랑'],
                    uploadUrl: '', doc })""", DOCUMENT);
        assertThat(text()).isVisible();
    }

    private Locator panel() {
        return page.locator(".rich-more");
    }

    private Locator more() {
        return page.locator(".rich-toolbar button[aria-label='더보기']");
    }

    @SuppressWarnings("unchecked")
    private List<String> row() {
        return (List<String>) page.evaluate("() => [...document.querySelectorAll('.rich-toolbar > *')]"
                + ".map((tool) => tool.getAttribute('aria-label').replace(/ \\(.*/, ''))");
    }

    @Test
    void aPhoneShowsTheChosenToolsInOneRow() {
        openEditor(360, 700, true);
        assertThat(row()).isEqualTo(ROW);
        assertThat(page.locator(".rich-toolbar").boundingBox().height).isLessThan(60);
        expectNoSidewaysScroll("mobile-editor-row");
        assertThat(panel()).isHidden();

        more().click();
        assertThat(panel()).isVisible();
        assertThat(more()).hasAttribute("aria-expanded", "true");
        assertThat(panel().locator("button, select")).hasCount(20);
        screenshot("mobile-editor-more");
        expectNoSidewaysScroll("mobile-editor-more");
        page.keyboard().press("Escape");
        assertThat(panel()).isHidden();
        more().click();
        panel().locator("button").first().focus();
        page.keyboard().press("Escape");
        assertThat(panel()).isHidden();
        assertThat(more()).isFocused();
        more().click();
        page.mouse().click(180, 650);
        assertThat(panel()).isHidden();

        // Too narrow for all that were chosen: the last ones go behind "더보기", and come back with the width.
        page.setViewportSize(260, 700);
        page.waitForFunction("() => document.querySelectorAll('.rich-toolbar > *').length < 7");
        assertThat(row()).startsWith("이미지 넣기").endsWith("실행 취소", "더보기");
        expectNoSidewaysScroll("mobile-editor-narrow");
        page.setViewportSize(700, 360);
        page.waitForFunction("() => document.querySelectorAll('.rich-toolbar > *').length === 7");
        assertThat(row()).as("a phone on its side").isEqualTo(ROW);
    }

    @Test
    void whatAComputerMadeStaysWhenAPhoneEditsIt() {
        openEditor(360, 700, true);
        text().locator("p").last().click();
        page.keyboard().press("End");
        tool(page, "기울임").click();
        assertThat(panel()).isHidden();
        assertThat(text()).isFocused();
        // One of the tools behind it is on.
        assertThat(more()).hasAttribute("aria-pressed", "true");
        page.keyboard().type("기운 글");
        tool(page, "글자색").selectOption("blue");
        assertThat(panel()).isHidden();
        page.keyboard().type("파란 글");

        // The address box of a tool behind "더보기" opens under it, in sight.
        tool(page, "틱톡 동영상 넣기").click();
        var ask = page.locator(".rich-ask");
        assertThat(ask).isInViewport(new com.microsoft.playwright.assertions.LocatorAssertions.IsInViewportOptions().setRatio(1));
        assertThat(ask.boundingBox().y).isGreaterThan(more().boundingBox().y);
        page.keyboard().press("Escape");

        page.evaluate("() => { window.JavaboardApp = { postMessage: (text) => { window.told = JSON.parse(text); } }; javaboardApp.send(); }");
        var doc = (String) ((Map<?, ?>) page.evaluate("() => told")).get("doc");
        assertThat(doc).contains("\"table\"", "부품", "\"red\"", "\"italic\"", "기운 글", "\"blue\"");
    }

    @Test
    void aComputerShowsEveryTool() {
        openEditor(1280, 800, false);
        assertThat(page.locator(".rich-toolbar > *")).hasCount(26);
        assertThat(more()).hasCount(0);
        assertThat(panel()).hasCount(0);
    }
}
