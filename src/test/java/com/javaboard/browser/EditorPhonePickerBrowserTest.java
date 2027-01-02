package com.javaboard.browser;

import com.javaboard.support.BrowserTest;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * /admin/editor, "휴대폰에서 먼저 보일 단추": the tools are put in, moved and taken out with buttons or by dragging, and a
 * phone's editor follows. What another tab saved meanwhile is {@link AdminOlderTabBrowserTest}.
 */
@BrowserTest
class EditorPhonePickerBrowserTest extends AdminBrowserTestSupport {

    private static final List<String> FIRST = List.of("이미지", "굵게", "링크", "유튜브 동영상", "글머리 목록");

    private List<String> chosen() {
        return page.locator(".phone-first li .phone-tool-label").allInnerTexts().stream().map(String::strip).toList();
    }

    @Test
    void theToolsAPhoneShowsFirstAreChosen() {
        page.navigate("/admin/editor");
        assertThat(chosen()).isEqualTo(FIRST);
        var preview = page.locator(".phone-preview-row > *");
        assertThat(preview).hasCount(7);
        screenshot("admin-editor-phone-tools");

        // One goes, one comes in at the end and moves up with its button; the focus stays with it.
        page.locator("button[aria-label='유튜브 동영상 더보기로 옮기기']").click();
        assertThat(page.locator(".phone-rest [data-key=youtube] button")).isFocused();
        page.locator(".phone-rest [data-key=table] button").click();
        page.locator("button[aria-label='표 앞으로']").click();
        assertThat(page.locator("button[aria-label='표 앞으로']")).isFocused();
        assertThat(chosen()).containsExactly("이미지", "굵게", "링크", "표", "글머리 목록");

        // Dragged to the top.
        var from = page.locator(".phone-first [data-key=table] .phone-tool-label").boundingBox();
        var to = page.locator(".phone-first [data-key=image]").boundingBox();
        page.mouse().move(from.x + 5, from.y + 5);
        page.mouse().down();
        page.mouse().move(to.x + 40, to.y + to.height / 2, new com.microsoft.playwright.Mouse.MoveOptions().setSteps(8));
        page.mouse().up();
        assertThat(chosen()).containsExactly("표", "이미지", "굵게", "링크", "글머리 목록");

        save();
        assertThat(chosen()).containsExactly("표", "이미지", "굵게", "링크", "글머리 목록");
        page.navigate("/app/editor");
        assertThat(page.locator("[data-phone-tools]")).hasAttribute("data-phone-tools", "table,image,bold,link,bulletList");

        // As it was for the other tests, and none at all is allowed: then only undo and "더보기" stand there.
        page.navigate("/admin/editor");
        for (int left = 5; left > 0; left--) {
            page.locator(".phone-first .phone-tool-remove").first().click();
        }
        assertThat(preview).hasCount(2);
        for (var key : List.of("image", "bold", "link", "youtube", "bulletList")) {
            page.locator(".phone-rest [data-key=" + key + "] button").click();
        }
        save();
        assertThat(chosen()).isEqualTo(FIRST);
    }

    private void save() {
        page.locator("#phone-tools-form button[type=submit]").click();
        expectNotice("휴대폰에서 먼저 보일 단추를 저장했습니다.");
    }
}
