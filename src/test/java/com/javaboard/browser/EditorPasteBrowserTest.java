package com.javaboard.browser;

import com.javaboard.support.BrowserTest;
import com.microsoft.playwright.Locator;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

/**
 * What is copied elsewhere and pasted into the web editor: a spreadsheet's cells become a table, not a picture of it,
 * with every cell in its column and at most as large as a post keeps; a memo pad's text keeps its blank lines, in the
 * post too; and what stays behind is told.
 */
@BrowserTest
class EditorPasteBrowserTest extends EditorBrowserTestSupport {

    private static final String BOARD = "brt_board";

    @BeforeAll
    void seed() {
        members().member("browser-paste", PASSWORD, "붙이는이");
        board(BOARD, 300, false);
    }

    @BeforeEach
    void startWriting() {
        open("desktop", "browser-paste");
        startPost(BOARD, "붙여 넣은 글");
    }

    /** Pastes what another program copied; a spreadsheet and a word processor give a picture of it as well. */
    private void paste(String html, String plain, boolean picture) {
        text().evaluate("""
                (text, { html, plain, picture }) => {
                    const copied = new DataTransfer();
                    if (html) copied.setData('text/html', html);
                    if (plain) copied.setData('text/plain', plain);
                    if (picture) copied.items.add(new File([new Uint8Array(8)], 'image.png', { type: 'image/png' }));
                    text.dispatchEvent(new ClipboardEvent('paste', { clipboardData: copied, bubbles: true, cancelable: true }));
                }""", Map.of("html", html, "plain", plain, "picture", picture));
    }

    /** The table's rows, the words of each cell between bars. */
    @SuppressWarnings("unchecked")
    private static List<String> rows(Locator table) {
        return (List<String>) table.evaluate("table => [...table.rows].map(row => [...row.cells].map(cell => cell.innerText.trim()).join('|'))");
    }

    private static String table(int rows, int columns) {
        return IntStream.rangeClosed(1, rows).mapToObj(row -> IntStream.rangeClosed(1, columns)
                        .mapToObj(column -> "<td>" + row + "-" + column + "</td>").collect(Collectors.joining("", "<tr>", "</tr>")))
                .collect(Collectors.joining("", "<table>", "</table>"));
    }

    @Test
    void aSpreadsheetsCellsBecomeATable() {
        paste("<table><tr><td colspan=3>쿨러 온도</td></tr><tr><td rowspan=2>NH</td><td>D15</td><td>62</td></tr>"
                + "<tr><td>U12A</td><td>64</td></tr></table>", "쿨러 온도", true);
        var table = text().locator("table");
        assertThat(table).hasCount(1);
        assertThat(text().locator("img")).hasCount(0);
        org.assertj.core.api.Assertions.assertThat(rows(table)).as("each cell in its column, merged ones apart")
                .containsExactly("쿨러 온도||", "NH|D15|62", "|U12A|64");
        assertThat(notice()).isHidden();

        var shown = sent(BOARD).locator("table");
        org.assertj.core.api.Assertions.assertThat(rows(shown)).containsExactly("쿨러 온도||", "NH|D15|62", "|U12A|64");
    }

    @Test
    void oneCellOfASpreadsheetIsItsWords() {
        page.keyboard().insertText("온도는 ");
        paste("<table><tr><td>62도</td></tr></table>", "62도", true);
        expectLines(text(), "온도는 62도");
    }

    @Test
    void aTableLargerThanAPostKeepsIsCutAndThatIsTold() {
        paste(table(31, 12), "", false);
        assertThat(notice()).hasText("표는 30줄, 10칸까지 들어갑니다. 넘는 부분은 넣지 않았습니다.");
        var rows = rows(text().locator("table"));
        org.assertj.core.api.Assertions.assertThat(rows).hasSize(30);
        org.assertj.core.api.Assertions.assertThat(rows.getLast()).endsWith("|30-10");
        screenshot("desktop-editor-table-cut");
    }

    @Test
    void aMemoPadsBlankLinesStayInThePostToo() {
        paste("", "구성품\r\n본체와 나사\r\n\r\n조립\r\n", false);
        expectLines(text(), "구성품", "본체와 나사", "", "조립");
        var post = sent(BOARD);
        expectLines(post, "구성품", "본체와 나사", "", "조립");
        org.assertj.core.api.Assertions.assertThat(post.locator("p").nth(2).boundingBox().height).as("as high as a line")
                .isGreaterThan(15);
    }

    @Test
    void picturesInCopiedTextStayBehindAndThatIsTold() {
        paste("<p>옆판은 유리입니다.</p><img src=\"https://photos.example/1.jpg\" width=\"900\"><p>뒷판</p>", "옆판은 유리입니다.", false);
        expectLines(text(), "옆판은 유리입니다.", "뒷판");
        assertThat(notice()).hasText("붙여 넣은 글의 사진 1장은 들어가지 않았습니다. 이미지 버튼으로 넣어 주세요.");
    }
}
