package com.javaboard.browser;

import com.javaboard.support.TestPictures;
import com.microsoft.playwright.options.FilePayload;
import com.javaboard.domain.board.BoardGroup;
import com.javaboard.repository.board.BoardGroupRepository;
import com.javaboard.repository.board.BoardRepository;
import com.javaboard.repository.settings.SiteSettingGroupRepository;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.support.BrowserTest;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.options.SelectOption;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.regex.Pattern;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/** Site settings, the features' own settings screens and the policy documents. */
@BrowserTest
class AdminSettingsBrowserTest extends AdminBrowserTestSupport {

    @Autowired
    private SiteSettingRepository settingRepository;

    @Autowired
    private SiteSettingGroupRepository settingGroupRepository;

    @Autowired
    private BoardGroupRepository boardGroupRepository;

    @Autowired
    private BoardRepository boardRepository;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Test
    void theDashboardAndTheMcpScreenShowWhoIsOnNowAndBoardsAreClosedToAiApps() {
        if (boardRepository.findByCode("browser_mcp").isEmpty()) {
            transactionTemplate.executeWithoutResult(status -> {
                var group = boardGroupRepository.save(new com.javaboard.domain.board.BoardGroup("browser_mcp_group", "AI 그룹", 0, true));
                boardRepository.save(new com.javaboard.domain.board.Board(group, "browser_mcp",
                        new com.javaboard.domain.board.BoardSettings("브라우저 AI", null, 15,
                                com.javaboard.domain.board.DeletedCommentDisplay.SHOW_TEXT, 0, true)));
            });
        }
        assertThat(page.locator("#stat-online .stat-value")).isVisible();
        assertThat(page.locator("#stat-mcp")).isVisible();
        assertThat(page.locator("#stat-mcp-members-state")).hasText("닫힘");
        assertThat(page.locator("#stat-mcp-visitors-state")).hasText("닫힘");
        assertThat(((Number) page.locator("#visit-chart").evaluate("box => box.getBoundingClientRect().height")).doubleValue())
                .as("as tall as the box beside it").isEqualTo(((Number) page.locator("#stat-online")
                        .evaluate("box => box.getBoundingClientRect().height")).doubleValue());
        page.locator("#stat-online-list").click();
        page.waitForURL("**/admin/current-visitors");
        assertThat(page.locator("h1")).hasText("현재 접속자");
        page.goBack();
        page.locator("#stat-mcp").click();
        page.waitForURL("**/admin/mcp");
        assertThat(page.locator("#mcp-active-members")).hasText("닫힘");
        var box = page.locator("#mcp-boards-form tr:has-text('browser_mcp') input[name=open]");
        assertThat(box).isChecked();
        box.uncheck();
        page.locator("#mcp-boards-form button[type=submit]").click();
        assertThat(page.locator(".site-toast")).containsText("AI 허용 게시판을 저장했습니다");
        page.reload();
        assertThat(box).not().isChecked();
        box.check();
        page.locator("#mcp-boards-form button[type=submit]").click();
        assertThat(page.locator(".site-toast")).containsText("AI 허용 게시판을 저장했습니다");
        screenshot("admin-mcp");
        page.locator(".mcp-settings-link").first().click();
        page.waitForURL("**/admin/settings#tab-*");
        assertThat(page.locator("#setting-tabs .setting-tab[aria-pressed=true]")).containsText("MCP");
    }

    @Test
    void cloudflareTurnstileKeysAreSavedAndTheSecretIsNeverShown() {
        siteSettings().keep("turnstile.site_key", "turnstile.secret_key", "turnstile.pass_hours", "turnstile.site_when_busy");
        page.navigate("/admin/bot-block");
        var form = page.locator("#turnstile-form");
        form.locator("#turnstile-enabled").check();
        form.locator("button[type=submit]").click();
        assertThat(page.locator("#turnstile-errors")).containsText("사용하려면 사이트 키와 비밀 키를 입력하세요.");
        form.locator("#turnstile-enabled").uncheck();
        form.locator("#turnstile-site-key").fill("1x00000000000000000000AA");
        form.locator("#turnstile-secret-key").fill("browser-turnstile-secret");
        form.locator("#turnstile-pass-hours").fill("12");
        assertThat(form.locator("#turnstile-site-when-busy")).isChecked();
        form.locator("#turnstile-site-when-busy").uncheck();
        assertThat(form.locator(".turnstile-place[value=SITE_ALL]")).not().isChecked();
        assertThat(form.locator(".turnstile-fail-open[value=SITE_ALL]")).hasCount(0);
        screenshot("admin-turnstile");
        form.locator("button[type=submit]").click();
        expectNotice("Cloudflare Turnstile 설정을 저장했습니다.");
        assertThat(page.locator("#turnstile-secret-key")).hasValue("");
        assertThat(page.locator("#turnstile-secret-key")).hasAttribute("placeholder", "저장됨");
        assertThat(page.locator("#turnstile-pass-hours")).hasValue("12");
        assertThat(page.locator("#turnstile-site-when-busy")).not().isChecked();
        assertThat(page.locator(".turnstile-state")).hasText("꺼짐");
        org.assertj.core.api.Assertions.assertThat(page.content()).doesNotContain("browser-turnstile-secret");
    }

