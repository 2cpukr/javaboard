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
        // On its own side, as large as it will hang, beside the place for the other one (user request 2026-12-30).
        assertThat(photoA.locator("img")).isVisible();
        Assertions.assertThat(widthOf(photoA.locator("img"))).isBetween(100.0, 200.0);
        assertThat(page.locator(".vote-chosen-add:visible")).hasCount(1);
        page.locator(".vote-new-row button[type=submit]").click();
        assertThat(page.locator(".vote-error")).containsText("서로 다른 둘을");
        assertThat(photoA.locator("img")).isVisible();
        page.locator("#choiceB").fill("두 화면");
        page.locator("#filesB").setInputFiles(new FilePayload("b.png", "image/png", TestPictures.png(900, 1600)));
        assertThat(photoB.locator("img")).isVisible();
        Assertions.assertThat(widthOf(photoA.locator("img"))).isLessThan(200);
        assertThat(page.locator(".vote-chosen-add:visible")).hasCount(0);
        expectNoSidewaysScroll("daily-vote-chosen");
        page.locator(".vote-new-row button[type=submit]").click();

        var row = page.locator(".vote-row:has-text('큰 화면')");
        assertThat(row.locator(".vote-thumb img")).hasCount(2);
        expectNoSidewaysScroll("daily-vote-photo");
        // Its script has seen the picture once it has loaded.
        row.locator(".vote-thumb[data-href]").first().click();
        assertThat(page.locator("dialog.photo-window[open]")).isVisible();
        page.keyboard().press("Escape");

        // One a week: from when instead of the form. The one put up is changed in its row, which stays when voting in place.
        assertThat(page.locator(".write-wait")).containsText("후보는 7일에 하나만");
        assertThat(page.locator("#vote-new")).isHidden();
        row.locator("a.vote-small").click();
        var form = page.locator(".vote-row > #vote-change");
        assertThat(page.locator("#choiceB")).hasValue("두 화면");
        page.locator("#choiceB").fill("세 화면");
        assertThat(page.locator("#vote-new")).hasCount(0);
        expectNoSidewaysScroll("daily-vote-change");
        screenshot("daily-vote-change");
        page.locator(".vote-pick").first().click();
        assertThat(page.locator(".vote-result.is-mine")).hasCount(1);
        assertThat(form).hasCount(1);
        assertThat(page.locator("#choiceB")).hasValue("세 화면");
        assertThat(page.locator(".write-wait")).isHidden();
        assertThat(photoA.locator("img")).isVisible();
        photoA.locator("[data-remove]").click();
        assertThat(photoA).isHidden();
        assertThat(photoB.locator("img")).isVisible();
        assertThat(page.locator(".vote-chosen-add:visible")).hasCount(1);
        form.locator("button[type=submit]").click();
        assertThat(page.locator(".site-toast")).containsText("후보를 고쳤습니다.");
        assertThat(row.locator(".vote-thumb img")).hasCount(1);
        assertThat(row.locator(".vote-thumb img")).hasAttribute("alt", "세 화면 사진");
        var thumbs = row.locator(".vote-thumbs").boundingBox();
        Assertions.assertThat(row.locator(".vote-thumb").boundingBox().x).as("on the right").isGreaterThan(thumbs.x + thumbs.width / 2 - 1);

        assertThat(page.locator(".write-wait")).isVisible();
        row.locator("form button.vote-small").click();
        agree();
        assertThat(row).hasCount(0);
        assertThat(page.locator("#vote-new")).isVisible();
        assertThat(page.locator(".write-wait")).hasCount(0);
    }

    /** The hung vote's photos are changed under it; taking away what its member was paid for is asked first. */
    @ParameterizedTest
    @ValueSource(ints = {390, 1280})
    void anAdministratorChangesThePhotosOfTheHungVote(int width) throws Exception {
        var name = "brv-pays-" + width;
        var admin = "brv-adm-" + width;
        members().members(PASSWORD, Map.of(name, "걸린회원" + width));
        menuAdmin(admin, PASSWORD);
        openPage(new Browser.NewContextOptions().setViewportSize(width, 844));
        signInAs(name, PASSWORD);
        page.navigate("/games/vote");
        page.locator("#choiceA").fill("짬뽕" + width);
        page.locator("#choiceB").fill("짜장" + width);
        page.locator("#filesA").setInputFiles(new FilePayload("a.png", "image/png", TestPictures.png(900, 600)));
        page.locator(".vote-new-row button[type=submit]").click();
        assertThat(page.locator(".vote-row:has-text('짬뽕" + width + "') .vote-thumb")).hasCount(1);
        jdbcTemplate.update("UPDATE daily_vote_candidates SET recommends = 50 WHERE choice_a = ?", "짬뽕" + width);
        jdbcTemplate.update("DELETE FROM daily_votes");

        openPage(new Browser.NewContextOptions().setViewportSize(width, 844));
        page.navigate("/admin/login");
        page.locator("#username").fill(admin);
        page.locator("#password").fill(PASSWORD);
        page.locator("main button[type=submit]").first().click();
        page.waitForURL("**/admin/dashboard");
        page.navigate("/games/vote");
        screenshot("daily-vote-admin-" + width);
        page.locator(".vote-head a.vote-small").click();
        var photoA = page.locator("#vote-photo [data-side=A]");
        assertThat(photoA.locator("img")).isVisible();
        expectNoSidewaysScroll("daily-vote-admin-change-" + width);
        screenshot("daily-vote-admin-change-" + width);
        page.locator("#filesB").setInputFiles(new FilePayload("b.png", "image/png", TestPictures.png(900, 600)));
        assertThat(page.locator("#vote-photo [data-side=B] img")).isVisible();
        photoA.locator("[data-remove]").click();
        page.locator("#vote-change button[type=submit]").click();
        assertThat(page.locator(".ask-box")).containsText("포인트는 회수됩니다.");
        agree();
        assertThat(page.locator("#vote-change")).hasCount(0);
        var only = page.locator("#vote-photo img");
        assertThat(only).hasCount(1);
        Assertions.assertThat(only.boundingBox().x).as("on its own side").isGreaterThan(page.locator(".vote-pick").last().boundingBox().x - 1);
    }

    private static double widthOf(Locator picture) {
        return picture.boundingBox().width;
    }
}
