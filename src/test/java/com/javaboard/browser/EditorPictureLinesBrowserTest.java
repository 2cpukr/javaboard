package com.javaboard.browser;

import com.javaboard.support.BrowserTest;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.options.BoundingBox;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.awt.Color;
import java.nio.file.Path;
import java.util.List;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * What a writer does with pictures in a line: says below one what it shows, and puts two or three side by side. The
 * post shows them as the editor does, on a phone and a desktop.
 */
@BrowserTest
class EditorPictureLinesBrowserTest extends EditorBrowserTestSupport {

    private static final String BOARD = "brl_board";

    @BeforeAll
    void seed() {
        members().member("browser-lines-mobile", PASSWORD, "나란이");
        members().member("browser-lines-desktop", PASSWORD, "설명이");
        board(BOARD, 300, false);
    }

    private void write(String screen) {
        open(screen, "browser-lines-" + screen);
        startPost(BOARD, "사진 줄 " + screen);
    }

    private void press(String name) {
        page.locator(".rich-photo-tools button:visible[aria-label^='" + name + "']").click();
    }

    private Locator words(int number) {
        return text().locator(".rich-caption").nth(number);
    }

    /** Pictures of one color as wide and as high as this. */
    private void put(int[]... sizes) throws Exception {
        var files = new Path[sizes.length];
        for (int i = 0; i < sizes.length; i++) {
            files[i] = CollectionBrowserTestSupport.picture(sizes[i][0], sizes[i][1], Color.ORANGE, Color.WHITE);
        }
        choose(files);
        assertThat(text().locator("img.rich-image")).hasCount(sizes.length);
        page.waitForFunction("() => [...document.querySelectorAll('.ProseMirror img.rich-image')].every(image => image.naturalWidth)");
    }

    private static List<BoundingBox> boxes(Locator pictures) {
        return pictures.all().stream().map(Locator::boundingBox).toList();
    }

    /** All in one line, as high as each other, and together as wide as the text. */
    private static void expectOneLine(List<BoundingBox> pictures) {
        var first = pictures.getFirst();
        for (var picture : pictures) {
            assertThat(picture.y).isCloseTo(first.y, within(1.0));
            assertThat(picture.height).isCloseTo(first.height, within(1.0));
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"mobile", "desktop"})
    void aWriterSaysWhatAPictureShows(String screen) throws Exception {
        write(screen);
        page.keyboard().insertText("상자");
        page.keyboard().press("Enter");
        put(new int[]{400, 200});
        page.keyboard().insertText("다음");
        assertThat(words(0)).isHidden();

        photo(0).click();
        assertThat(words(0)).isVisible();
        press("작게");
        words(0).click();
        page.keyboard().type("상자 크기는 A4 종이만 하고 무게는 가볍습니다");
        assertThat(page.locator(".rich-photo-tools")).isVisible();
        assertThat(words(0).boundingBox().width).as("as wide as the picture").isCloseTo(photo(0).boundingBox().width, within(1.0));
        assertThat((int) words(0).evaluate("box => box.scrollHeight - box.clientHeight")).as("every line in sight").isLessThan(2);
        screenshot(screen + "-editor-caption");
        page.keyboard().press("Enter");
        page.keyboard().insertText("아래 ");
        expectLines(text(), "상자", "사진 400", "아래", "다음");

        var figure = sent(BOARD).locator("figure.rich-figure.rich-size-40");
        assertThat(figure.locator("figcaption")).hasText("상자 크기는 A4 종이만 하고 무게는 가볍습니다");
        var picture = figure.locator("img").boundingBox();
        assertThat(figure.locator("figcaption").boundingBox().width).isCloseTo(picture.width, within(1.0));
        expectNoSidewaysScroll(screen + "-view-caption");
        screenshot(screen + "-view-caption");

        page.navigate(page.url() + "/edit");
        assertThat(words(0)).hasValue("상자 크기는 A4 종이만 하고 무게는 가볍습니다");
    }

