package com.javaboard.browser;

import com.javaboard.service.minigame.vote.DailyVoteSettings;
import com.javaboard.support.BrowserTest;
import com.javaboard.support.BrowserTestSupport;
import com.javaboard.support.TestPictures;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.options.FilePayload;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Map;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

/**
 * A vs B in headless Chromium on a phone and a desktop screen: the rules behind the question mark, voting and
 * recommending without leaving the page (what is typed stays), and the question before a report, also in a part that was
 * just replaced.
 */
@BrowserTest
class DailyVoteBrowserTest extends BrowserTestSupport {

    private static final String PASSWORD = "Br0wser!vote";

    @BeforeAll
    void seed() throws Exception {
        members().members(PASSWORD, Map.of("brv-author", "후보올린회원", "brv-390", "폰투표회원", "brv-1280", "PC투표회원", "brv-photo", "사진투표회원"));
        siteSettings().set(DailyVoteSettings.ENABLED_KEY, "true");
        var author = browser();
        loginMember(author, "brv-author", PASSWORD);
        submitForm(author, "/games/vote", "/games/vote/candidates", Map.of("choiceA", "종이 지도", "choiceB", "내비게이션"));
    }

    @AfterAll
    void off() {
        siteSettings().set(DailyVoteSettings.ENABLED_KEY, "false");
        jdbcTemplate.update("DELETE FROM daily_vote_ballots");
        jdbcTemplate.update("DELETE FROM daily_vote_photos");
        jdbcTemplate.update("DELETE FROM daily_vote_marks");
        jdbcTemplate.update("DELETE FROM daily_votes");
        jdbcTemplate.update("DELETE FROM daily_vote_candidates");
    }

    @ParameterizedTest
    @ValueSource(ints = {390, 1280})
    void votesAndRecommendsInPlace(int width) {
        openPage(new Browser.NewContextOptions().setViewportSize(width, 844));
        signInAs("brv-" + width, PASSWORD);
        jdbcTemplate.update("UPDATE users SET points = 100 WHERE username = ?", "brv-" + width);
        page.navigate("/games/vote");
        // Wide: the rules in sight under the boxes, no question mark. A phone: behind it.
        boolean phone = width < 1024;
        var rules = page.locator(".vote-rules:visible");
        var ask = page.locator(".vote-ask:visible");
        assertThat(page.locator(".vote-rules-box:visible")).hasCount(phone ? 0 : 1);
        assertThat(ask).hasCount(phone ? 1 : 0);
        assertThat(rules).hasCount(0);
        if (phone) {
            ask.click();
            assertThat(rules).containsText("vs 1개에 한번 선택하면");
            page.keyboard().press("Escape");
            assertThat(rules).hasCount(0);
        } else {
            assertThat(page.locator(".vote-rules-box")).containsText("vs 1개에 한번 선택하면");
        }

        page.locator("#choiceA").fill("쓰던 말");
        page.locator(".vote-pick").first().click();
        assertThat(page.locator(".vote-result.is-mine")).hasCount(1);
        assertThat(page.locator("#choiceA")).hasValue("쓰던 말");
        if (phone) {
            // The question mark still works beside the replaced part.
            ask.click();
            assertThat(rules).hasCount(1);
            page.keyboard().press("Escape");
        }

        var up = page.locator(".vote-row:has-text('종이 지도') .vote-up");
        up.click();
        assertThat(up).hasAttribute("aria-pressed", "true");
        assertThat(up).isFocused();
        expectNoSidewaysScroll("daily-vote-" + width);
        screenshot("daily-vote-" + width);

        // The row was just replaced: it asks all the same.
        page.locator(".vote-row:has-text('종이 지도') .vote-small").click();
        agree();
        assertThat(page.locator(".site-toast")).containsText("신고했습니다.");
        up.click();
        assertThat(up).hasAttribute("aria-pressed", "false");
    }

    @Test
    void putsUpAPhotoAndTakesItAwayWhenChangingTheCandidate() throws Exception {
        openPage(new Browser.NewContextOptions().setViewportSize(390, 844));
        signInAs("brv-photo", PASSWORD);
        page.navigate("/games/vote");
        page.locator("#choiceA").fill("큰 화면");
        page.locator("#choiceB").fill("큰 화면");
        var photoA = page.locator(".vote-chosen [data-side=A]");
        var photoB = page.locator(".vote-chosen [data-side=B]");
        assertThat(photoA).isHidden();
        page.locator("#filesA").setInputFiles(new FilePayload("a.png", "image/png", TestPictures.png(1600, 900)));
        // Alone as large as it will hang, beside the other one cut to the same shape.
        assertThat(photoA.locator("img")).isVisible();
        Assertions.assertThat(widthOf(photoA.locator("img"))).isGreaterThan(300);
        page.locator(".vote-new-row button[type=submit]").click();
        assertThat(page.locator(".vote-error")).containsText("서로 다른 둘을");
        assertThat(photoA.locator("img")).isVisible();
        page.locator("#choiceB").fill("두 화면");
        page.locator("#filesB").setInputFiles(new FilePayload("b.png", "image/png", TestPictures.png(900, 1600)));
        assertThat(photoB.locator("img")).isVisible();
        Assertions.assertThat(widthOf(photoA.locator("img"))).isLessThan(200);
        expectNoSidewaysScroll("daily-vote-chosen");
        page.locator(".vote-new-row button[type=submit]").click();

        var row = page.locator(".vote-row:has-text('큰 화면')");
        assertThat(row.locator(".vote-thumb img")).hasCount(2);
        expectNoSidewaysScroll("daily-vote-photo");
        // Its script has seen the picture once it has loaded.
        row.locator(".vote-thumb[data-href]").first().click();
        assertThat(page.locator("dialog.photo-window[open]")).isVisible();
        page.keyboard().press("Escape");

        // One a week: from when instead of the form, which is there to change the one put up, also after voting in place.
        assertThat(page.locator(".write-wait")).containsText("후보는 7일에 하나만");
        assertThat(page.locator("#vote-new")).isHidden();
        row.locator("a.vote-small").click();
        assertThat(page.locator("#choiceB")).hasValue("두 화면");
        page.locator(".vote-pick").first().click();
        assertThat(page.locator(".vote-result.is-mine")).hasCount(1);
        assertThat(page.locator("#vote-new")).isVisible();
        assertThat(page.locator(".write-wait")).isHidden();
        assertThat(photoA.locator("img")).isVisible();
        photoA.locator("[data-remove]").click();
        assertThat(photoA).isHidden();
        assertThat(photoB.locator("img")).isVisible();
        page.locator(".vote-new-row button[type=submit]").click();
        assertThat(page.locator(".site-toast")).containsText("후보를 고쳤습니다.");
        assertThat(row.locator(".vote-thumb img")).hasCount(1);
        assertThat(row.locator(".vote-thumb img")).hasAttribute("alt", "큰 화면 vs 두 화면 사진");

        assertThat(page.locator(".write-wait")).isVisible();
        row.locator("form button.vote-small").click();
        agree();
        assertThat(row).hasCount(0);
        assertThat(page.locator("#vote-new")).isVisible();
        assertThat(page.locator(".write-wait")).hasCount(0);
    }

    private static double widthOf(Locator picture) {
        return picture.boundingBox().width;
    }
}
