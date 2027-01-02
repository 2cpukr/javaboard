package com.javaboard.browser;

import com.javaboard.domain.board.BoardAttachments;
import com.javaboard.domain.board.ImagePosition;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclPolicy;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.service.ai.AiChat;
import com.javaboard.service.linksummary.LinkSummarySettings;
import com.javaboard.service.qna.QnaBoardSkin;
import com.javaboard.support.BrowserTest;
import com.javaboard.support.TestPictures;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.options.FilePayload;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * The form a post is written in: one line under the text with the files' button and the form's own, the board's notice
 * over it all, Enter in the title going on to the text instead of sending it, typing that keeps the member signed in, and
 * a picture of the post opening its original where the board offers it.
 */
@BrowserTest
class PostFormBrowserTest extends EditorBrowserTestSupport {

    @MockitoBean
    private AiChat ai;

    private static final String NOTICE = "거래 전 판매자 정보를 확인하세요. 안내: https://example.com/guide";

    @BeforeAll
    void seed() {
        members().members(PASSWORD, Map.of("browser-form-mobile", "글쓴폰", "browser-form-desktop", "글쓴컴"));
        board("brf_rich", true, true);
        board("brf_text", false, false);
        var files = new BoardAttachments(true, 5, 1000, "", false, ImagePosition.TOP, 800, false);
        board("brf_files_rich", true, files, NOTICE);
        board("brf_files_text", false, files, NOTICE);
        board("brf_qna", true, files, null);
        for (var open : List.of("brf_files_rich", "brf_files_text")) {
            aclPolicyRepository.save(AclPolicy.allow("BOARD", String.valueOf(boardRepository.findByCode(open).orElseThrow().getId()),
                    AclPermission.READ, AclSubjectType.LEVEL, "1"));
        }
        jdbcTemplate.update("UPDATE boards SET skin = ? WHERE code = 'brf_qna'", QnaBoardSkin.ID);
    }

    /**
     * Under the text stands one line, the files' button at its start and 취소 and 글쓰기 at its end: in sight in a laptop's low
     * window, and where it was once files are chosen. The count lies in the corner of the text's box, and what is wrong
     * with the text is said under it.
     */
    @ParameterizedTest
    @CsvSource({"brf_files_rich, 1215, 640", "brf_files_text, 1215, 640"})
    void oneLineStandsUnderTheText(String board, int width, int height) {
        open("desktop", "browser-form-desktop");
        page.setViewportSize(width, height);
        page.navigate("/boards/" + board + "/write");
        var editor = page.locator(board.equals("brf_files_rich") ? ".rich-editor.rich-ready" : "#article-body");
        assertThat(editor).isVisible();

        var card = page.locator("main section").boundingBox();
        var band = page.locator(".post-notice-form").boundingBox();
        org.assertj.core.api.Assertions.assertThat(List.of(band.x, band.y, band.width)).as("the notice is a band along the card's top")
                .isEqualTo(List.of(card.x, card.y, card.width));

        var text = page.locator(".text-box").boundingBox();
        var count = page.locator(".char-count[data-char-count-for=article-body]").boundingBox();
        org.assertj.core.api.Assertions.assertThat(count.y + count.height).as("the count is in the text's box")
                .isBetween(text.y + text.height - 16, text.y + text.height);
        org.assertj.core.api.Assertions.assertThat(count.x + count.width).as("at its right end")
                .isBetween(text.x + text.width - 24, text.x + text.width);

        var line = List.of(".attachment-add", ".post-send a", ".post-send button");
        var places = line.stream().map(this::place).toList();
        org.assertj.core.api.Assertions.assertThat(places).as("one line").extracting(place -> place[1]).containsOnly(places.getFirst()[1]);
        var send = page.locator(".post-send button").boundingBox();
        org.assertj.core.api.Assertions.assertThat(card.y + card.height - text.y - text.height)
                .as("nothing else is under the text: the line, its gap and the card's edge").isLessThan(send.height + 40);
        org.assertj.core.api.Assertions.assertThat(send.y + send.height).as("in sight").isLessThan(height);

        page.locator("#article-files").setInputFiles(new FilePayload[]{
                new FilePayload("보드.png", "image/png", TestPictures.png(60, 40)),
                new FilePayload("케이스.png", "image/png", TestPictures.png(40, 60)),
                new FilePayload("2026년 거래 전 확인할 것과 판매자 정보 정리 최종본.pdf", "application/pdf", new byte[]{1})});
        assertThat(page.locator(".attachment-photo img.attachment-thumb")).hasCount(2);
        assertThat(page.locator(".attachment-paper")).hasCount(1);
        assertThat(page.locator(".attachment-count")).hasText("3/5");
        org.assertj.core.api.Assertions.assertThat(line.stream().map(this::place).toList()).as("nothing moved")
                .usingRecursiveComparison().isEqualTo(places);
        expectNoSidewaysScroll(board + " at " + width);
        screenshot("post-form-" + board + "-" + width);

        page.locator("#title").fill("본문 없이 보내기");
        submit().click();
        var error = page.locator("#content-error");
        assertThat(error).hasText("내용을 입력하세요.");
        // In a small box under the first line, over the page: the text's own box stays as it was.
        assertThat(page.locator(".field-tip")).hasText("내용을 입력하세요.");
        assertThat(page.locator(".field-tip")).isInViewport();
        assertThat(page.locator(".attachment-new")).hasCount(3);
        screenshot("post-form-" + board + "-" + width + "-refused");
    }

