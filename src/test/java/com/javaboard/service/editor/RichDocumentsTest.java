package com.javaboard.service.editor;

import com.javaboard.exception.BusinessException;
import com.javaboard.service.editor.RenderContext.ImageView;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import java.time.Duration;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * The editor's documents as the server keeps and shows them: only known, allowed parts with checked attributes; HTML
 * only written by the site; features switched off disappear from stored documents too; size limits.
 */
@SpringJUnitConfig(RichDocumentsTest.Parts.class)
class RichDocumentsTest {

    @Configuration
    @ComponentScan("com.javaboard.service.editor.parts")
    @Import({DocumentSchema.class, RichDocuments.class})
    static class Parts {
        @Bean
        EditorFeatures editorFeatures() {
            return mock(EditorFeatures.class);
        }
    }

    @Autowired
    private RichDocuments documents;

    @Autowired
    private DocumentSchema schema;

    @Autowired
    private EditorFeatures features;

    private final Set<String> allowed = new HashSet<>();

    @BeforeEach
    void allowEverything() {
        allowed.clear();
        schema.features().forEach(feature -> allowed.add(feature.key()));
        when(features.allowed()).thenAnswer(call -> new HashSet<>(allowed));
    }

    private static String doc(String content) {
        return "{\"type\":\"doc\",\"content\":[" + content + "]}";
    }

    private static String paragraph(String content) {
        return "{\"type\":\"paragraph\",\"content\":[" + content + "]}";
    }

    private static String text(String text) {
        return "{\"type\":\"text\",\"text\":\"" + text + "\"}";
    }

    private static String marked(String text, String marks) {
        return "{\"type\":\"text\",\"text\":\"" + text + "\",\"marks\":[" + marks + "]}";
    }

    private String html(String json) {
        return documents.render(documents.check(json).json(), RenderContext.NONE);
    }

    @Test
    void textIsEscapedAndUnknownNodesGiveUpOnlyTheirText() {
        var html = html(doc(paragraph(text("<script>alert(1)</script> & \\\"q\\\""))
                + ",{\"type\":\"script\",\"content\":[" + text("안쪽") + "]}"
                + ",{\"type\":\"iframe\",\"attrs\":{\"src\":\"https://evil.example\"}}"
                + ",{\"type\":\"paragraph\",\"attrs\":{\"style\":\"color:red\",\"onclick\":\"x()\",\"class\":\"evil\"},\"content\":["
                + text("문단") + "]}"));
        assertThat(html).isEqualTo("<p>&lt;script&gt;alert(1)&lt;/script&gt; &amp; &quot;q&quot;</p><p>안쪽</p><p>문단</p>")
                .doesNotContain("iframe", "style", "onclick", "evil");
    }

    @Test
    void charactersThatTurnTheTextAroundAreLeftOut() {
        assertThat(documents.check(doc("{\"type\":\"paragraph\",\"content\":[" + text("앞\u202E뒤") + "]}")).text()).isEqualTo("앞뒤");
    }

    @Test
    void marksLinksColorsAndAlignmentBecomeFixedTagsAndClasses() {
        var json = doc("{\"type\":\"paragraph\",\"attrs\":{\"textAlign\":\"center\"},\"content\":["
                + marked("굵게", "{\"type\":\"bold\"},{\"type\":\"bold\"},{\"type\":\"unknownMark\"}") + ","
                + marked("빨강", "{\"type\":\"textColor\",\"attrs\":{\"color\":\"red\"}}") + ","
                + marked("마음대로", "{\"type\":\"textColor\",\"attrs\":{\"color\":\"#ff0000;background:url(x)\"}}") + ","
                + marked("링크", "{\"type\":\"link\",\"attrs\":{\"href\":\"https://example.com/a?b=1\"}}") + ","
                + marked("나쁜 링크", "{\"type\":\"link\",\"attrs\":{\"href\":\"javascript:alert(1)\"}}") + ","
                + marked("데이터", "{\"type\":\"link\",\"attrs\":{\"href\":\"data:text/html,x\"}}")
                + "]},{\"type\":\"paragraph\",\"attrs\":{\"textAlign\":\"left;position:fixed\"},\"content\":[" + text("왼쪽") + "]}");
        assertThat(html(json)).isEqualTo("<p class=\"text-align-center\"><strong>굵게</strong>"
                + "<span class=\"text-color-red\">빨강</span>마음대로"
                + "<a href=\"https://example.com/a?b=1\" rel=\"nofollow ugc noopener noreferrer\" target=\"_blank\">링크</a>"
                + "나쁜 링크데이터</p><p>왼쪽</p>");
    }