    @Test
    void theSettingsFileIsDownloadedAndWhatDiffersPutBack() throws Exception {
        siteSettings().keep("footer.text", "site.description");
        boardForVisitors("browser_file", "파일 게시판");
        openFromMenu("settings-file");
        assertThat(page.locator("#settings-upload")).isHidden();
        assertThat(page.locator("[name=part][value=ipBlocks]")).not().isChecked();
        page.locator("#all-groups").uncheck();
        assertThat(page.locator("[name=group]").first()).not().isChecked();
        page.locator("#all-groups").check();
        screenshot("admin-settings-file-download");
        var download = page.waitForDownload(() -> page.locator("#download-submit").click());
        var saved = java.nio.file.Files.readString(download.path());
        org.assertj.core.api.Assertions.assertThat(saved).contains("\"format\":\"javaboard-site-settings\"", "\"boards\"")
                .doesNotContain("ipBlocks");

        page.locator("#settings-file-tabs [data-tab=upload]").click();
        choose("no settings");
        assertThat(page.locator(".site-toast").last()).containsText("내려받은 파일이 아닙니다");
        choose(saved);
        assertThat(page.locator("#upload-note")).containsText("게시판 설정 말고는 바뀔 것이 없습니다");
        assertThat(page.locator("#upload-apply")).isDisabled();
        page.locator("#upload-cancel").click();

        choose("""
                {"format":"javaboard-site-settings","savedAt":"2026-12-20T00:12:00Z",
                 "settings":{"footer.text":"<b>파일의 바닥글</b>","site.icon":"gone.png"},
                 "parts":{"emailDomainBlocks":{"blocks":[{"value":"browser-file.example"}]},
                  "boards":{"boards":[{"name":"옛 게시판","settings":{"pageRows":33},"categories":[],"skinOptions":{},
                   "points":{"enabled":false,"write":0,"read":0,"comment":0,"articleDelete":0,"commentDelete":0,"recommended":0},
                   "texts":{"template":null,"templateEnabled":false,"notice":null,"noticePosition":"NONE"}}]}}}""");
        assertThat(page.locator("#upload-settings h3")).hasText("사이트 설정 1개");
        assertThat(page.locator("#upload-refused")).containsText("적용하지 않는 것 1개");
        assertThat(page.locator("#upload-parts")).containsText("이메일 도메인 차단 1개 더하기");
        var board = page.locator("#upload-board-list > div:has-text('/browser_file')");
        assertThat(board.locator("select")).hasValue("");
        board.locator("select").selectOption("0");
        assertThat(board.locator("[data-lines]")).hasText("한 쪽에 보이는 글 15 → 33");
        screenshot("admin-settings-file-upload");
        page.locator("#upload-apply").click();
        expectNotice("설정 파일을 적용했습니다.");
        org.assertj.core.api.Assertions.assertThat(settingRepository.findById("footer.text").orElseThrow().getSettingValue()).isEqualTo("<b>파일의 바닥글</b>");
        assertThat(page.locator("#settings-upload")).isVisible();
    }