    /** What a link is summarised as is not there while writing: the form says once when it comes, and goes on. */
    @ParameterizedTest
    @CsvSource({"brf_files_rich, 1215", "brf_files_rich, 360", "brf_files_text, 360"})
    void aLinkAloneOnALineSaysWhenItsSummaryComes(String board, int width) {
        when(ai.configured(any())).thenReturn(true);
        siteSettings().put(LinkSummarySettings.ENABLED_KEY, true);
        try {
            open(width < 640 ? "mobile" : "desktop", width < 640 ? "browser-form-mobile" : "browser-form-desktop");
            page.navigate("/boards/" + board + "/write");
            var rich = board.equals("brf_files_rich");
            var text = page.locator(rich ? ".rich-ready .rich-input" : "#article-body");
            var note = page.locator(".site-toast");
            text.click();
            page.mouse().move(0, 0);
            page.keyboard().insertText("보세요 https://news.example.com/a");
            page.keyboard().press("Enter");
            page.keyboard().insertText("https://www.instagram.com/reel/C9xAbCdEf12/");
            page.waitForTimeout(900);
            assertThat(note).hasCount(0);
            page.keyboard().press("Enter");
            page.keyboard().insertText("https://news.example.com/economy/202612/server");
            assertThat(note).containsText("10초쯤");
            assertThat(note).containsText("없을 수도 있습니다");
            var box = text.boundingBox();
            org.assertj.core.api.Assertions.assertThat(note.boundingBox().y).as("under the link's line").isBetween(box.y + 60, box.y + 160);
            expectNoSidewaysScroll("a link's note, " + width);
            screenshot("link-note-" + board + "-" + width);
            assertThat(note).isHidden(new com.microsoft.playwright.assertions.LocatorAssertions.IsHiddenOptions().setTimeout(10_000));
            page.keyboard().press("Enter");
            page.keyboard().insertText("https://news.example.com/b");
            page.waitForTimeout(900);
            assertThat(note).isHidden();
        } finally {
            siteSettings().put(LinkSummarySettings.ENABLED_KEY, false);
        }
    }

