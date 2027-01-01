package com.javaboard.browser;

import com.javaboard.support.BrowserTest;
import com.javaboard.support.TestPictures;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Route;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

/**
 * What is copied elsewhere and pasted into the web editor: a spreadsheet's cells become a table, not a picture of it,
 * with its merged cells and at most as large as a post keeps; Word's lists and pictures are the post's own;
 * a memo pad's text keeps its blank lines, in the post too; and what stays behind is told.
 */
@BrowserTest
class EditorPasteBrowserTest extends EditorBrowserTestSupport {

    private static final String BOARD = "brt_board";

    @BeforeAll
    void seed() {
        members().member("browser-paste", PASSWORD, "붙이는이");
        board(BOARD, true, false);
    }

    @BeforeEach
    void startWriting() {
        open("desktop", "browser-paste");
        startPost(BOARD, "붙여 넣은 글");
    }

    /** Pastes what another program copied; a spreadsheet and a word processor give a picture of it as well. */
    private void paste(String html, String plain, boolean picture) {
        Clipboard.paste(text(), plain, html, picture ? TestPictures.png(8, 8) : new byte[0]);
    }

    private void paste(String html, String plain, String rtf) {
        Clipboard.paste(text(), plain, html, rtf, new byte[0]);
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
        org.assertj.core.api.Assertions.assertThat(rows(table)).as("merged cells as they were")
                .containsExactly("쿨러 온도", "NH|D15|62", "U12A|64");
        assertThat(notice()).isHidden();

        var shown = sent(BOARD).locator("table");
        org.assertj.core.api.Assertions.assertThat(rows(shown)).containsExactly("쿨러 온도", "NH|D15|62", "U12A|64");
        assertThat(shown.locator("td").first()).hasAttribute("colspan", "3");
        assertThat(shown.locator("td").nth(1)).hasAttribute("rowspan", "2");
    }

    @Test
    void whatASheetHidesStaysHiddenAndItsNumbersStayAtTheRight() {
        paste("<style><!-- .xl65 {text-align:center; font-weight:700;} --></style><table><col><col style='display:none;mso-width-source:userset'><col>"
                + "<tr><td class=xl65>품목</td><td>원가</td><td class=xl65>값</td></tr>"
                + "<tr height=0 style='display:none'><td rowspan=2>램</td><td>1</td><td>숨긴 줄</td></tr>"
                + "<tr><td align=right>2</td><td align=right>1,234,000</td></tr>"
                + "<tr><td colspan=3>00123</td></tr></table>", "품목", true);
        org.assertj.core.api.Assertions.assertThat(rows(text().locator("table"))).containsExactly("품목|값", "램|1,234,000", "00123");
        var shown = sent(BOARD).locator("table");
        org.assertj.core.api.Assertions.assertThat(rows(shown)).containsExactly("품목|값", "램|1,234,000", "00123");
        assertThat(shown.locator("td").first().locator("p")).hasCSS("text-align", "center");
        assertThat(shown.locator("td").first().locator("strong")).hasText("품목");
        assertThat(shown.locator("td").nth(3).locator("p")).hasCSS("text-align", "right");
        assertThat(shown.locator("td").last()).hasAttribute("colspan", "2");
        screenshot("desktop-editor-sheet-pasted");
    }

    /** A line of a list as Word copies it: a paragraph with its mark written before it. */
    private static String listed(String list, int level, String mark, String words) {
        return "<p class=MsoListParagraph style='margin-left:40.0pt;text-indent:-20.0pt;mso-list:" + list + " level" + level
                + " lfo1'><![if !supportLists]><span lang=EN-US><span style='mso-list:Ignore'>" + mark
                + "<span style='font:7.0pt \"Times New Roman\"'>&nbsp;&nbsp; </span></span></span><![endif]>" + words + "</p>\n";
    }

    @Test
    void wordsListsAndLargestHeadingAreTheOnesOfThePost() {
        paste("<h1>조립 순서</h1>" + listed("l0", 1, "1.", "보드") + listed("l0", 2, "가.", "나사")
                + listed("l1", 3, "<span style='font-family:Wingdings'>l</span>", "아홉 개") + listed("l0", 1, "2.", "램")
                + "<p class=MsoNormal>쉬었다가</p>" + listed("l0", 1, "3.", "전원") + listed("l2", 1, "제1조", "목적"), "조립 순서", true);
        expectWordsLists(text());
        expectWordsLists(sent(BOARD));
    }

    private void expectWordsLists(Locator words) {
        assertThat(words.locator("h2")).hasText("조립 순서");
        assertThat(words.locator("ol > li > ol > li > ul > li")).hasText("아홉 개");
        assertThat(words.locator("ol").first().locator("> li")).hasCount(2);
        assertThat(words.locator("ol[start='3']")).hasText("전원");
        assertThat(words.locator("> p").filter(new Locator.FilterOptions().setHasText("제1조"))).hasCount(1);
    }

    private static String inRtf(byte[] picture) {
        return "{\\*\\shppict{\\pict{\\*\\picprop}\\picwgoal6000\\pichgoal4500\\pngblip{\\*\\blipuid 00ff}\n"
                + java.util.HexFormat.of().formatHex(picture) + "}}{\\nonshppict{\\pict\\wmetafile8 0102}}";
    }