    @Test
    void imagesAreShownOnlyByIdWhenTheyBelongToThePostAndVideosOnlyAsNocookiePlayers() {
        var json = documents.check(doc("{\"type\":\"image\",\"attrs\":{\"id\":7,\"alt\":\"고양이\",\"src\":\"https://evil.example/x.png\"}}"
                + ",{\"type\":\"image\",\"attrs\":{\"src\":\"https://evil.example/y.png\"}}"
                + ",{\"type\":\"image\",\"attrs\":{\"id\":8}}"
                + ",{\"type\":\"youtube\",\"attrs\":{\"videoId\":\"dQw4w9WgXcQ\"}}"
                + ",{\"type\":\"youtube\",\"attrs\":{\"videoId\":\"x\\\" onload=\\\"alert(1)\"}}"
                + ",{\"type\":\"tiktok\",\"attrs\":{\"videoId\":\"7234567890123456789\"}}"
                + ",{\"type\":\"tiktok\",\"attrs\":{\"videoId\":\"7/../../evil\"}}"));
        assertThat(json.images()).containsExactlyInAnyOrder(7L, 8L);
        assertThat(json.text()).isEqualTo("[이미지]\n[이미지]\n[동영상]\n[동영상]");
        var html = documents.render(json.json(), new RenderContext(Map.of(7L, new ImageView("/boards/b/images/7", 300, 200))));
        assertThat(html).contains("<img src=\"/boards/b/images/7\" alt=\"고양이\" width=\"300\" height=\"200\"")
                .contains("src=\"https://www.youtube-nocookie.com/embed/dQw4w9WgXcQ\"", "sandbox=\"allow-scripts",
                        "class=\"editor-tiktok\"", "src=\"https://www.tiktok.com/player/v1/7234567890123456789?loop=1\"")
                .doesNotContain("evil", "images/8", "onload");
        assertThat(html.split("<iframe", -1)).hasSize(3);
    }

    /** A video is kept by its id alone, when the id is text of its site's form (the same the comments' links take). */
    @Test
    void aVideoKeepsOnlyAWholeIdOfItsSite() {
        var eleven = "dQw4w9WgXcQ";
        var most = "7".repeat(25);
        for (var kept : List.of(video("youtube", "\"" + eleven + "\""), video("tiktok", "\"1\""), video("tiktok", "\"" + most + "\""))) {
            var json = documents.check(doc(kept.replace("}}", ",\"src\":\"https://evil.example/\"}}"))).json();
            assertThat(json).as(kept).contains(kept).doesNotContain("evil");
        }
        for (var left : List.of(video("youtube", "\"" + eleven.substring(1) + "\""), video("youtube", "\"" + eleven + "x\""),
                video("youtube", "\"" + eleven + "\\n\""), video("youtube", "12345678901"), video("youtube", "null"),
                video("tiktok", "\"\""), video("tiktok", "\"" + most + "7\""), video("tiktok", "\"" + eleven + "\""),
                video("tiktok", "7234567890123456789"), "{\"type\":\"youtube\"}", "{\"type\":\"tiktok\",\"attrs\":{}}")) {
            assertThat(documents.check(doc(left)).text()).as(left).doesNotContain("[동영상]");
        }
    }

    private static String video(String type, String id) {
        return "{\"type\":\"" + type + "\",\"attrs\":{\"videoId\":" + id + "}}";
    }

    @Test
    void aPictureKeepsOnlyASizeTheEditorGives() {
        var sizes = List.of("40", "95", "100", "15", "42", "-40", "40.5", "\"40\"", "null", "{}", "99999999999");
        var json = documents.check(doc(sizes.stream().map(size -> "{\"type\":\"image\",\"attrs\":{\"id\":7,\"size\":" + size + "}}")
                .collect(Collectors.joining(",")))).json();
        var html = documents.render(json, new RenderContext(Map.of(7L, new ImageView("/boards/b/images/7", 1200, 800))));
        assertThat(Pattern.compile("<img src=\"[^\"]+\"( class=\"[^\"]*\")?").matcher(html).results()
                .map(image -> String.valueOf(image.group(1)))).containsExactly(" class=\"rich-size-40\"", " class=\"rich-size-95\"",
                "null", "null", "null", "null", "null", "null", "null", "null", "null");
        // A phone takes a copy as large as it shows.
        assertThat(html).contains("sizes=\"(max-width: 1200px) 40vw, 1200px\"", "sizes=\"(max-width: 1200px) 100vw, 1200px\"");
    }