    /**
     * A phone has 취소 and 글쓰기 at the end of the line of the board's name, and at the foot of its screen one line with the
     * files' button at its start and the count (user decision 2026-12-28); chosen files stand under it.
     */
    @ParameterizedTest
    @ValueSource(strings = {"brf_files_rich", "brf_files_text"})
    void aPhoneSendsFromTheLineOfTheNameAndHasOneLineUnderTheText(String board) {
        open("mobile", "browser-form-mobile");
        page.navigate("/boards/" + board + "/write");
        assertThat(page.locator(board.equals("brf_files_rich") ? ".rich-editor.rich-ready" : "#article-body")).isVisible();
        var name = middle(".board-name-link");
        for (var button : List.of(".post-send a", ".post-send button")) {
            org.assertj.core.api.Assertions.assertThat(middle(button)).as(button + " on the line of the name").isCloseTo(name, within(2.0));
            org.assertj.core.api.Assertions.assertThat(place(button)[3]).as("room for a finger").isGreaterThanOrEqualTo(40);
        }
        var foot = middle(".attachment-add");
        org.assertj.core.api.Assertions.assertThat(middle(".char-count[data-char-count-for=article-body]")).as("one line").isCloseTo(foot, within(3.0));
        org.assertj.core.api.Assertions.assertThat(((Number) page.evaluate("document.querySelector('#content').getBoundingClientRect().bottom")).doubleValue() - foot)
                .as("the last line of the page, which the text fills").isLessThan(60);
        org.assertj.core.api.Assertions.assertThat(foot).isGreaterThan(740 * 0.75);
        var places = List.of(".attachment-add", ".post-send button").stream().map(this::place).toList();

        page.locator("#article-files").setInputFiles(new FilePayload[]{
                new FilePayload("보드.png", "image/png", TestPictures.png(60, 40)),
                new FilePayload("2026년 거래 전 확인할 것과 판매자 정보 정리 최종본.pdf", "application/pdf", new byte[]{1})});
        assertThat(page.locator(".attachment-new")).hasCount(2);
        org.assertj.core.api.Assertions.assertThat(List.of(".attachment-add", ".post-send button").stream().map(this::place).toList())
                .as("nothing moved").usingRecursiveComparison().isEqualTo(places);
        expectNoSidewaysScroll(board + " on a phone");
        screenshot("post-form-" + board + "-phone");

        page.locator("#title").fill("본문 없이 보내기");
        submit().click();
        assertThat(page.locator("#content-error")).hasText("내용을 입력하세요.");
        assertThat(page.locator(".attachment-new")).hasCount(2);
        screenshot("post-form-" + board + "-phone-refused");
    }

    private double middle(String part) {
        var box = page.locator(part).boundingBox();
        return box.y + box.height / 2;
    }

