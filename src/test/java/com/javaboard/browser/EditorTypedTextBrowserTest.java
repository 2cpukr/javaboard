package com.javaboard.browser;

import com.javaboard.support.BrowserTest;
import com.microsoft.playwright.Locator;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * What is written in the web editor stays as it was typed or pasted, in the post too: stars, dashes and a date at the
 * beginning of a line make no formats (those come from the tools), several spaces stay several, and Enter begins the next
 * line right below. A log's lines become one code block.
 */
@BrowserTest
class EditorTypedTextBrowserTest extends EditorBrowserTestSupport {

    private static final String BOARD = "btt_board";

    /** Parts lists, dates, a price struck by hand, shell lines: what would be formats elsewhere. */
    private static final String[] LINES = {"64GB * 8장, 2TB * 4개, 10G * 2포트", "* 케이스 팬 3개", "- 파워 1000W", "+ 덤 있음",
            "1. 그래픽카드", "2025. 3. 12 메인보드 교체", "2026. 1. 5 램 추가", "~~12만 원~~ 10만 원", "-----", "***", "___",
            "# dmesg | grep -i error", "## 결과", "> 답변", "**급매** __직거래__ _상태 좋음_", "`nvidia-smi` 출력", "[ ] 확인할 것",
            "```", "==중요=="};

    @BeforeAll
    void seed() {
        members().member("browser-typed", PASSWORD, "그대로씀");
        board(BOARD, true, false);
    }

    @BeforeEach
    void startWriting() {
        open("desktop", "browser-typed");
        startPost(BOARD, "친 그대로");
    }

    private void expectNothingButLines(Locator text) {
        expectLines(text, LINES);
        assertThat(text.locator(":scope > p")).hasCount(LINES.length);
        assertThat(text.locator("p :not(br)")).hasCount(0);
    }

    @Test
    void whatIsTypedStaysAsItIs() {
        for (int i = 0; i < LINES.length; i++) {
            if (i > 0) {
                page.keyboard().press("Enter");
            }
            page.keyboard().type(LINES[i]);
        }
        expectNothingButLines(text());
        screenshot("desktop-editor-typed-text");
        expectNothingButLines(sent(BOARD));
    }

    /** An address is the one thing that turns into something, a link, typed as well as pasted. */
    @Test
    void whatIsPastedStaysAsItIsAndAnAddressBecomesALink() {
        Clipboard.paste(text(), String.join("\n", LINES));
        expectNothingButLines(text());

        page.keyboard().press("Enter");
        Clipboard.paste(text(), "https://example.com/qvl");
        page.keyboard().press("Enter");
        page.keyboard().type("https://example.com/bios 에서 받음");
        assertThat(text().locator("a")).hasText(new String[]{"https://example.com/qvl", "https://example.com/bios"});
        assertThat(sent(BOARD).locator("a")).hasCount(2);
    }

    @Test
    void severalLinesBecomeOneCodeBlock() {
        var log = new String[]{"[  0.1] CPU0   ok", "[  0.2] CPU1   failed", "", "    at smp_boot (smp.c:12)"};
        Clipboard.paste(text(), "켜면 이렇게 나옵니다.\n" + String.join("\n", log) + "\n왜 이럴까요?");
        // Shift+↓ reaches the beginning of the line below the log, which stays out of the block.
        text().locator("p").nth(1).click();
        page.keyboard().press("Home");
        for (int i = 0; i < log.length; i++) {
            page.keyboard().press("Shift+ArrowDown");
        }
        var button = page.locator(".rich-toolbar button[title='코드 블록']");
        button.click();
        assertThat(text().locator(":scope > *")).hasCount(3);
        org.assertj.core.api.Assertions.assertThat(text().locator("pre").innerText()).isEqualTo(String.join("\n", log));
        assertThat(button).hasAttribute("aria-pressed", "true");
        // The writer goes on at its end.
        page.keyboard().type("!");
        var block = String.join("\n", log) + "!";
        org.assertj.core.api.Assertions.assertThat(text().locator("pre").innerText()).isEqualTo(block);

        var post = sent(BOARD);
        assertThat(post.locator(":scope > p")).hasText(new String[]{"켜면 이렇게 나옵니다.", "왜 이럴까요?"});
        org.assertj.core.api.Assertions.assertThat(post.locator("pre code").innerText().strip()).isEqualTo(block);
    }

    @Test
    void oneLineBecomesACodeBlockAndGoesBack() {
        page.keyboard().type("앞");
        page.keyboard().press("Enter");
        page.keyboard().type("lspci -nn");
        var button = page.locator(".rich-toolbar button[title='코드 블록']");
        button.click();
        assertThat(text().locator("pre")).hasText("lspci -nn");
        assertThat(text().locator(":scope > p").first()).hasText("앞");
        button.click();
        assertThat(text().locator("pre")).hasCount(0);
        assertThat(text().locator(":scope > p").nth(1)).hasText("lspci -nn");
    }

    @Test
    void severalSpacesStayAndTheNextLineStandsRightBelow() {
        var columns = "3.3V    |  3.31   |  정상";
        Clipboard.paste(text(), columns + "\n12V     | 11.98   |  정상\n\n아래 문단");
        expectSpacesAndLines(text(), columns);
        var post = sent(BOARD);
        expectSpacesAndLines(post, columns);
        screenshot("desktop-post-lines");
    }

    private void expectSpacesAndLines(Locator text, String first) {
        var lines = text.locator(":scope > p");
        assertThat(lines).hasCount(4);
        org.assertj.core.api.Assertions.assertThat(lines.first().innerText()).isEqualTo(first);
        for (int i = 1; i < 4; i++) {
            var above = lines.nth(i - 1).boundingBox();
            var line = lines.nth(i).boundingBox();
            org.assertj.core.api.Assertions.assertThat(above.height).as("one line, a blank one too").isBetween(20.0, 26.0);
            org.assertj.core.api.Assertions.assertThat(line.y).as("right below").isCloseTo(above.y + above.height, within(0.5));
        }
    }
}