    @Test
    void aPictureStandsWhereTheAlignmentPutsIt() {
        var picture = "{\"type\":\"image\",\"attrs\":{\"id\":7%s}}";
        var written = doc(Stream.of(",\"size\":40,\"textAlign\":\"center\"", ",\"textAlign\":\"right\"",
                ",\"textAlign\":\"left\"", ",\"textAlign\":\"center\\\" onload=\\\"x\"", "")
                .map(picture::formatted).collect(Collectors.joining(",")));
        assertThat(pictureClasses(written)).containsExactly("rich-size-40 text-align-center", "text-align-right", "", "", "");
        allowed.remove("textAlign");
        assertThat(pictureClasses(written)).containsExactly("rich-size-40", "", "", "", "");
    }

    private List<String> pictureClasses(String written) {
        var html = documents.render(documents.check(written).json(),
                new RenderContext(Map.of(7L, new ImageView("/boards/b/images/7", 1200, 800))));
        return Pattern.compile("<img src=\"[^\"]+\"(?: class=\"([^\"]*)\")?").matcher(html).results()
                .map(image -> Objects.requireNonNullElse(image.group(1), "")).toList();
    }

    @Test
    void whatAPictureShowsStandsBelowItAsPlainWords() {
        var checked = documents.check(doc("{\"type\":\"image\",\"attrs\":{\"id\":7,\"size\":40,\"textAlign\":\"center\",\"caption\":\" <b>상자</b>\\n앞면 \"}}"
                + ",{\"type\":\"image\",\"attrs\":{\"id\":7,\"caption\":\"" + "가".repeat(300) + "\"}}"
                + ",{\"type\":\"image\",\"attrs\":{\"id\":7,\"caption\":[\"상자\"]}}"));
        assertThat(checked.text()).as("searched and held to the site's words like the text")
                .startsWith("[이미지] <b>상자</b> 앞면\n[이미지] 가").endsWith("[이미지]").contains("가".repeat(200)).doesNotContain("가".repeat(201));
        var html = documents.render(checked.json(), new RenderContext(Map.of(7L, new ImageView("/boards/b/images/7", 300, 200))));
        assertThat(html).startsWith("<figure class=\"rich-figure rich-size-40 text-align-center\"><img src=\"/boards/b/images/7\" alt=\"\"")
                .contains("<figcaption>&lt;b&gt;상자&lt;/b&gt; 앞면</figcaption></figure>").doesNotContain("<b>");
        assertThat(html.split("<figcaption>", -1)).hasSize(3);
    }

    @Test
    void picturesSideBySideShareALineByTheirShape() {
        var row = "{\"type\":\"imageRow\",\"content\":[%s]}";
        var picture = "{\"type\":\"image\",\"attrs\":{\"id\":%d,\"size\":40,\"textAlign\":\"right\"}}";
        var images = new RenderContext(Map.of(7L, new ImageView("/boards/b/images/7", 1200, 675),
                8L, new ImageView("/boards/b/images/8", 600, 800), 9L, new ImageView("/boards/b/images/9", 5000, 100)));
        var checked = documents.check(doc(row.formatted(Stream.of(7, 8, 9, 7).map(picture::formatted)
                .collect(Collectors.joining(",")) + "," + paragraph(text("글")))));
        assertThat(checked.images()).containsExactlyInAnyOrder(7L, 8L, 9L);
        assertThat(checked.text()).as("three pictures at most and nothing else").isEqualTo("[이미지]\n[이미지]\n[이미지]");
        var html = documents.render(checked.json(), images);
        assertThat(html).startsWith("<div class=\"rich-row\"><figure class=\"rich-figure rich-shape-18\"><img src=\"/boards/b/images/7\"")
                .contains("<figure class=\"rich-figure rich-shape-8\">", "<figure class=\"rich-figure rich-shape-30\">")
                .contains("sizes=\"(max-width: 1200px) 33vw, 1200px\"").endsWith("</figure></div>")
                .doesNotContain("rich-size", "text-align");

        assertThat(documents.check(doc(row.formatted(paragraph(text("글"))) + "," + paragraph(text("끝")))).text()).isEqualTo("끝");
        allowed.remove("image");
        assertThat(documents.render(checked.json(), images)).isEmpty();
    }