    /** The card is the only box (user decision 2026-12-27): its parts reach its edges without one of their own, their names stand
     *  in them while they are empty, and the line under what is written in shows where the cursor is. */
    @ParameterizedTest
    @CsvSource({"brf_rich, mobile", "brf_rich, desktop", "brf_text, mobile", "brf_text, desktop"})
    void theCardIsTheOnlyBox(String board, String screen) {
        open(screen, "browser-form-" + screen);
        page.navigate("/boards/" + board + "/write");
        var text = board.equals("brf_rich") ? text() : page.locator("#article-body");
        assertThat(text).isVisible();
        page.evaluate("document.activeElement.blur()");
        var card = page.locator("main section").boundingBox();
        double edge = screen.equals("mobile") ? 16 : 0; // A phone has no card: the lines are as wide as the text.
        for (var part : List.of(".title-row", ".text-box", ".post-foot")) {
            var box = page.locator(part).boundingBox();
            org.assertj.core.api.Assertions.assertThat(box.x - card.x).as("%s from the card's left edge", part).isBetween(0.0, edge + 1.5);
            org.assertj.core.api.Assertions.assertThat(card.width - box.width).as("%s to its right edge", part).isBetween(0.0, 2 * edge + 3);
        }
        for (var part : List.of("#title", board.equals("brf_rich") ? ".rich-editor" : "#article-body", ".text-box")) {
            assertThat(page.locator(part)).hasCSS("border-left-width", "0px");
            assertThat(page.locator(part)).hasCSS("border-top-width", "0px");
            assertThat(page.locator(part)).hasCSS("box-shadow", "none");
        }

        assertThat(page.locator("#title")).hasAttribute("placeholder", "제목");
        assertThat(page.locator("label[for=title] .sr-only")).hasText("(필수)");
        var empty = board.equals("brf_rich")
                ? "document.querySelector('.rich-input > p') && getComputedStyle(document.querySelector('.rich-input > p'), '::before').content"
                : "JSON.stringify(document.getElementById('article-body').placeholder)";
        org.assertj.core.api.Assertions.assertThat(page.evaluate(empty)).isEqualTo("\"내용\"");

        var titleLine = page.locator(".title-row");
        var textLine = page.locator(".post-foot");
        var quiet = (String) titleLine.evaluate("line => getComputedStyle(line).borderBottomColor");
        page.locator("#title").click();
        assertThat(titleLine).not().hasCSS("border-bottom-color", quiet);
        assertThat(textLine).hasCSS("border-top-color", quiet);
        text.click();
        assertThat(titleLine).hasCSS("border-bottom-color", quiet);
        assertThat(textLine).not().hasCSS("border-top-color", quiet);
        assertThat(page.locator(".text-box")).hasCSS("box-shadow", "none");
        assertThat(page.locator(".text-box")).hasCSS("background-color", "rgba(0, 0, 0, 0)");
        page.keyboard().type("본문");
        if (board.equals("brf_rich")) {
            org.assertj.core.api.Assertions.assertThat(page.evaluate(empty)).isEqualTo("none");
        }
        expectNoSidewaysScroll(board + " on " + screen);
        screenshot(screen + "-post-form-one-box-" + board);
    }

    /**
     * On a phone what a field is about waits behind its question mark (user decision 2026-12-27) and goes by a press
     * elsewhere or Escape; on a wide screen it stands beside the field. The files' button says "파일" in sight there only.
     */
    @ParameterizedTest
    @CsvSource({"mobile", "desktop"})
    void aFieldsNoteOpensByItsQuestionMarkOnAPhone(String screen) {
        open(screen, "browser-form-" + screen);
        page.navigate("/boards/brf_qna/write");
        assertThat(page.locator(".rich-editor.rich-ready")).isVisible();
        var ask = page.locator(".skin-field .press-note-ask");
        var note = page.locator("#extra-reward-note");
        var word = page.locator(".attachment-add > span").first().boundingBox();
        assertThat(page.locator(".attachment-add")).containsText("파일");
        if (screen.equals("desktop")) {
            assertThat(ask).isHidden();
            assertThat(note).isVisible();
            org.assertj.core.api.Assertions.assertThat(word.width).isGreaterThan(10);
            return;
        }
        org.assertj.core.api.Assertions.assertThat(word.width).isLessThan(2);
        assertThat(note).isHidden();
        var title = place("#title");
        var text = place(".text-box");
        ask.click();
        assertThat(note).isVisible();
        assertThat(ask).hasAttribute("aria-expanded", "true");
        org.assertj.core.api.Assertions.assertThat(place(".text-box")).as("the form stays as it was").isEqualTo(text);
        org.assertj.core.api.Assertions.assertThat(place("#title")).isEqualTo(title);
        org.assertj.core.api.Assertions.assertThat(note.evaluate("""
                note => { const box = note.getBoundingClientRect();
                    return [[box.left + 20, box.top + 10], [box.right - 20, box.bottom - 10]].every(([x, y]) => document.elementFromPoint(x, y) === note); }"""))
                .as("nothing of the form lies over the note").isEqualTo(true);
        expectNoSidewaysScroll("a field's note on " + screen);
        screenshot("mobile-post-form-note");
        page.locator("#title").click();
        assertThat(note).isHidden();
        ask.click();
        assertThat(note).isVisible();
        page.keyboard().press("Escape");
        assertThat(note).isHidden();
        ask.click();
        ask.click();
        assertThat(note).isHidden();
    }