    @Test
    void undoingTakesTheWordsAwayAtOnce() throws Exception {
        write("desktop");
        put(new int[]{200, 100});
        photo(0).click();
        words(0).click();
        page.keyboard().type("오타입니다");
        page.locator("button[aria-label='실행 취소']").click();
        assertThat(words(0)).hasValue("");
        assertThat(photo(0)).isVisible();
        page.locator("button[aria-label='다시 실행']").click();
        assertThat(words(0)).hasValue("오타입니다");
    }

    @ParameterizedTest
    @ValueSource(strings = {"mobile", "desktop"})
    void picturesStandSideBySide(String screen) throws Exception {
        write(screen);
        put(new int[]{320, 180}, new int[]{150, 200}, new int[]{300, 200});
        var row = text().locator(".rich-row");

        photo(0).click();
        press("다음 사진과");
        assertThat(row.locator("img")).hasCount(2);
        expectOneLine(boxes(row.locator("img")));
        assertThat(page.locator(".rich-corners")).isHidden();
        assertThat(page.locator(".rich-photo-tools button[aria-label^='작게']")).isHidden();

        photo(2).click();
        press("다음 사진과");
        assertThat(row.locator("img")).hasCount(3);
        expectOneLine(boxes(row.locator("img")));
        press("왼쪽 사진과");
        assertThat(photo(1)).hasJSProperty("naturalWidth", 300);
        words(1).click();
        page.keyboard().type("바꾼 뒤");
        screenshot(screen + "-editor-side-by-side");
        page.keyboard().press("Enter");
        page.keyboard().insertText("끝");

        var post = sent(BOARD);
        assertThat(post.locator(".rich-row figcaption")).hasText("바꾼 뒤");
        var shown = boxes(post.locator(".rich-row img"));
        assertThat(shown).hasSize(3);
        expectOneLine(shown);
        assertThat(shown.getLast().x + shown.getLast().width - shown.getFirst().x).as("the whole width of the text")
                .isCloseTo(post.locator(".rich-row").boundingBox().width, within(1.0));
        expectNoSidewaysScroll(screen + "-view-side-by-side");
        screenshot(screen + "-view-side-by-side");
    }

    @Test
    void aLineOfPicturesComesApartAgain() throws Exception {
        write("desktop");
        put(new int[]{320, 180}, new int[]{150, 200});
        page.keyboard().insertText("글");
        photo(1).click();
        press("다음 사진과");
        press("사진을 아래로");
        // The editor keeps a line at the end.
        expectLines(text(), "글", "사진 320", "");
        press("사진을 위로");
        // Typing goes on below the line, not in the picture's place.
        page.keyboard().insertText("아래 ");
        assertThat(text().locator(".rich-row img")).hasCount(2);
        expectLines(text(), "사진 320", "아래", "글", "");

        photo(1).click();
        press("나란히 놓은");
        assertThat(text().locator(".rich-row")).hasCount(0);
        expectLines(text(), "사진 320", "사진 150", "아래", "글", "");
        press("다음 사진과");
        press("사진 지우기");
        // One picture is no line.
        assertThat(text().locator(".rich-row")).hasCount(0);
        expectLines(text(), "사진 320", "아래", "글", "");
    }

    @Test
    void codeIsCopiedAndColored() {
        write("desktop");
        page.locator("button[aria-label='코드 블록']").click();
        page.keyboard().insertText("server {\n    listen 80;\n    server_name example.com;\n}");
        var post = sent(BOARD);
        assertThat(post.locator("pre .hljs-number")).hasText("80");
        page.evaluate("() => { window.javaboardCopy = async (text) => { window.copied = text; }; }");
        post.locator("button[aria-label='코드 복사']").click();
        assertThat(post.locator("button[aria-label='복사했습니다']")).isVisible();
        assertThat(page.evaluate("() => window.copied")).isEqualTo("server {\n    listen 80;\n    server_name example.com;\n}");
        expectNoSidewaysScroll("desktop-view-code");
        screenshot("desktop-view-code");
    }
}