    @Test
    void onlyTheFirstImageIsFetchedAtOnce() {
        var json = documents.check(doc("{\"type\":\"image\",\"attrs\":{\"id\":7}},{\"type\":\"image\",\"attrs\":{\"id\":8}}"));
        var html = documents.render(json.json(), new RenderContext(Map.of(7L, new ImageView("/boards/b/images/7", 300, 200),
                8L, new ImageView("/boards/b/images/8", 300, 200))));
        assertThat(html).contains("images/7\" alt=\"\" width=\"300\" height=\"200\" fetchpriority=\"high\"")
                .contains("images/8\" alt=\"\" width=\"300\" height=\"200\" loading=\"lazy\"");
        assertThat(html.split("fetchpriority", -1)).hasSize(2);
    }

    @Test
    void aFeatureSwitchedOffIsDroppedFromNewDocumentsAndHiddenInStoredOnes() {
        var stored = documents.check(doc("{\"type\":\"heading\",\"attrs\":{\"level\":2},\"content\":["
                + marked("제목", "{\"type\":\"bold\"}") + "]},{\"type\":\"youtube\",\"attrs\":{\"videoId\":\"dQw4w9WgXcQ\"}}")).json();
        assertThat(documents.render(stored, RenderContext.NONE)).startsWith("<h2><strong>제목</strong></h2>").contains("iframe");

        allowed.removeAll(Set.of("heading", "bold", "youtube"));
        assertThat(documents.render(stored, RenderContext.NONE)).isEqualTo("<p>제목</p>");
        assertThat(documents.check(stored).text()).isEqualTo("제목");
    }

    @Test
    void listsKeepTheirItemsAndCodeBlocksTheirLinesWithoutMarks() {
        var html = html(doc("{\"type\":\"bulletList\",\"content\":[" + paragraph(text("떠돌이")) + ","
                + "{\"type\":\"listItem\",\"content\":[" + paragraph(text("항목")) + "]}]},"
                + "{\"type\":\"orderedList\",\"attrs\":{\"start\":\"1; x\"},\"content\":[]},"
                + "{\"type\":\"codeBlock\",\"content\":[" + marked("a < b", "{\"type\":\"bold\"}") + "]}"));
        assertThat(html).isEqualTo("<ul><li><p>떠돌이</p></li><li><p>항목</p></li></ul><pre><code>a &lt; b</code></pre>");
    }

    private static String cell(String type, String content) {
        return "{\"type\":\"" + type + "\",\"attrs\":{\"colspan\":\"2\",\"colwidth\":[300]},\"content\":[" + content + "]}";
    }

    private static String row(String... cells) {
        return "{\"type\":\"tableRow\",\"content\":[" + String.join(",", cells) + "]}";
    }

    @Test
    void tablesKeepRowsOfCellsWithoutWidthsAndPartsOutsideATableGiveUpTheirText() {
        var html = html(doc("{\"type\":\"table\",\"content\":["
                + row(cell("tableHeader", paragraph(text("부품"))), cell("tableCell", paragraph(text("가격")))) + ","
                + paragraph(text("떠돌이")) + ","
                + row(cell("tableCell", paragraph(text("<CPU>"))), cell("tableCell", "")) + "]},"
                + row(cell("tableCell", paragraph(text("밖의 칸"))))));
        assertThat(html).isEqualTo("<div class=\"rich-table\"><table><tbody>"
                + "<tr><th><p>부품</p></th><td><p>가격</p></td></tr>"
                + "<tr><td><p>떠돌이</p></td></tr>"
                + "<tr><td><p>&lt;CPU&gt;</p></td><td><p><br></p></td></tr>"
                + "</tbody></table></div><p>밖의 칸</p>");

        // At most 30 rows of 10 cells.
        var cells = new java.util.ArrayList<String>();
        for (int i = 0; i < 12; i++) {
            cells.add(cell("tableCell", paragraph(text("c" + i))));
        }
        var rows = new java.util.ArrayList<String>();
        for (int i = 0; i < 35; i++) {
            rows.add(row(cells.toArray(String[]::new)));
        }
        var big = html(doc("{\"type\":\"table\",\"content\":[" + String.join(",", rows) + "]}"));
        assertThat(big.split("<tr>", -1)).hasSize(31);
        assertThat(big.split("<td>", -1)).hasSize(301);

        // Switched off, a stored table leaves its text.
        var stored = documents.check(doc("{\"type\":\"table\",\"content\":["
                + row(cell("tableCell", paragraph(text("가"))), cell("tableCell", paragraph(text("나")))) + "]}")).json();
        allowed.remove("table");
        assertThat(documents.render(stored, RenderContext.NONE)).isEqualTo("<p>가</p><p>나</p>");
    }