    /** A skin's field is seen as one to write in: a faint ground and what is counted after it, in a line as high as the title's. */
    @ParameterizedTest
    @ValueSource(strings = {"mobile", "desktop"})
    void aSkinsFieldIsSeenAsABox(String screen) {
        open(screen, "browser-form-" + screen);
        page.navigate("/boards/brf_qna/write");
        assertThat(page.locator(".rich-editor.rich-ready")).isVisible();
        var field = page.locator("#extra-reward");
        var unit = page.locator(".skin-field-unit");
        assertThat(field).hasAttribute("placeholder", "채택 포인트");
        assertThat(field).not().hasCSS("background-color", "rgba(0, 0, 0, 0)");
        assertThat(field).hasCSS("border-top-color", "rgba(0, 0, 0, 0)");
        assertThat(unit).hasText("P");
        assertThat(unit).isVisible();
        org.assertj.core.api.Assertions.assertThat(place(".skin-field")[3]).as("the field's line").isEqualTo(place(".title-row")[3]);
        field.fill("500");
        expectNoSidewaysScroll("a skin's field on " + screen);
        screenshot(screen + "-post-form-skin-field");
    }

    /** Where a part of the form stands on the page. */
    private long[] place(String part) {
        var box = page.locator(part).boundingBox();
        return new long[]{Math.round(box.x), Math.round(box.y), Math.round(box.width), Math.round(box.height)};
    }

    /** Without scripts the form has the browser's own file box, with what the board takes, and a box to tick for each file to delete. */
    @Test
    void aPageWithoutScriptsTakesAndDeletesFiles() {
        openPage(new Browser.NewContextOptions().setViewportSize(360, 740).setJavaScriptEnabled(false));
        signInAs("browser-form-mobile", PASSWORD);
        page.navigate("/boards/brf_files_text/write");
        assertThat(page.locator(".attachment-add")).isHidden();
        assertThat(page.locator("#files-hint")).isVisible();
        assertThat(page.locator("#article-files")).isVisible();
        page.locator("#title").fill("스크립트 없이 쓴 글");
        page.locator("#article-body").fill("본문입니다.");
        page.locator("#article-files").setInputFiles(new FilePayload("memo.txt", "text/plain", new byte[]{1}));
        submit().click();
        var post = java.util.regex.Pattern.compile("/boards/brf_files_text/\\d+$");
        page.waitForURL(post);
        assertThat(page.locator(".attachment-file")).hasCount(1);

        page.navigate(page.url() + "/edit");
        expectNoSidewaysScroll("an edit without scripts");
        screenshot("post-form-without-scripts");
        page.locator(".attachment-remove-box input").check();
        submit().click();
        page.waitForURL(post);
        assertThat(page.locator(".attachment-file")).hasCount(0);
    }

    /** Such a computer may say that nothing hovers over its screen, though it has a mouse. */
    @Test
    void aWindowsComputerWithATouchScreenStartsInTheTitleToo() {
        openPage(new Browser.NewContextOptions().setViewportSize(1280, 800).setHasTouch(true)
                .setUserAgent("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Safari/537.36"));
        page.navigate("/login");
        org.assertj.core.api.Assertions.assertThat((Boolean) page.evaluate("matchMedia('(hover: hover)').matches")).isFalse();
        assertThat(page.locator("#username")).isFocused();
        signInAs("browser-form-desktop", PASSWORD);
        page.navigate("/boards/brf_rich");
        page.locator("a[href$='/boards/brf_rich/write']:visible").first().click();
        assertThat(page.locator("#title")).isFocused();
    }

