package com.javaboard.dto.board;

import com.javaboard.dto.common.LinkedText;
import com.javaboard.dto.common.TextBlocks;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Where a link's box goes: in place of a link alone on its line, never into a sentence, and nothing in it is markup. */
class LinkBoxesTest {

    private static final String A = "https://news.example.com/a?x=1&y=2";
    private static final String B = "https://blog.example.com/b";
    private static final LinkBox.Removal NONE = new LinkBox.Removal(false, false);
    private static final LinkBox.Removal OWN = new LinkBox.Removal(true, false);
    private static final LinkBox BOX = new LinkBox(A, "신문", "제목", "요약", false, null);

    private static List<LinkedText.Part> parts(String text, LinkBox... boxes) {
        return LinkBoxes.in(TextBlocks.of(text), List.of(boxes), NONE).getFirst().parts();
    }

    @Test
    void onlyAddressesAloneOnALineCount() {
        assertThat(LinkBoxes.alone(A + "\n앞 " + B + "\n  " + B + "  \n" + A + " " + B + "\n" + A)).containsExactly(A, B);
        assertThat(LinkBoxes.alone("글만")).isEmpty();
        assertThat(LinkBoxes.alone(null)).isEmpty();
    }

    @Test
    void aSummaryGoesUnderItsAddress() {
        assertThat(parts("앞\n" + A + "\n뒤\n", BOX)).containsExactly(new LinkedText.Part("앞\n", null),
                new LinkedText.Part(A, A, BOX.html(NONE)), new LinkedText.Part("뒤\n", null));
        assertThat(parts(A, BOX)).containsExactly(new LinkedText.Part(A, A, BOX.html(NONE)));
        assertThat(parts(A + "\n" + A, BOX)).extracting(LinkedText.Part::box).containsExactly(BOX.html(NONE), BOX.html(NONE));
    }

    @Test
    void aLinkInASentenceStays() {
        for (var text : new String[]{"여기 " + A, A + " 보세요", A + " " + B, B + " " + A + "\n"}) {
            assertThat(parts(text, BOX)).as(text).extracting(LinkedText.Part::box).containsOnlyNulls();
        }
    }

    @Test
    void anEditorPostGetsTheSameBox() {
        var link = "<a href=\"" + A.replace("&", "&amp;") + "\" rel=\"nofollow\" target=\"_blank\">" + A.replace("&", "&amp;") + "</a>";
        assertThat(LinkBoxes.in("<p>" + link + "</p><p>앞 " + link + "</p>", List.of(BOX), NONE))
                .isEqualTo("<p>" + BOX.html(NONE) + "</p><p>앞 " + link + "</p>");
        assertThat(LinkBoxes.in("<p class=\"text-align-center\">앞<br>" + link + "<br>뒤</p>", List.of(BOX), NONE))
                .isEqualTo("<p class=\"text-align-center\">앞<br>" + BOX.html(NONE) + "뒤</p>");
        var named = "<p><a href=\"" + B + "\">이름을 붙인 링크</a></p>";
        assertThat(LinkBoxes.in(named, List.of(new LinkBox(B, null, "제목", "요약", false, null)), NONE)).isEqualTo(named);
    }

    @Test
    void nothingInABoxIsMarkup() {
        var box = new LinkBox("https://a.example.com/\"><script>", "<b>신문</b>", "<img src=x onerror=1>", "$1 \\ \"&", true, null);
        assertThat(box.html(NONE)).doesNotContain("<script", "<b>", "<img").contains("&lt;b&gt;신문", "$1 \\ &quot;&amp;");
        var html = "<p><a href=\"" + A + "\">" + A + "</a></p>";
        assertThat(LinkBoxes.in(html, List.of(new LinkBox(A, null, "$1 \\", "요약", false, null)), NONE)).contains("$1 \\");
    }

    @Test
    void theAuthorsOwnBoxCanBeTakenOff() {
        assertThat(BOX.html(NONE)).doesNotContain("submit").contains("aria-label=\"AI 요약: 제목\"", "<span class=\"link-box-text\" hidden>요약</span>");
        assertThat(BOX.html(OWN)).startsWith("<span class=\"link-box is-own\"><a ").contains("</span></span><button type=\"submit\" form=\"link-remove\"",
                "value=\"https://news.example.com/a?x=1&amp;y=2\"", "aria-label=\"요약 지우기: 제목\"");
        assertThat(LinkBoxes.in(TextBlocks.of(A), List.of(BOX), OWN).getFirst().parts().getFirst().box()).isEqualTo(BOX.html(OWN));
    }

    @Test
    void aLongAddressInAnEditorPostIsMarkedToBeCutShort() {
        var address = "https://shop.example.com/item?name=" + "%EC%84%9C".repeat(60);
        var rest = " rel=\"nofollow\" target=\"_blank\">";
        assertThat(LinkBoxes.shortAddresses("<p><a href=\"" + address + "\"" + rest + address + "</a></p>"))
                .isEqualTo("<p><a class=\"short-address\" title=\"" + address + "\" href=\"" + address + "\"" + rest + address + "</a></p>");
        for (var kept : new String[]{"<a href=\"" + address + "\"" + rest + "상품 이름</a>", "<a href=\"https://a.example.com\"" + rest + "https://a.example.com</a>"}) {
            assertThat(LinkBoxes.shortAddresses(kept)).isEqualTo(kept);
        }
        assertThat(LinkBoxes.shortAddresses(null)).isNull();
    }
}