    private static String merged(int columns, int rows, String words) {
        return "{\"type\":\"tableCell\",\"attrs\":{\"colspan\":" + columns + ",\"rowspan\":" + rows + "},\"content\":[" + paragraph(text(words)) + "]}";
    }

    @Test
    void mergedCellsStayMergedWithinTheirTable() {
        assertThat(html(doc("{\"type\":\"table\",\"content\":["
                + row(merged(2, 1, "제목")) + "," + row(merged(1, 2, "가"), merged(1, 1, "나")) + "," + row(merged(1, 1, "다")) + "]}")))
                .isEqualTo("<div class=\"rich-table\"><table><tbody><tr><td colspan=\"2\"><p>제목</p></td></tr>"
                        + "<tr><td rowspan=\"2\"><p>가</p></td><td><p>나</p></td></tr><tr><td><p>다</p></td></tr></tbody></table></div>");
        // Larger than the table, over another cell, and a row all taken from above.
        assertThat(html(doc("{\"type\":\"table\",\"content\":["
                + row(merged(1, 1, "가"), merged(1, 2, "나"), merged(1_000_000, -3, "다")) + ","
                + row(merged(5, 1_000_000, "라")) + "]}")))
                .isEqualTo("<div class=\"rich-table\"><table><tbody>"
                        + "<tr><td><p>가</p></td><td rowspan=\"2\"><p>나</p></td><td colspan=\"8\"><p>다</p></td></tr>"
                        + "<tr><td><p>라</p></td></tr></tbody></table></div>");
        assertThat(html(doc("{\"type\":\"table\",\"content\":["
                + row(merged(2, 3, "모두")) + "," + row() + "," + row() + "," + row(merged(1, 1, "끝")) + "]}")))
                .isEqualTo("<div class=\"rich-table\"><table><tbody><tr><td colspan=\"2\"><p>모두</p></td></tr>"
                        + "<tr><td><p>끝</p></td></tr></tbody></table></div>");
        assertThat(html(doc("{\"type\":\"table\",\"content\":[" + row() + "]}," + paragraph(text("뒤"))))).isEqualTo("<p>뒤</p>");
    }

    @Test
    void highlightsCheckListsAndFoldsKeepTheirShape() {
        var html = html(doc(paragraph(marked("중요", "{\"type\":\"highlight\",\"attrs\":{\"color\":\"red\"}}")) + ","
                + "{\"type\":\"taskList\",\"content\":["
                + "{\"type\":\"taskItem\",\"attrs\":{\"checked\":true},\"content\":[" + paragraph(text("메모리")) + "]},"
                + "{\"type\":\"taskItem\",\"attrs\":{\"checked\":\"yes\"},\"content\":[" + paragraph(text("선 정리")) + "]}]},"
                + "{\"type\":\"details\",\"attrs\":{\"open\":true},\"content\":["
                + "{\"type\":\"detailsSummary\",\"content\":[" + text("사양") + "]},"
                + "{\"type\":\"detailsContent\",\"content\":[" + paragraph(text("<CPU>")) + "]}]},"
                + "{\"type\":\"detailsSummary\",\"content\":[" + text("떠돌이") + "]}"));
        assertThat(html).isEqualTo("<p><mark>중요</mark></p>"
                + "<ul class=\"rich-tasks\"><li class=\"rich-task done\"><span class=\"rich-check\" aria-hidden=\"true\"></span>"
                + "<span class=\"sr-only\">완료: </span><div><p>메모리</p></div></li>"
                + "<li class=\"rich-task\"><span class=\"rich-check\" aria-hidden=\"true\"></span>"
                + "<span class=\"sr-only\">할 일: </span><div><p>선 정리</p></div></li></ul>"
                + "<details class=\"rich-details\"><summary>사양</summary><div><p>&lt;CPU&gt;</p></div></details>"
                + "<p>떠돌이</p>");

        allowed.removeAll(Set.of("highlight", "taskList", "details"));
        assertThat(html(doc(paragraph(marked("중요", "{\"type\":\"highlight\"}")) + ",{\"type\":\"details\",\"content\":["
                + "{\"type\":\"detailsSummary\",\"content\":[" + text("사양") + "]},"
                + "{\"type\":\"detailsContent\",\"content\":[" + paragraph(text("내용")) + "]}]}")))
                .isEqualTo("<p>중요</p><p>사양</p><p>내용</p>");
    }