    /** Typing starts at once in a new post; a phone's keyboard would cover the form, and an edit has its title already. */
    @Test
    void aNewPostStartsWithTheCursorInTheTitle() {
        open("desktop", "browser-form-desktop");
        for (var board : List.of("brf_rich", "brf_text")) {
            page.navigate("/boards/" + board);
            page.locator("a[href$='/boards/" + board + "/write']:visible").first().click();
            assertThat(page.locator("#title")).isFocused();
            assertThat(page.locator("#title")).isInViewport();
            assertThat(page.locator("main[data-no-popups]")).hasCount(1); // No popup covers it (PopupBrowserTest).
        }
        page.keyboard().type("누르지 않고 쓴 제목");
        assertThat(page.locator("#title")).hasValue("누르지 않고 쓴 제목");
        screenshot("post-form-cursor-in-title");
        page.locator("#article-body").fill("본문입니다.");
        submit().click();
        page.waitForURL(java.util.regex.Pattern.compile("/boards/brf_text/\\d+$"));
        page.navigate(page.url() + "/edit");
        assertThat(page.locator("#title")).not().isFocused();

        open("mobile", "browser-form-mobile");
        page.navigate("/boards/brf_text/write");
        assertThat(page.locator("#title")).not().isFocused();
    }

    @ParameterizedTest
    @ValueSource(strings = {"mobile", "desktop"})
    void enterInTheTitleGoesOnToTheText(String screen) {
        open(screen, "browser-form-" + screen);
        for (var board : new String[]{"brf_rich", "brf_text"}) {
            page.navigate("/boards/" + board + "/write");
            var text = board.equals("brf_rich") ? text() : page.locator("#article-body");
            assertThat(text).isVisible();
            var title = page.locator("#title");
            assertThat(title).hasAttribute("enterkeyhint", "next");
            title.click();
            page.keyboard().type("그래픽카드 사용기");
            page.keyboard().press("Enter");
            assertThat(text).isFocused();
            page.keyboard().type("본문입니다.");
            org.assertj.core.api.Assertions.assertThat(page.url()).as("not sent").endsWith("/boards/" + board + "/write");
        }
        assertThat(page.locator("#article-body")).hasValue("본문입니다.");
        // The button sends it, with Enter as well.
        submit().press("Enter");
        page.waitForURL(java.util.regex.Pattern.compile("/boards/brf_text/\\d+$"));
    }

    /** With plain text too, as in the web editor: what was written stays in sight, and so does the button. */
    @ParameterizedTest
    @CsvSource({"mobile, 360, 740", "desktop, 1215, 640"})
    void thePlainTextsBoxGrowsWithTheText(String screen, int width, int height) {
        open(screen, "browser-form-" + screen);
        page.setViewportSize(width, height);
        page.navigate("/boards/brf_text/write");
        var box = page.locator(".text-box");
        var text = page.locator("#article-body");
        double empty = box.boundingBox().height;
        text.fill("짧은 글");
        org.assertj.core.api.Assertions.assertThat(box.boundingBox().height).as("a short text leaves it as it was").isEqualTo(empty);
        text.fill("사양을 한 줄에 하나씩 적습니다.\n".repeat(60));
        org.assertj.core.api.Assertions.assertThat(box.boundingBox().height).isGreaterThan(1000);
        org.assertj.core.api.Assertions.assertThat((Boolean) text.evaluate("text => text.scrollHeight <= text.clientHeight"))
                .as("nothing scrolls inside it").isTrue();
        text.press("Control+End");
        page.keyboard().type("마지막 줄");
        if (screen.equals("desktop")) {
            assertThat(submit()).isInViewport();
        }
        screenshot(screen + "-post-form-long-text");
        text.fill("");
        org.assertj.core.api.Assertions.assertThat(box.boundingBox().height).isEqualTo(empty);
    }