    private void choose(String content) {
        page.locator("#settings-file").setInputFiles(new FilePayload("site-settings.json", "application/json",
                content.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    }

    @Test
    void attendanceSettingsAreSavedFromTheirScreen() {
        siteSettings().keep("attendance.arrival_bonuses");
        page.navigate("/admin/attendance");
        var form = page.locator("#attendance-settings");
        form.locator("#attendance-min-points").fill("20");
        form.locator("#attendance-max-points").fill("10");
        form.locator("button[type=submit]").click();
        assertThat(page.locator("#attendance-errors")).containsText("최소 포인트가 최대 포인트보다 클 수 없습니다.");
        form.locator("#attendance-min-points").fill("1");
        form.locator("#attendance-arrival-bonuses").fill("30, 20, 10");
        screenshot("admin-attendance");
        form.locator("button[type=submit]").click();
        expectNotice("출석체크 설정을 저장했습니다.");
        assertThat(page.locator("#attendance-arrival-bonuses")).hasValue("30,20,10");
    }

    @Test
    void miniGameSettingsAreSavedFromTheirOwnMenu() {
        page.navigate("/admin/minigames");
        var snail = page.locator("form.game-form[data-game=snail]");
        snail.locator("input[name='minigame.snail.snails']").fill("6");
        snail.locator("button[type=submit]").click();
        expectNotice("달팽이 경주 설정을 저장했습니다.");
        assertThat(page.locator("form.game-form[data-game=snail] input[name='minigame.snail.snails']")).hasValue("6");

        // What the game pays back on average follows the numbers while they are typed.
        var payback = page.locator("form.game-form[data-game=snail] .game-payback");
        page.locator("form.game-form[data-game=snail] input[name='minigame.snail.snails']").fill("5");
        assertThat(payback).hasText("100점을 걸면 평균 90점을 돌려줍니다. 할수록 포인트가 줄어듭니다. 건 것보다 더 받는 판은 40%입니다.");
        screenshot("admin-minigame-payback");
        page.locator("form.game-form[data-game=snail] input[name='minigame.snail.first_times']").fill("3.5");
        assertThat(payback).containsText("평균 110점을 돌려줍니다. 할수록 포인트가 늘어납니다.");
        screenshot("admin-minigame-payback-over");
        page.locator("form.game-form[data-game=snail] input[name='minigame.snail.first_times']").fill("");
        assertThat(payback).isHidden();
        page.locator("form.game-form[data-game=snail] input[name='minigame.snail.first_times']").fill("2.5");

        page.locator("form.game-form[data-game=snail] input[name='minigame.snail.snails']").fill("30");
        page.locator("form.game-form[data-game=snail] button[type=submit]").click();
        assertThat(page.locator("#game-snail-errors")).containsText("달팽이 수는");
        page.locator("form.game-form[data-game=snail] input[name='minigame.snail.snails']").fill("5");
        saveAgain("form.game-form[data-game=snail] button[type=submit]");
        expectNotice("달팽이 경주 설정을 저장했습니다.");
    }

    /** The comment bot's name goes in on Enter without saving the card, a member's nickname is refused, and it is kept. */
    /** The site's own hundred questions are there from the start. */
    @Test
    void theKeptQuestionsOfAVsBAreAddedPutInOrderAndDeletedInPlace() {
        page.navigate("/admin/minigames");
        var rows = page.locator("#vote-questions .vote-questions > li:visible");
        assertThat(rows).hasCount(10);
        var days = page.locator("input[name='minigame.vote.days']");
        days.fill("9");
        page.locator("#vote-question-new [name=choiceA]").fill("브라우저 하나");
        page.locator("#vote-question-new [name=choiceB]").fill("브라우저 둘");
        page.locator("#vote-question-new button[type=submit]").click();
        expectNotice("맨 위에 추가했습니다.");
        assertThat(rows.first()).containsText("브라우저 하나 vs 브라우저 둘");
        assertThat(rows.first().locator(".vote-question-next")).isVisible();
        assertThat(days).hasValue("9");
        screenshot("admin-vote-questions");

        expectStatus(400);
        page.locator("#vote-question-new button[type=submit]").click();
        assertThat(page.locator("#vote-question-errors")).isVisible();
        expectStatus(409);
        page.locator("#vote-question-new [name=choiceA]").fill("브라우저 둘");
        page.locator("#vote-question-new [name=choiceB]").fill("브라우저 하나");
        page.locator("#vote-question-new button[type=submit]").click();
        assertThat(page.locator("#vote-question-errors")).containsText("같은 질문이 이미 있습니다.");

        // Dragged below everything shown, it stays among the ten: those not shown keep their place.
        var grip = rows.first().locator(".pc-grip");
        grip.scrollIntoViewIfNeeded();
        var from = grip.boundingBox();
        page.mouse().move(from.x + 5, from.y + 10);
        page.mouse().down();
        page.mouse().move(from.x + 5, from.y + 80);
        page.mouse().up();
        assertThat(page.locator(".site-toast")).containsText("번째로 옮겼습니다.");
        assertThat(rows.first()).not().containsText("브라우저 하나");
        rows.nth(8).locator(".pc-grip").press("ArrowDown");
        expectNotice("10번째로 옮겼습니다.");
        rows.nth(9).locator(".pc-grip").press("ArrowDown");
        assertThat(rows).hasCount(10);
        page.reload();
        var mine = page.locator("#vote-questions li[data-text='브라우저 하나 vs 브라우저 둘']");
        assertThat(mine).isVisible();
        page.setViewportSize(390, 844);
        expectNoSidewaysScroll("questions on a phone");
        screenshot("admin-vote-questions-phone");
        page.setViewportSize(1280, 900);
        mine.locator("[value=TOP]").click();
        expectNotice("맨 위로 옮겼습니다.");
        assertThat(rows.first()).containsText("브라우저 하나");

        page.locator("#vote-questions [data-more=WAITING]").click();
        org.assertj.core.api.Assertions.assertThat(rows.count()).isGreaterThan(90);
        rows.first().locator("[data-delete]").click();
        page.locator(".ask-box-yes").click();
        expectNotice("질문을 삭제했습니다.");
        assertThat(mine).hasCount(0);
        org.assertj.core.api.Assertions.assertThat(rows.count()).as("still all of them").isGreaterThan(90);
    }

    @Test
    void aKeptQuestionOfAVsBUnfoldsToChangeItsWordsAndPhotos() {
        page.navigate("/admin/minigames");
        var add = page.locator("#vote-question-new");
        add.locator("[name=choiceA]").fill("사진 하나");
        add.locator("[name=choiceB]").fill("사진 둘");
        add.locator("[name=filesA]").setInputFiles(new FilePayload("a.png", "image/png", TestPictures.png(1600, 900)));
        assertThat(add.locator("[data-side=A] img")).isVisible();
        assertThat(add.locator(".vote-question-photo-add").first()).isHidden();
        screenshot("admin-vote-question-add");
        add.locator("button[type=submit]").click();
        expectNotice("맨 위에 추가했습니다.");
        assertThat(add.locator("[data-side=A]")).isHidden();
        var row = page.locator(".vote-questions > li").first();
        assertThat(row.locator(".vote-question-photos img")).hasCount(1);

        // What is typed elsewhere stays while the list is taken anew.
        add.locator("[name=choiceA]").fill("쓰던 것");
        row.locator("[data-edit]").click();
        var other = page.locator(".vote-questions > li").nth(1);
        other.locator("[data-edit]").click();
        other.locator("[name=choiceB]").fill("고치던 것");
        var form = row.locator(".vote-question-edit");
        assertThat(form.locator("[name=choiceA]")).hasValue("사진 하나");
        assertThat(form.locator("[data-side=A] img")).isVisible();
        form.locator("[name=choiceA]").fill("고친 하나");
        form.locator("[data-side=A] [data-remove]").click();
        assertThat(form.locator("[data-side=A]")).isHidden();
        form.locator("[name=filesB]").setInputFiles(new FilePayload("b.png", "image/png", TestPictures.png(900, 1600)));
        assertThat(form.locator("[data-side=B] img")).isVisible();
        assertThat(form.locator(".vote-question-photo-add").last()).isHidden();
        screenshot("admin-vote-question-edit");
        page.setViewportSize(390, 844);
        expectNoSidewaysScroll("a question being changed on a phone");
        screenshot("admin-vote-question-edit-phone");
        page.setViewportSize(1280, 900);
        form.locator("button[type=submit]").click();
        expectNotice("질문을 고쳤습니다.");
        assertThat(row.locator(".vote-question-words")).hasText("고친 하나 vs 사진 둘");
        assertThat(row.locator(".vote-question-photos img")).hasCount(1);
        assertThat(row.locator("[data-photo=B]")).isVisible();
        assertThat(other.locator("[name=choiceB]")).hasValue("고치던 것");
        assertThat(add.locator("[name=choiceA]")).hasValue("쓰던 것");

        other.locator("[data-cancel]").click();
        assertThat(other.locator(".vote-question-edit")).hasCount(0);
        assertThat(other.locator("[data-edit]")).isFocused();
        expectStatus(409);
        row.locator("[data-edit]").click();
        form.locator("[name=choiceA]").fill(other.getAttribute("data-a"));
        form.locator("[name=choiceB]").fill(other.getAttribute("data-b"));
        form.locator("button[type=submit]").click();
        assertThat(form.locator("[role=alert]")).containsText("같은 질문이 이미 있습니다.");
        form.locator("[data-cancel]").click();
        row.locator("[data-delete]").click();
        page.locator(".ask-box-yes").click();
        expectNotice("질문을 삭제했습니다.");
    }

    @Test
    void theCommentBotIsGivenANameThatNoMemberHas() {
        members().member("browser-comment-bot", PASSWORD, "댓글봇회원");
        page.navigate("/admin/minigames");
        var bot = page.locator("form.game-form:has(input[name='minigame.comment_bot.name'])");
        var name = bot.locator("input[name='minigame.comment_bot.name']");
        assertThat(bot.locator(".name-chip span")).hasText("댓글봇");
        bot.locator("[data-remove]").click();
        name.fill("댓글봇회원");
        name.press("Enter");
        assertThat(bot).containsText("회원이 쓰고 있는 닉네임입니다.");
        name.fill("행운봇");
        name.press("Enter");
        assertThat(bot.locator(".name-chip span")).hasText("행운봇");
        screenshot("admin-minigame-bot");
        bot.locator("button[type=submit]").click();
        expectNotice("댓글 봇 설정을 저장했습니다.");
        assertThat(bot.locator(".name-chip span")).hasText("행운봇");
        bot.locator("[data-remove]").click();
        name.fill("댓글봇");
        saveAgain("form.game-form:has(input[name='minigame.comment_bot.name']) button[type=submit]");
    }

    @Test
    void aSuperAdminChoosesWhoGetsWhichEmergencyAlertsAndTheThrottlingRules() {
        page.navigate("/admin/emergency-alerts");
        assertThat(page.locator("#token-missing")).isVisible();

        page.locator("#open-create").click();
        var dialog = page.locator("#recipient-dialog");
        dialog.locator("input[name=name]").fill("브라우저 운영자");
        dialog.locator("input[name=chatId]").fill("987654321");
        dialog.locator("input[name=kinds][value=RATE_LIMIT_BURST]").check();
        page.locator("#recipient-submit").click();
        expectNotice("브라우저 운영자을(를) 추가했습니다.");
        var row = page.locator("tr.recipient-row:has(.recipient-name:text-is('브라우저 운영자'))");
        assertThat(row.locator(".recipient-kinds")).containsText("스로틀링 급증");
        assertThat(row.locator(".recipient-kinds")).not().containsText("정기 작업 실패");

        row.locator(".edit-recipient").click();
        assertThat(dialog.locator("input[name=kinds][value=RATE_LIMIT_BURST]")).isChecked();
        dialog.locator("input[name=kinds][value=JOB_FAILED]").check();
        page.locator("#recipient-submit").click();
        expectNotice("브라우저 운영자을(를) 수정했습니다.");
        assertThat(row.locator(".recipient-kinds")).containsText("정기 작업 실패");

        var rules = page.locator("#rules-form");
        rules.locator("textarea[name=rules]").fill("1분 7");
        rules.locator("button[type=submit]").click();
        expectNotice("스로틀링 급증 조건을 저장했습니다.");
        assertThat(page.locator("#rules-form textarea[name=rules]")).hasValue("1분 7");
        page.locator("#rules-form textarea[name=rules]").fill("1분 5\n10분 20");
        saveAgain("#rules-form button[type=submit]");
        expectNotice("스로틀링 급증 조건을 저장했습니다.");

        row.locator(".delete-recipient").click();
        page.locator("#delete-confirm").click();
        expectNotice("브라우저 운영자을(를) 삭제했습니다.");
        assertThat(row).hasCount(0);
    }

    @Test
    void aSettingSavedFromASearchLeavesTheSearchWhereItWas() {
        siteSettings().keep("message.page_size");
        page.navigate("/admin/settings");
        var query = page.locator("#setting-query");
        query.fill("쪽지");
        var found = page.locator("#setting-found").textContent();
        var row = page.locator("tr.setting-row[data-key='message.page_size']");
        row.evaluate("row => row.scrollIntoView({ block: 'center' })");
        var top = ((Number) page.evaluate("Math.round(scrollY)")).intValue();
        assertThat(top).isPositive();
        row.locator(".edit-setting").click();
        page.locator("#settingValue").fill("17");
        page.locator("#setting-submit").click();
        expectNotice("설정 'message.page_size'을(를) 저장했습니다.");

        assertThat(query).hasValue("쪽지");
        assertThat(page.locator("#setting-found")).hasText(found);
        assertThat(page.locator("tr.setting-row[data-key='site.title']")).isHidden();
        assertThat(row.locator(".setting-value")).hasText("17");
        assertThat(((Number) page.evaluate("Math.round(scrollY)")).intValue()).as("where it was").isCloseTo(top, within(2));

        // Another screen and Back: still searched. The search ended by a tab stays ended.
        page.navigate("/admin/dashboard");
        page.goBack();
        assertThat(query).hasValue("쪽지");
        page.locator("#setting-tabs .setting-tab").first().click();
        page.reload();
        assertThat(query).hasValue("");
        assertThat(page.locator("section.setting-group:visible")).hasCount(1);
    }

    @Test
    void settingsAreFoundByWordsInAnyGroup() {
        page.navigate("/admin/settings");
        var groups = page.locator("section.setting-group:visible");
        var query = page.locator("#setting-query");
        query.fill("쪽지");
        // The tabs stay, none chosen while the settings of every group are searched.
        var tabs = page.locator("#setting-tabs .setting-tab");
        assertThat(tabs.first()).isVisible();
        assertThat(page.locator("#setting-tabs [aria-pressed='true']")).hasCount(0);
        assertThat(page.locator("tr.setting-row[data-key='message.page_size']")).isVisible();
        assertThat(page.locator("tr.setting-row[data-key='site.title']")).isHidden();
        var found = page.locator("tr.setting-row:visible").count();
        assertThat(page.locator("#setting-found")).hasText(found + "개를 찾았습니다.");
        // Arranging is for the whole list; a setting found is still changed.
        assertThat(page.locator(".move-item:visible, .move-group:visible, .delete-group:visible")).hasCount(0);
        assertThat(page.locator("tr.setting-row[data-key='message.page_size'] .edit-setting")).isVisible();
        screenshot("admin-settings-found");
        expectNoSidewaysScroll("admin-settings-found");

        query.fill("MESSAGE page_SIZE");
        assertThat(page.locator("tr.setting-row:visible")).hasCount(1);
        assertThat(groups).hasCount(1);
        page.locator("tr.setting-row[data-key='message.page_size'] .edit-setting").click();
        assertThat(page.locator("#settingKey")).hasValue("message.page_size");
        page.keyboard().press("Escape");

        query.fill("없는설정이름");
        assertThat(page.locator("#setting-found")).hasText("찾는 설정이 없습니다.");
        assertThat(groups).hasCount(0);
        query.fill("");
        assertThat(page.locator("#setting-found")).isHidden();
        assertThat(tabs.first()).hasAttribute("aria-pressed", "true");
        assertThat(groups).hasCount(1);
        assertThat(page.locator("tr.setting-row[data-key='site.title']")).isVisible();
        assertThat(page.locator("section.setting-group:visible .move-group").first()).isVisible();

        // A tab chosen while searching ends the search.
        query.fill("쪽지");
        tabs.filter(new Locator.FilterOptions().setHasText("포인트")).click();
        assertThat(query).hasValue("");
        assertThat(groups).hasCount(1);
        assertThat(groups).hasAttribute("data-group-name", "포인트");
        assertThat(page.locator("tr.setting-row[data-key='point.enabled']")).isVisible();
    }

    /** The key cannot be changed, so the cursor waits in the value: after its text, or on the radio chosen now. */
    @Test
    void editingASettingStartsInItsValue() {
        page.navigate("/admin/settings#setting-site.title");
        var value = page.locator("#settingValue");
        assertThat(value).isFocused();
        var title = value.inputValue();
        page.keyboard().type("!");
        assertThat(value).hasValue(title + "!");

        page.navigate("/admin/dashboard");
        expectTheBrowserAsked();
        page.navigate("/admin/settings#setting-member.signature_enabled");
        assertThat(page.locator("#boolean-value input:checked")).isFocused();

        page.navigate("/admin/dashboard");
        page.navigate("/admin/settings#setting-comment.order");
        assertThat(page.locator("#choice-options input:checked")).isFocused();
    }

    /** User decision 2026-12-28: a request limit is edited line by line, each with a box saying whether to alert. */
    @Test
    void aRequestLimitIsEditedLineByLineWithItsAlerts() {
        var key = "app.rate_limits";
        var stored = settingRepository.findById(key).orElseThrow();
        var before = stored.getSettingValue();
        // Far more than this test asks for; it is the web that this browser uses.
        stored.setSettingValue("1분 100\n10분 300");
        settingRepository.save(stored);
        try {
            page.navigate("/admin/settings#setting-" + key);
            var rows = page.locator("#limit-rows .limit-row");
            assertThat(rows).hasCount(2);
            assertThat(page.locator("#settingValue")).isHidden();
            assertThat(rows.first().locator(".limit-length")).isFocused();
            assertThat(rows.first().locator(".limit-length")).hasValue("1");
            assertThat(rows.first().locator(".limit-max")).hasValue("100");
            assertThat(page.locator(".limit-alerts:checked")).hasCount(2); // Told of until unchecked.
            rows.nth(0).locator(".limit-alerts").uncheck();
            rows.nth(1).locator(".limit-alerts").uncheck();
            page.locator("#limit-add").click();
            assertThat(rows.nth(2).locator(".limit-length")).isFocused();
            rows.nth(2).locator(".limit-length").fill("1");
            rows.nth(2).locator(".limit-unit").selectOption("시간");
            rows.nth(2).locator(".limit-max").fill("많이");
            page.locator("#setting-submit").click();
            assertThat(page.locator("#setting-dialog [role=alert]").first()).containsText("숫자로 적으세요");
            rows.nth(2).locator(".limit-max").fill("2,000");
            page.locator("#limit-add").click(); // Left empty: no line.
            screenshot("admin-settings-request-limit");
            page.locator("#setting-submit").click();
            expectNotice("설정 '" + key + "'을(를) 저장했습니다.");
            assertThat(settingRepository.findById(key).orElseThrow().getSettingValue())
                    .isEqualTo("1분 100 알림 없음\n10분 300 알림 없음\n1시간 2000");

            page.navigate("/admin/dashboard"); // Without the notice, which the second saving shows again.
            page.navigate("/admin/settings#setting-" + key);
            assertThat(rows).hasCount(3);
            assertThat(rows.nth(0).locator(".limit-alerts")).not().isChecked();
            assertThat(rows.nth(2).locator(".limit-alerts")).isChecked();
            page.setViewportSize(390, 844);
            screenshot("admin-settings-request-limit-phone");
            expectNoSidewaysScroll("admin-settings-request-limit-phone");
            for (int left = 3; left > 0; left--) {
                rows.first().locator(".limit-remove").click();
            }
            assertThat(page.locator("#limit-add")).isFocused();
            page.locator("#setting-submit").click();
            expectNotice("설정 '" + key + "'을(를) 저장했습니다.");
            assertThat(settingRepository.findById(key).orElseThrow().getSettingValue()).isEmpty();
        } finally {
            var changed = settingRepository.findById(key).orElseThrow();
            changed.setSettingValue(before);
            settingRepository.save(changed);
        }
    }

    @Test
    void settingsAreEditedAndMovedBetweenGroups() {
        var signature = settingRepository.findById("member.signature_enabled").orElseThrow();
        var robots = settingRepository.findById("seo.robots_txt").orElseThrow();
        try {
            page.navigate("/admin/settings");
            // Group tabs: the first group (사이트 기본) shows alone until another tab is chosen.
            var tabs = page.locator("#setting-tabs .setting-tab");
            assertThat(tabs.first()).hasAttribute("aria-pressed", "true");
            assertThat(page.locator("section.setting-group:visible")).hasCount(1);
            // 미분류 gets a tab only when it holds settings.
            assertThat(tabs.filter(new Locator.FilterOptions().setHasText("미분류"))).hasCount(0);
            // The site icon is a row of that group: it shows the picture, and 수정 opens the upload dialog.
            var iconRow = page.locator("tr.setting-row[data-key='site.icon']");
            assertThat(iconRow.locator(".setting-value img")).isVisible();
            iconRow.locator(".setting-page").click();
            assertThat(page.locator("#site-icon")).isVisible();
            assertThat(page.locator("#site-icon-preview")).isVisible();
            page.locator("#site-icon [data-close]").click();
            assertThat(page.locator("#site-icon")).isHidden();
            var shareRow = page.locator("tr.setting-row[data-key='site.share_picture']");
            assertThat(shareRow.locator(".setting-value img")).isVisible();
            screenshot("admin-settings-share-row");
            shareRow.locator(".setting-page").click();
            assertThat(page.locator("#share-picture-preview")).isVisible();
            screenshot("admin-settings-share-picture");
            page.locator("#share-picture [data-close]").click();
            var messageTab = tabs.filter(new Locator.FilterOptions().setHasText("쪽지"));
            messageTab.click();
            assertThat(messageTab).hasAttribute("aria-pressed", "true");
            assertThat(page.locator("section.setting-group:visible")).hasAttribute("data-group-name", "쪽지");
            screenshot("admin-settings-tabs");
            page.reload();
            assertThat(messageTab).hasAttribute("aria-pressed", "true");
            assertThat(page.locator("section.setting-group[data-group-name='쪽지'] tr.setting-row[data-key='message.page_size']")).isVisible();

            page.locator("#new-group").click();
            page.locator("#group-form input[name=name]").fill("브라우저 그룹");
            page.locator("#group-submit").click();
            expectNotice("그룹 '브라우저 그룹'을(를) 추가했습니다.");

            // A setting's value is edited in the dialog (no type or description to change), and it may change group.
            var key = "member.signature_enabled";
            var group = page.locator("tr.setting-row[data-key='" + key + "']").locator("xpath=ancestor::section").getAttribute("data-group-name");
            // "회원" is not "새 회원".
            tabs.filter(new Locator.FilterOptions().setHasText(Pattern.compile("^\\s*" + group))).click();
            page.locator("tr.setting-row[data-key='" + key + "'] .edit-setting").click();
            assertThat(page.locator("#setting-dialog")).isVisible();
            assertThat(page.locator("#settingKey")).hasValue(key);
            assertThat(page.locator("#settingKey")).hasAttribute("readonly", "");
            assertThat(page.locator("#valueType")).hasCount(0);
            assertThat(page.locator("#description")).hasCount(0);
            // A BOOLEAN value shows true/false radios instead of the text area.
            assertThat(page.locator("#text-value")).isHidden();
            page.locator("#groupId").selectOption(new com.microsoft.playwright.options.SelectOption().setLabel("브라우저 그룹"));
            page.locator("#boolean-value input[value=true]").check();
            page.locator("#setting-submit").click();
            expectNotice("설정 '" + key + "'을(를) 저장했습니다.");
            // The page comes back on the setting's new group.
            var row = page.locator("section[data-group-name='브라우저 그룹'] tr.setting-row[data-key='" + key + "']");
            assertThat(row).isVisible();
            assertThat(row).containsText("true");
            assertThat(settingRepository.findById(key)).hasValueSatisfying(setting ->
                    assertThat(setting.getSettingValue()).isEqualTo("true"));

            // A setting changed on another screen (수정 is a link there) moves with 그룹: the dialog without the value.
            tabs.filter(new Locator.FilterOptions().setHasText("봇 차단")).click();
            page.locator("tr.setting-row[data-key='seo.robots_txt'] .move-setting").click();
            assertThat(page.locator("#setting-title")).hasText("그룹 옮기기");
            assertThat(page.locator("#settingKey")).hasValue("seo.robots_txt");
            assertThat(page.locator("#text-value")).isHidden();
            assertThat(page.locator("#boolean-value")).isHidden();
            assertThat(page.locator("#choice-value")).isHidden();
            assertThat(page.locator("#groupId")).isFocused();
            screenshot("admin-settings-move-group");
            page.locator("#groupId").selectOption(new com.microsoft.playwright.options.SelectOption().setLabel("브라우저 그룹"));
            page.locator("#setting-submit").click();
            expectNotice("설정 'seo.robots_txt'을(를) '브라우저 그룹' 그룹으로 옮겼습니다.");
            assertThat(page.locator("section[data-group-name='브라우저 그룹'] tr.setting-row[data-key='seo.robots_txt']")).isVisible();
            assertThat(settingRepository.findById("seo.robots_txt")).hasValueSatisfying(setting ->
                    assertThat(setting.getSettingValue()).isEqualTo(robots.getSettingValue()));

            page.locator("section[data-group-name='브라우저 그룹'] .delete-group").click();
            agree();
            expectNotice("그룹 '브라우저 그룹'을(를) 삭제했습니다.");
        } finally {
            settingRepository.findById("seo.robots_txt").ifPresent(setting -> {
                setting.placeIn(robots.getGroupId(), robots.getSortOrder());
                settingRepository.save(setting);
            });
            // Other test classes in this context read the setting and its place.
            settingRepository.findById("member.signature_enabled").ifPresent(setting -> {
                setting.setSettingValue(signature.getSettingValue());
                setting.placeIn(signature.getGroupId(), signature.getSortOrder());
                settingRepository.save(setting);
            });
            settingGroupRepository.findByName("브라우저 그룹").ifPresent(settingGroupRepository::delete);
        }
    }

    @Test
    void thePolicyTextIsSavedAsADraftPublishedAndShownOnThePublicPageWithItsLineBreaks() {
        try {
            page.navigate("/admin/dashboard");
            openFromMenu("policies");
            page.waitForURL("**/admin/policies");
            assertThat(page.locator("nav[aria-label='관리자 메뉴'] a[href='/admin/policies']")).hasAttribute("aria-current", "page");
            assertThat(page.locator("#policy-terms-updated")).hasText("아직 게시되지 않음");

            var terms = page.locator("#policy-terms-content");
            terms.fill("제1조 (목적)\n이 약관은 <b>서비스</b> 이용 조건을 정합니댜.");
            assertThat(page.locator("#policy-terms .policy-count")).hasText("38");
            page.locator("#policy-terms button[type=submit]").click();

            expectNotice("이용약관 초안을 저장했습니다. 공개 화면은 게시해야 바뀝니다.");
            assertThat(page.locator("#policy-terms-updated")).hasText("아직 게시되지 않음");
            assertThat(page.locator("#policy-terms .policy-pending")).containsText("게시 안 된 초안 있음");

            page.locator("#policy-terms .policy-publish").click();
            assertThat(page.locator("#publish-dialog")).isVisible();
            assertThat(page.locator("#publish-help")).hasText("초안이 바로 공식 문서가 되어 공개 화면에 나와요.");
            page.locator("#publish-confirm").click();

            expectNotice("이용약관을(를) 게시했습니다.");
            assertThat(page.locator("#policy-terms-updated")).hasText(java.util.regex.Pattern.compile("^\\s*공식본 \\d{4}-\\d{2}-\\d{2}부터 시행\\s+·\\s+공개 화면 보기 ↗\\s*$"));
            assertThat(page.locator("#policy-terms .policy-public")).hasAttribute("href", "/legal/terms");
            assertThat(page.locator("#policy-terms .policy-pending")).hasCount(0);
            page.locator("#policy-terms .policy-versions summary").click();
            assertThat(page.locator("#policy-terms .policy-version-current")).containsText("현재");
            assertThat(page.locator("#policy-terms .policy-version-current .policy-version-page")).hasAttribute("href", "/legal/terms");

            // A typo is fixed in the official text opened below the current row; the draft above stays.
            terms.fill("제2조 크게 고치는 중");
            page.locator("#policy-terms .policy-typo").click();
            var typo = page.locator("#policy-terms-typo-content");
            assertThat(page.locator("#policy-terms .policy-version-current + .policy-typo-form")).isVisible(); // right below the current row
            assertThat(typo).hasValue("제1조 (목적)\n이 약관은 <b>서비스</b> 이용 조건을 정합니댜.");
            screenshot("admin-policies");
            typo.fill("제1조 (목적)\n이 약관은 <b>서비스</b> 이용 조건을 정합니다.");
            page.locator("#policy-terms-typo .policy-typo-save").click();
            expectNotice("이용약관의 오타를 고쳤습니다. 초안은 그대로입니다.");
            assertThat(terms).hasValue("제2조 크게 고치는 중"); // typed but not saved: kept over the reload

            page.navigate("/legal/terms");
            var content = page.locator(".policy-content");
            assertThat(content).hasText("제1조 (목적)\n이 약관은 <b>서비스</b> 이용 조건을 정합니다.");
            assertThat(content.locator("b")).hasCount(0);
            assertThat(((Number) content.evaluate("element => element.getBoundingClientRect().height")).doubleValue())
                    .as("two lines").isGreaterThan(40);
            assertThat(page.locator("#site-footer a[href='/legal/privacy']")).hasText("개인정보처리방침");
        } finally {
            jdbcTemplate.update("DELETE FROM policy_versions");
            jdbcTemplate.update("DELETE FROM policy_drafts");
            var terms = settingRepository.findById("policy.terms").orElseThrow();
            terms.setSettingValue("");
            settingRepository.save(terms);
        }
    }

    /** One document shows at a time; text typed in one stays while another is saved and the page reloads. */
    @Test
    void policyTabsKeepUnsavedTextOfOtherDocuments() {
        try {
            page.navigate("/admin/policies");
            var documents = page.locator(".policy-document:visible");
            assertThat(documents).hasCount(1);
            assertThat(documents).hasId("policy-terms");
            var termsTab = page.locator("#policy-tabs [data-tab=terms]");
            var marketingTab = page.locator("#policy-tabs [data-tab=marketing]");
            assertThat(termsTab.locator(".policy-tab-unsaved")).isHidden();
            // The marks show only for a document that has a draft or a scheduled version.
            assertThat(page.locator("#policy-tabs")).not().containsText("초안");
            assertThat(page.locator("#policy-tabs")).not().containsText("예약");

            page.locator("#policy-terms-content").fill("쓰다 만 약관");
            assertThat(termsTab.locator(".policy-tab-unsaved")).isVisible();
            marketingTab.click();
            assertThat(documents).hasId("policy-marketing");
            page.locator("#policy-marketing-content").fill("마케팅 동의 초안");
            page.locator("#policy-marketing .policy-save").click();

            expectNotice("마케팅 정보 수신 동의 초안을 저장했습니다. 공개 화면은 게시해야 바뀝니다.");
            assertThat(documents).hasId("policy-marketing"); // the reload stays on the saved document
            assertThat(marketingTab).containsText("초안");
            assertThat(marketingTab.locator(".policy-tab-unsaved")).isHidden();
            assertThat(termsTab.locator(".policy-tab-unsaved")).isVisible();
            termsTab.click();
            assertThat(page.locator("#policy-terms-content")).hasValue("쓰다 만 약관");
        } finally {
            jdbcTemplate.update("DELETE FROM policy_drafts");
        }
    }

    /**
     * Saves what was just saved once more. Saving loads the page again, and until then the notice of the time before is
     * still there: what comes next would be done on the page about to go.
     */
    private void saveAgain(String submit) {
        page.waitForNavigation(() -> page.locator(submit).click());
    }
}
