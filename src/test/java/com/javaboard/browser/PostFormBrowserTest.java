package com.javaboard.browser;

import com.javaboard.support.BrowserTest;
import com.microsoft.playwright.Locator;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

/**
 * Writing a long post: Enter in the title goes on to the text instead of sending it, typing keeps the member signed in,
 * and a picture of the post opens its original where the board offers it.
 */
@BrowserTest
class PostFormBrowserTest extends EditorBrowserTestSupport {

    @BeforeAll
    void seed() {
        members().members(PASSWORD, Map.of("browser-form-mobile", "글쓴폰", "browser-form-desktop", "글쓴컴"));
        board("brf_rich", 300, true);
        board("brf_text", null, false);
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
        org.assertj.core.api.Assertions.assertThat(originalSize(sent("brf_rich"))).isEqualTo("20x240");
    }

    /** Opens the original with a click on the picture; its size. */
    private Object originalSize(Locator post) {
        var original = context.waitForPage(() -> post.locator("img").click());
        original.waitForLoadState();
        org.assertj.core.api.Assertions.assertThat(original.url()).endsWith("/original");
        return original.evaluate("document.images[0].naturalWidth + 'x' + document.images[0].naturalHeight");
    }
}