    /** The page opens anew with the text, and why it was not taken is far below its beginning. */
    @ParameterizedTest
    @CsvSource({"brf_rich, mobile", "brf_rich, desktop", "brf_text, mobile", "brf_text, desktop"})
    void aLongTextRefusedByTheServerShowsWhy(String board, String screen) {
        open(screen, "browser-form-" + screen);
        page.navigate("/boards/" + board + "/write");
        page.locator("#title").fill("로그를 붙입니다");
        // The colours of a terminal come along as control characters.
        var log = "로그 한 줄입니다.\n".repeat(60) + "\u001b[31mFAILED\u001b[0m";
        var text = board.equals("brf_rich") ? text() : page.locator("#article-body");
        if (board.equals("brf_rich")) {
            Clipboard.paste(text, log);
        } else {
            text.fill(log);
        }
        page.waitForNavigation(() -> submit().click());
        assertThat(page.locator(".field-tip")).isInViewport();
        assertThat(text).isFocused();
        assertThat(text).containsText("FAILED");
        screenshot(screen + "-post-form-refused-" + board);
    }

    @Test
    void typingKeepsTheMemberSignedIn() {
        open("desktop", "browser-form-desktop");
        page.clock().install();
        startPost("brf_rich", "긴 사용기");
        var asked = new AtomicInteger();
        page.onRequest(request -> {
            if (request.url().endsWith("/signed-in")) {
                asked.incrementAndGet();
            }
        });
        page.keyboard().insertText("처음 쓰는 글");
        page.clock().fastForward("06:00");
        org.assertj.core.api.Assertions.assertThat(asked).as("a page left open signs out").hasValue(0);
        var answer = page.waitForResponse("**/signed-in", () -> page.keyboard().insertText(" 여섯 분 뒤"));
        org.assertj.core.api.Assertions.assertThat(answer.status()).isEqualTo(200);
        page.keyboard().insertText(" 바로 이어서");
        page.clock().fastForward("04:00");
        page.keyboard().insertText(" 네 분 뒤");
        expectLines(text(), "처음 쓰는 글 여섯 분 뒤 바로 이어서 네 분 뒤");
        org.assertj.core.api.Assertions.assertThat(asked).as("at most every five minutes").hasValue(1);
    }

    /** Also one turned after the post was sent: it is turned from the original, not from the copy the text shows. */
    @Test
    void aPictureOfThePostOpensItsOriginal() throws Exception {
        open("desktop", "browser-form-desktop");
        startPost("brf_rich", "벤치마크 화면");
        page.keyboard().insertText("점수표");
        choose(pictures(240));
        assertThat(photo(0)).isVisible();
        var post = sent("brf_rich");
        // The post shows a copy as wide as the board shows pictures.
        expectLines(post, "점수표", "사진 100");
        org.assertj.core.api.Assertions.assertThat(originalSize(post)).isEqualTo("240x20");
        org.assertj.core.api.Assertions.assertThat(page.url()).as("the post stays open").doesNotContain("/original");

        page.navigate(page.url() + "/edit");
        photo(0).click();
        page.locator("button[aria-label='사진을 오른쪽으로 90도 돌리기']").click();
        expectLines(text(), "점수표", "사진 20", "");
        // Narrower than the board shows pictures, so the text shows the original itself and there is nothing to open.
        var turned = sent("brf_rich");
        org.assertj.core.api.Assertions.assertThat(naturalSize(turned.locator("img"))).isEqualTo("20x240");
        assertThat(turned.locator("a.rich-original")).hasCount(0);
    }

    /** Opens the original in the window over the post with a click on the picture; its size. */
    private Object originalSize(Locator post) {
        post.locator("img").click();
        var original = page.locator("dialog.photo-window img");
        assertThat(original).isVisible();
        assertThat(original).hasAttribute("src", Pattern.compile("/original$"));
        return naturalSize(original);
    }

    private static Object naturalSize(Locator picture) {
        return picture.evaluate("async img => { await img.decode(); return img.naturalWidth + 'x' + img.naturalHeight; }");
    }
}