    @Test
    void unreadableHugeOrTooDeepDocumentsAreRefused() {
        assertThatThrownBy(() -> documents.check("<p>html</p>")).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> documents.check("{\"type\":\"paragraph\"}")).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> documents.check(doc(text("x".repeat(RichDocuments.MAX_JSON)))))
                .isInstanceOf(BusinessException.class);
        var deep = "{\"type\":\"blockquote\",\"content\":[".repeat(RichDocuments.MAX_DEPTH + 1) + paragraph(text("깊음"))
                + "]}".repeat(RichDocuments.MAX_DEPTH + 1);
        assertThatThrownBy(() -> documents.check(doc(deep))).isInstanceOf(BusinessException.class);
        var images = new StringBuilder();
        for (int i = 1; i <= RichDocuments.MAX_IMAGES + 1; i++) {
            images.append(i > 1 ? "," : "").append("{\"type\":\"image\",\"attrs\":{\"id\":").append(i).append("}}");
        }
        assertThatThrownBy(() -> documents.check(doc(images.toString()))).isInstanceOf(BusinessException.class);
        assertThat(documents.render("not json", RenderContext.NONE)).isEmpty();
    }

    @Test
    void plainTextBecomesOneParagraphPerLine() {
        var json = RichDocuments.fromText("첫 줄\n\n<b>셋째</b>");
        assertThat(documents.render(json, RenderContext.NONE)).isEqualTo("<p>첫 줄</p><p><br></p><p>&lt;b&gt;셋째&lt;/b&gt;</p>");
        assertThat(documents.check(json).text()).isEqualTo("첫 줄\n\n<b>셋째</b>");
    }

    /** A blank line has a height only with a break in it; the ones around the whole text are left out. */
    @Test
    void blankLinesShowAsTheyWereWritten() {
        var blank = "{\"type\":\"paragraph\"}";
        var lineBreak = "{\"type\":\"hardBreak\"}";
        assertThat(html(doc(blank + "," + paragraph(text("위")) + "," + blank + "," + paragraph(text("  ")) + ","
                + paragraph(text("아래")) + "," + blank + "," + paragraph(lineBreak) + "," + blank)))
                .isEqualTo("<p>위</p><p><br></p><p>  <br></p><p>아래</p>");
        // Shift+Enter: a line begun at the end of a paragraph is a blank line too.
        assertThat(html(doc(paragraph(text("위") + "," + lineBreak + "," + text("가운데") + "," + lineBreak) + ","
                + paragraph(text("아래"))))).isEqualTo("<p>위<br>가운데<br><br></p><p>아래</p>");
        // Only blank lines: nothing to show.
        assertThat(html(doc(blank + "," + blank))).isEmpty();
        // A blank item keeps its line in a list.
        assertThat(html(doc("{\"type\":\"bulletList\",\"content\":[{\"type\":\"listItem\",\"content\":[" + blank + "]}]}")))
                .isEqualTo("<ul><li><p><br></p></li></ul>");
    }

    @Test
    void blanksBeforeALineEndGoAndLongRunsOfThemCostLittle() {
        assertThat(documents.check(doc(paragraph(text("가 나 \\t ")) + "," + paragraph(text(" 다")))).text())
                .isEqualTo("가 나\n 다");
        var blanks = " ".repeat(200_000);
        var text = assertTimeoutPreemptively(Duration.ofSeconds(5),
                () -> documents.check(doc(paragraph(text("가" + blanks + "나")))).text());
        assertThat(text).isEqualTo("가" + blanks + "나");
    }
}