    @Test
    void wordsPicturesGoInWhereTheyStood() {
        var image = "<img width=400 height=300 src=\"file:///C:/Temp/clip_image00%d.png\">";
        paste("<p class=MsoNormal>앞에서 본 모습</p><p class=MsoNormal>" + image.formatted(1) + "</p><p class=MsoNormal>뒤</p>"
                + "<table><tr><td><p class=MsoNormal>옆</p></td><td><p class=MsoNormal>" + image.formatted(2) + "</p></td></tr></table><p>끝</p>",
                "앞에서 본 모습", "{\\rtf1\\ansi " + inRtf(TestPictures.png(40, 30)) + inRtf(TestPictures.png(80, 30)) + "}");
        assertThat(text().locator("> figure img")).hasAttribute("width", "40");
        assertThat(text().locator("td figure img")).hasAttribute("width", "80");
        assertThat(text().locator("td").last().locator("> p")).hasCount(0);
        org.assertj.core.api.Assertions.assertThat(text().innerText()).as("no mark of a picture's place").doesNotContain("\uE0FF");
        assertThat(notice()).isHidden();
        page.keyboard().insertText("까지");
        var post = sent(BOARD);
        assertThat(post.locator("img")).hasCount(2);
        assertThat(post.locator("p").last()).hasText("끝까지");
    }

    @Test
    void undoingWordsPasteLeavesNothingOfIt() {
        paste("<p>그림</p><p><img width=400 height=300 src=\"file:///C:/1.png\"></p>", "그림",
                "{\\rtf1\\ansi " + inRtf(TestPictures.png(40, 30)) + "}");
        assertThat(text().locator("figure img")).hasCount(1);
        page.keyboard().press("Control+z");
        page.keyboard().press("Control+z");
        assertThat(text().locator("figure")).hasCount(0);
        org.assertj.core.api.Assertions.assertThat(text().innerText().strip()).isEmpty();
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

    /** The players and the server's answer about TikTok's short address, which are not on this machine. */
    private void videos() {
        context.route(Pattern.compile("https://www\\.(tiktok|youtube-nocookie)\\.com/.*"), route -> route.fulfill(
                new Route.FulfillOptions().setStatus(200).setContentType("text/html").setBody("")));
        context.route("**/editor/video?url=*", route -> {
            boolean known = route.request().url().contains("ZSgood11");
            route.fulfill(new Route.FulfillOptions().setStatus(known ? 200 : 400).setContentType("application/json")
                    .setBody(known ? "{\"id\":\"7234567890123456789\"}" : "{\"detail\":\"찾지 못했습니다.\"}"));
        });
    }

    @Test
    void aVideosAddressOnAnEmptyLineBecomesTheVideo() {
        videos();
        page.keyboard().insertText("조립 영상");
        page.keyboard().press("Enter");
        paste("", "https://youtu.be/dQw4w9WgXcQ", false);
        assertThat(text().locator(".editor-youtube iframe")).hasCount(1);
        assertThat(text().locator("a")).hasCount(0);
        page.keyboard().insertText("여기까지");
        expectLines(text(), "조립 영상", "", "여기까지");
        paste("", "https://vt.tiktok.com/ZSgood11/", false);
        expectLines(text(), "조립 영상", "", "여기까지https://vt.tiktok.com/ZSgood11/");

        page.keyboard().press("Enter");
        paste("", "https://vt.tiktok.com/ZSgood11/", false);
        assertThat(text().locator(".editor-tiktok iframe")).hasCount(1);

        var post = sent(BOARD);
        assertThat(post.locator(".editor-youtube iframe")).hasCount(1);
        assertThat(post.locator(".editor-tiktok iframe")).hasCount(1);
    }

    /** Edge and Whale give the page's title as a link along with the address (user decision 2027-01-01). */
    @Test
    void anAddressBarsCopyIsItsAddressAndNotThePagesTitle() {
        var address = "https://news.example.com/article/421/0009375334?a=1&b=2";
        var copied = "<html><body><!--StartFragment--><a href=\"https://news.example.com/article/421/0009375334?a=1&amp;b=2\">전월세 대책 가동</a><!--EndFragment--></body></html>";
        paste(copied, address, false);
        assertThat(text().locator("a")).hasText(address);
        assertThat(text().locator("a")).hasAttribute("href", address);
        page.keyboard().press("Enter");
        paste("<a href=\"https://news.example.com/b\">기사 제목</a>", "기사 제목", false);
        page.keyboard().press("Enter");
        page.keyboard().insertText("여기");
        page.keyboard().press("Shift+Home");
        // The editor hears of a selection a moment later than the browser.
        page.waitForTimeout(200);
        paste(copied, address, false);
        expectLines(text(), address, "기사 제목", "여기");
        assertThat(text().locator("a").last()).hasAttribute("href", address);

        assertThat(sent(BOARD).locator("a").first()).hasText(address);
    }

    @Test
    void undoingAPastedVideoLeavesItsAddress() {
        videos();
        paste("", "https://www.youtube.com/watch?v=dQw4w9WgXcQ", false);
        assertThat(text().locator(".editor-youtube")).hasCount(1);
        page.keyboard().press("Control+z");
        assertThat(text().locator(".editor-youtube")).hasCount(0);
        assertThat(text().locator("a")).hasText("https://www.youtube.com/watch?v=dQw4w9WgXcQ");
    }

    @Test
    void anAddressThatLeadsToNoVideoStaysALink() {
        videos();
        page.waitForResponse("**/editor/video?url=*", () -> paste("", "https://vt.tiktok.com/ZSgone11/", false));
        assertThat(text().locator("a")).hasText("https://vt.tiktok.com/ZSgone11/");
        assertThat(text().locator(".editor-tiktok")).hasCount(0);
    }
}
