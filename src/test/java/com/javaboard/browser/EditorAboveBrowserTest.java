package com.javaboard.browser;

import com.javaboard.support.BrowserTest;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Mouse;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Map;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

/**
 * Writing above a picture: a place to begin a line is in sight over one that opens the text and between two, the
 * picture's own button begins one too, and a line that was begun and left empty stays out of the text and the post.
 */
@BrowserTest
class EditorAboveBrowserTest extends EditorBrowserTestSupport {

    private static final String BOARD = "bab_board";

    @BeforeAll
    void seed() {
        members().members(PASSWORD, Map.of("browser-above-mobile", "위에폰", "browser-above-desktop", "위에컴"));
        board(BOARD, true, false);
    }

    private Locator places() {
        return text().locator(".rich-above");
    }

    private void press(String screen, Locator place) {
        if (screen.equals("mobile")) {
            place.tap();
        } else {
            place.click();
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"mobile", "desktop"})
    void aLineIsBegunOverAPictureAndBetweenTwo(String screen) throws Exception {
        open(screen, "browser-above-" + screen);
        startPost(BOARD, "사진부터 넣은 글");
        assertThat(places()).hasCount(0);
        choose(pictures(40, 50, 60));
        expectLines(text(), "사진 40", "사진 50", "사진 60", "");
        assertThat(places()).hasCount(3);
        screenshot(screen + "-editor-above");
        expectNoSidewaysScroll(screen + "-editor-above");

        press(screen, places().first());
        var keyboard = new ComposingKeyboard(page);
        keyboard.type("ㅇ", "위", "윗");
        page.keyboard().insertText("글");
        expectLines(text(), "윗글", "사진 40", "사진 50", "사진 60", "");
        press(screen, places().first());
        keyboard.type("ㅅ", "사", "사");
        page.keyboard().insertText("이");
        expectLines(text(), "윗글", "사진 40", "사이", "사진 50", "사진 60", "");
        assertThat(places()).hasCount(1);

        // Begun, and sent without a word in it.
        press(screen, places().first());
        expectLines(text(), "윗글", "사진 40", "사이", "사진 50", "", "사진 60", "");
        expectLines(sent(BOARD), "윗글", "사진 40", "사이", "사진 50", "사진 60");
    }

    @Test
    void aLineLeftEmptyGoesAgainAndOneMoreEnterKeepsIt() throws Exception {
        open("desktop", "browser-above-desktop");
        startPost(BOARD, "쓰다 만 줄");
        choose(pictures(40, 50));
        expectLines(text(), "사진 40", "사진 50", "");
        // Right below the tools as well.
        var first = places().first().boundingBox();
        page.mouse().click(first.x + 200, first.y - 8, new Mouse.ClickOptions());
        expectLines(text(), "", "사진 40", "사진 50", "");
        photo(1).click();
        expectLines(text(), "사진 40", "사진 50", "");

        places().last().click();
        choose(pictures(60));
        expectLines(text(), "사진 40", "사진 60", "", "사진 50", "");
        page.keyboard().press("ArrowDown");
        expectLines(text(), "사진 40", "사진 60", "사진 50", "");

        places().last().click();
        page.keyboard().press("Enter");
        photo(0).click();
        expectLines(text(), "사진 40", "사진 60", "", "", "사진 50", "");
    }

    /** Chrome puts letters without a key press into the first line it thinks it sees. */
    @ParameterizedTest
    @ValueSource(strings = {"mobile", "desktop"})
    void writingOnBelowThePicturesStaysBelow(String screen) throws Exception {
        open(screen, "browser-above-" + screen);
        startPost(BOARD, "이어 쓰는 글");
        choose(pictures(40, 50));
        expectLines(text(), "사진 40", "사진 50", "");
        page.keyboard().insertText("아래");
        expectLines(text(), "사진 40", "사진 50", "아래");
        page.keyboard().press("Enter");
        choose(pictures(60));
        expectLines(text(), "사진 40", "사진 50", "아래", "사진 60", "");
        var bold = page.locator(".rich-toolbar [aria-label^='굵게']");
        bold.click();
        // A syllable begun right below a picture is one syllable, and as bold as was asked for.
        new ComposingKeyboard(page).type("ㅇ", "여", "옆");
        expectLines(text(), "사진 40", "사진 50", "아래", "사진 60", "옆");
        assertThat(text().locator("strong")).hasText("옆");
    }

    @ParameterizedTest
    @ValueSource(strings = {"mobile", "desktop"})
    void thePicturesButtonBeginsALineOverIt(String screen) throws Exception {
        open(screen, "browser-above-" + screen);
        startPost(BOARD, "단추로 쓴 글");
        page.keyboard().insertText("앞글");
        choose(pictures(40, 50));
        expectLines(text(), "앞글", "사진 40", "사진 50", "");
        var button = page.locator(".rich-photo-tools button[aria-label='사진 위에 글 쓰기']");
        photo(0).click();
        screenshot(screen + "-editor-above-button");
        expectNoSidewaysScroll(screen + "-editor-above-button");
        button.click();
        expectLines(text(), "앞글", "", "사진 40", "사진 50", "");
        photo(1).click();
        expectLines(text(), "앞글", "사진 40", "사진 50", "");
        button.click();
        page.keyboard().insertText("가운데");
        expectLines(text(), "앞글", "사진 40", "가운데", "사진 50", "");

        // Over the whole line when it stands beside another. A moment later: not a double click for the editor.
        page.waitForTimeout(600);
        photo(1).click();
        page.locator(".rich-photo-tools button[aria-label='사진을 위로 옮기기']").click();
        page.locator(".rich-photo-tools button[aria-label^='다음 사진과']").click();
        assertThat(text().locator(".rich-row img")).hasCount(2);
        button.click();
        page.keyboard().insertText("둘 위에");
        expectLines(sent(BOARD), "앞글", "둘 위에", "사진 40", "가운데");
    }
}
