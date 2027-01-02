package com.javaboard.browser;

import com.javaboard.domain.board.BoardGroup;
import com.javaboard.domain.member.User;
import com.javaboard.repository.board.ArticleRepository;
import com.javaboard.repository.board.BoardGroupRepository;
import com.javaboard.repository.board.BoardRepository;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.report.ReportReasons;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.javaboard.support.BrowserTest;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.SelectOption;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.regex.Pattern;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

/** Boards, their groups and categories, popular posts and reports. */
@BrowserTest
class AdminBoardsBrowserTest extends AdminBrowserTestSupport {

    @Autowired
    private BoardGroupRepository boardGroups;

    @Autowired
    private SettingCache settingCache;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private SiteSettingRepository settingRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private BoardRepository boardRepository;

    @Autowired
    private ArticleRepository articleRepository;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Test
    void boardGroupsAndBoardsAreSetUpWithTheirPermissionTables() {
        page.navigate("/admin/board-groups");
        page.locator("#open-create").click();
        var group = page.locator("#group-dialog");
        assertThat(group.locator(".required-mark")).hasCount(2);
        group.locator("input[name=code]").fill("browser_group");
        group.locator("input[name=name]").fill("브라우저 그룹");
        saveAndClose("#group-submit", "게시판 그룹 '브라우저 그룹'을(를) 등록했습니다.");
        page.locator("#open-create").click();
        group.locator("input[name=code]").fill("browser_other");
        group.locator("input[name=name]").fill("옮길 그룹");
        saveAndClose("#group-submit", "게시판 그룹 '옮길 그룹'을(를) 등록했습니다.");
        page.locator(".board-group-row:has-text('browser_other') .edit-acl").click();
        page.locator("#acl-dialog select.acl-level[data-permission=WRITE]").selectOption("3");
        saveAndLeave("#acl-save", "'옮길 그룹' 권한을 저장했습니다.");

        // A new group starts with everyone reading and members writing, replying and commenting.
        page.locator(".board-group-row:has-text('browser_group') .edit-acl").click();
        var acl = page.locator("#acl-dialog");
        assertThat(acl.locator("#acl-title")).hasText("브라우저 그룹 권한");
        assertThat(acl.locator("select.acl-level[data-permission=LIST]")).hasValue("1");
        assertThat(acl.locator("select.acl-level[data-permission=READ]")).hasValue("1");
        assertThat(acl.locator("select.acl-level[data-permission=WRITE]")).hasValue("2");
        assertThat(acl.locator("select.acl-level[data-permission=MANAGE]")).hasCount(0);
        assertThat(acl.locator("#acl-level-manage")).isHidden();
        assertThat(acl.locator("#acl-inherit")).isHidden();
        screenshot("admin-board-group-acl");
        acl.locator("[data-close]").click();

        page.navigate("/admin/boards");
        page.locator("#open-create").click();
        var board = page.locator("#board-dialog");
        board.locator("select[name=groupId]").selectOption(new SelectOption().setLabel("브라우저 그룹"));
        board.locator("input[name=code]").fill("browser_free");
        board.locator("input[name=name]").fill("브라우저 자유");
        board.locator("#board-setting-tabs [data-tab=write]").click();
        // Who else reads a secret post is asked only while the board has secret posts.
        assertThat(board.locator("input[name=secretPostsShared][value=false]")).isChecked();
        assertThat(board.locator("input[name=secretPostsShared][value=true]")).isHidden();
        board.locator("input[name=secretMode][value=OPTIONAL]").check();
        board.locator("input[name=secretPostsShared][value=true]").check();
        board.locator("input[name=secretMode][value=OFF]").check();
        assertThat(board.locator("input[name=editLockComments]")).hasValue("0");
        assertThat(board.locator("input[name=deleteLockComments]")).hasValue("1");
        board.locator("input[name=editLockComments]").fill("3");
        board.locator("#board-setting-tabs [data-tab=comments]").click();
        assertThat(board.locator("input[name=secretCommentsShared][value=false]")).isChecked();
        board.locator("input[name=secretCommentsShared][value=true]").check();
        assertThat(board.locator("input[name=authorClosesComments]")).not().isChecked();
        assertThat(board.locator("input[name=closeCommentsFrom]")).isHidden();
        assertThat(board.locator("input[name=closeCommentsFrom]")).hasValue("10");
        board.locator("input[name=authorClosesComments]").check();
        board.locator("input[name=closeCommentsFrom]").fill("7");
        screenshot("admin-board-secret-comments");
        board.locator("input[name=deletedCommentDisplay][value=HIDE]").check();
        // 댓글 holds only what is about comments; what a member does with a post is under 글 보기.
        assertThat(board.locator("input[name=commentPhotos]")).isVisible();
        for (var name : List.of("useRecommend", "useScrap", "useCollection", "useReport", "listUnderPost")) {
            assertThat(board.locator("input[name=" + name + "]")).isHidden();
        }
        // A long description does not squeeze the box beside it.
        assertThat(board.locator("input[name=commentPhotos]").boundingBox().width)
                .isEqualTo(board.locator("input[name=commentVideos]").boundingBox().width);
        screenshot("admin-board-create");
        saveAndClose("#board-submit", "게시판 '브라우저 자유'을(를) 만들었습니다.");
        var row = page.locator("tr.board-row:has-text('browser_free')");
        assertThat(row).containsText("그룹과 같음");
        assertThat(row.locator(".comment-display")).hasText("숨김");

        // Moving it to another group says what becomes of its permissions, before it is saved.
        row.locator(".edit-board").click();
        var moving = board.locator(".field-tip");
        assertThat(moving).isHidden();
        board.locator("select[name=groupId]").selectOption(new SelectOption().setLabel("옮길 그룹"));
        assertThat(moving).containsText("'옮길 그룹' 그룹과 같아집니다.");
        assertThat(moving).containsText("글쓰기: 회원만 → Lv 3부터");
        board.locator("select[name=groupId]").selectOption(new SelectOption().setLabel("브라우저 그룹"));
        assertThat(moving).isHidden();
        board.locator("[data-close]").click();

        // While the board follows its group, the table starts from the group's checkboxes; saving makes them its own.
        row.locator(".edit-acl").click();
        assertThat(acl.locator("#acl-status")).containsText("지금은 '브라우저 그룹' 그룹과 같습니다.");
        assertThat(acl.locator("select.acl-level[data-permission=READ]")).hasValue("1");
        acl.locator("select.acl-level[data-permission=READ]").selectOption("2");
        saveAndLeave("#acl-save", "'브라우저 자유' 권한을 저장했습니다.");
        assertThat(page.locator("tr.board-row:has-text('browser_free') .acl-state")).hasText("따로 정함");

        page.locator("tr.board-row:has-text('browser_free') .edit-acl").click();
        assertThat(acl.locator("select.acl-level[data-permission=READ]")).hasValue("2");
        assertThat(acl.locator("select.acl-level[data-permission=LIST]")).hasValue("1");
        assertThat(acl.locator("#acl-inherit")).hasText("'브라우저 그룹' 그룹과 같게 하기");
        acl.locator("#acl-inherit").click();
        expectSaved(acl);
        assertThat(acl.locator("#acl-status")).containsText("지금은 '브라우저 그룹' 그룹과 같습니다.");
        assertThat(acl.locator("select.acl-level[data-permission=READ]")).hasValue("1");
        // Saved once more from there, and back again.
        acl.locator("select.acl-level[data-permission=READ]").selectOption("2");
        assertThat(acl.locator("[data-unsaved]")).hasText("아직 저장 안 됨");
        page.locator("#acl-save").click();
        expectSaved(acl);
        assertThat(acl.locator("#acl-status")).containsText("이 게시판만 따로 정한 권한입니다.");
        acl.locator("#acl-inherit").click();
        assertThat(acl.locator("#acl-inherit")).isHidden();
        expectNotice("'브라우저 자유'의 권한이 이제 '브라우저 그룹' 그룹과 같습니다.");
        acl.locator("[data-close]").click();
        assertThat(page.locator("tr.board-row:has-text('browser_free') .acl-state")).hasText("그룹과 같음");

        // The permission overview lists the board under its group and opens the same permission table.
        page.navigate("/admin/acl");
        var overviewRow = page.locator("tr.acl-row:has-text('브라우저 자유')");
        assertThat(overviewRow.locator(".acl-state")).hasText("그룹과 같음");
        overviewRow.locator(".edit-acl").click();
        assertThat(acl.locator("#acl-status")).containsText("지금은 '브라우저 그룹' 그룹과 같습니다.");
        acl.locator("select.acl-level[data-permission=READ]").selectOption("2");
        saveAndLeave("#acl-save", "'브라우저 자유' 권한을 저장했습니다.");
        assertThat(overviewRow.locator(".acl-differs")).hasText("회원만");
        // Only the boards with permissions of their own, still so after the page is loaded again.
        page.locator("#acl-own-only").check();
        page.reload();
        assertThat(page.locator("#acl-own-only")).isChecked();
        assertThat(overviewRow).isVisible();
        assertThat(page.locator("tr.acl-row[data-own=false][data-type=BOARD]:visible")).hasCount(0);
        // What does not fit together is said, and the group's own beside a select that says something else.
        overviewRow.locator(".edit-acl").click();
        assertThat(acl.locator("select.acl-level[data-permission=DOWNLOAD]")).hasClass(Pattern.compile("field-noted"));
        assertThat(acl.locator(".field-tip:popover-open")).hasCount(0);
        acl.locator("select.acl-level[data-permission=READ]").selectOption("3");
        assertThat(acl.locator(".field-tip:popover-open")).containsText("\"파일 내려받기\" 권한이 \"글 읽기\"보다 넓습니다.");
        // It does not hold Escape back: the window asks at once about what was not saved.
        page.keyboard().press("Escape");
        assertThat(acl.locator(".field-tip:popover-open")).hasCount(0);
        page.locator(".ask-box-no").click();
        assertThat(acl).isVisible();
        acl.locator("select.acl-level[data-permission=READ]").selectOption("2");
        assertThat(acl.locator("label:has([data-permission=READ]) .acl-parent-level")).hasText("그룹은 누구나");
        acl.locator("select.acl-level[data-permission=DOWNLOAD]").selectOption("2");
        assertThat(acl.locator(".field-noted, .field-tip:popover-open")).hasCount(0);
        // Back to what the group has: it follows the group again.
        acl.locator("select.acl-level[data-permission=DOWNLOAD]").selectOption("1");
        acl.locator("select.acl-level[data-permission=READ]").selectOption("1");
        page.locator("#acl-save").click();
        assertThat(acl.locator("#acl-status")).containsText("이제 그룹을 따라갑니다.");
        acl.locator("select.acl-level[data-permission=READ]").selectOption("2");
        saveAndLeave("#acl-save", "'브라우저 자유' 권한을 저장했습니다.");
        page.locator("#acl-subject").selectOption("LEVEL:1");
        page.locator("#acl-subject-form button[type=submit]").click();
        assertThat(overviewRow.locator("td.acl-cell").nth(0)).containsText("됨");
        assertThat(overviewRow.locator("td.acl-cell").nth(1)).containsText("안 됨");
        screenshot("admin-acl-overview");
        page.navigate("/admin/boards");

        page.locator("tr.board-row:has-text('browser_free') .edit-board").click();
        assertThat(board.locator("input[name=code]")).hasAttribute("readonly", "");
        assertThat(board.locator("input[name=deletedCommentDisplay][value=HIDE]")).isChecked();
        assertThat(board.locator("input[name=secretCommentsShared][value=true]")).isChecked();
        assertThat(board.locator("input[name=secretPostsShared][value=true]")).isChecked();
        assertThat(board.locator("input[name=editLockComments]")).hasValue("3");
        assertThat(board.locator("input[name=authorClosesComments]")).isChecked();
        assertThat(board.locator("input[name=closeCommentsFrom]")).hasValue("7");
        board.locator("[data-close]").click();
        // The board's points, saved and read back; they go with the board.
        page.locator("tr.board-row:has-text('browser_free') .edit-points").click();
        var points = page.locator("#points-dialog");
        assertThat(points.locator("#points-title")).hasText("브라우저 자유 포인트");
        points.locator("input[name=enabled]").check();
        points.locator("input[name=write]").fill("10");
        points.locator("input[name=read]").fill("-5");
        points.locator("input[name=recommended]").fill("4");
        page.locator("#points-submit").click();
        expectSaved(points);
        points.locator("input[name=recommended]").fill("3");
        screenshot("admin-board-points");
        saveAndLeave("#points-submit", "'브라우저 자유' 포인트를 저장했습니다.");
        page.locator("tr.board-row:has-text('browser_free') .edit-points").click();
        assertThat(points.locator("input[name=read]")).hasValue("-5");
        assertThat(points.locator("input[name=recommended]")).hasValue("3");
        points.locator("[data-close]").click();
        // Picking the Q&A skin brings its 스킨 설정 button; the board's fee and reward limits are saved and read back.
        assertThat(page.locator("tr.board-row:has-text('browser_free') .edit-skin-options")).hasCount(0);
        page.locator("tr.board-row:has-text('browser_free') .edit-board").click();
        pickSkin(board, "qna");
        saveAndClose("#board-submit", "게시판 '브라우저 자유'을(를) 수정했습니다.");
        page.locator("tr.board-row:has-text('browser_free') .edit-skin-options").click();
        var skinOptions = page.locator("#skin-options-dialog");
        assertThat(skinOptions.locator("#skin-options-title")).hasText("브라우저 자유 Q&A 스킨 설정");
        assertThat(skinOptions.locator("input[name=feePercent]")).hasValue("10");
        skinOptions.locator("input[name=feePercent]").fill("20");
        skinOptions.locator("input[name=maxReward]").fill("5000");
        screenshot("admin-board-skin-options");
        saveAndLeave("#skin-options-submit", "'브라우저 자유' 스킨 설정을 저장했습니다.");
        page.locator("tr.board-row:has-text('browser_free') .edit-skin-options").click();
        assertThat(skinOptions.locator("input[name=feePercent]")).hasValue("20");
        assertThat(skinOptions.locator("input[name=maxReward]")).hasValue("5000");
        skinOptions.locator("input[name=feePercent]").fill("101");
        skinOptions.locator("input[name=maxReward]").fill("-1");
        page.locator("#skin-options-submit").click();
        assertThat(skinOptions.locator("input.admin-invalid")).hasCount(2);
        assertThat(page.locator(".field-tip")).containsText("채택 수수료(%)은(는) 0 이상 100 이하로 입력하세요.");
        skinOptions.locator("[data-close]").click();
        agree();
        // The write template and post notice: switching the notice on needs its text, then both are saved and read back.
        page.locator("tr.board-row:has-text('browser_free') .edit-write-texts").click();
        var writeTexts = page.locator("#write-texts-dialog");
        assertThat(writeTexts.locator("#write-texts-title")).hasText("브라우저 자유 양식·안내문");
        writeTexts.locator("input[name=noticePosition][value=BOTTOM]").check();
        page.locator("#write-texts-submit").click();
        assertThat(page.locator(".field-tip")).containsText("안내문을 입력하세요.");
        writeTexts.locator("input[name=templateEnabled]").check();
        writeTexts.locator("textarea[name=template]").fill("■ 상품명:\n■ 가격:");
        writeTexts.locator("textarea[name=notice]").fill("거래 전 확인하세요.");
        screenshot("admin-board-write-texts");
        saveAndLeave("#write-texts-submit", "'브라우저 자유' 양식·안내문을 저장했습니다.");
        page.locator("tr.board-row:has-text('browser_free') .edit-write-texts").click();
        assertThat(writeTexts.locator("textarea[name=template]")).hasValue("■ 상품명:\n■ 가격:");
        assertThat(writeTexts.locator("input[name=noticePosition][value=BOTTOM]")).isChecked();
        // In the web editor: the words typed so far come along, and a board of plain text says what becomes of the look.
        writeTexts.locator("input[name=templateFormat][value=RICH]").check();
        assertThat(page.locator(".ask-box")).containsText("이 게시판의 본문은 텍스트만 받습니다.");
        page.locator(".ask-box-yes").click();
        var written = writeTexts.locator("[data-written=template] .rich-input");
        assertThat(written).containsText("■ 상품명:");
        written.press("ControlOrMeta+a");
        writeTexts.locator("[data-written=template] [data-tool=bold]").click();
        screenshot("admin-board-write-texts-editor");
        saveAndLeave("#write-texts-submit", "'브라우저 자유' 양식·안내문을 저장했습니다.");
        page.locator("tr.board-row:has-text('browser_free') .edit-write-texts").click();
        assertThat(writeTexts.locator("input[name=templateFormat][value=RICH]")).isChecked();
        assertThat(writeTexts.locator("input[name=noticeFormat][value=TEXT]")).isChecked();
        assertThat(written.locator("strong").first()).containsText("■ 상품명:");
        writeTexts.locator("input[name=templateFormat][value=TEXT]").check();
        assertThat(writeTexts.locator("textarea[name=template]")).hasValue(Pattern.compile("■ 상품명:\\n+■ 가격:"));
        writeTexts.locator("[data-close]").click();
        agree();

        // The order is set on the group screen with ▲▼ (saved at once): the group's boards are listed in its card.
        page.locator("#open-create").click();
        board.locator("select[name=groupId]").selectOption(new SelectOption().setLabel("브라우저 그룹"));
        board.locator("input[name=code]").fill("browser_second");
        board.locator("input[name=name]").fill("브라우저 둘째");
        saveAndClose("#board-submit", "게시판 '브라우저 둘째'을(를) 만들었습니다.");
        page.navigate("/admin/board-groups");
        var card = page.locator(".board-group-row:has-text('browser_group')");
        assertThat(card.locator(".board-order-row")).hasCount(2);
        assertThat(card.locator(".board-order-row").first()).containsText("브라우저 자유");
        card.locator(".board-order-row:has-text('browser_second') .move-item[data-direction=UP]").click();
        assertThat(card.locator(".board-order-row").first()).containsText("브라우저 둘째");
        assertThat(card.locator(".board-order-row").first().locator(".move-item[data-direction=UP]")).isDisabled();
        page.navigate("/admin/boards");
        // Asked in a small box by the pressed button; a press elsewhere answers no.
        var delete = page.locator("tr.board-row:has-text('browser_second') .delete-board");
        delete.click();
        var asked = page.locator("#delete-dialog");
        assertThat(asked).hasClass(Pattern.compile("\\bask-box\\b"));
        var button = delete.boundingBox();
        var box = asked.boundingBox();
        assertThat(Math.min(Math.abs(box.y - button.y - button.height), Math.abs(button.y - box.y - box.height)))
                .as("right under or above the button").isBetween(4.0, 12.0);
        assertThat(box.x + box.width).as("clear of the room kept for a scrollbar")
                .isLessThanOrEqualTo(((Number) page.evaluate("document.documentElement.getBoundingClientRect().right")).doubleValue());
        screenshot("admin-ask-box");
        page.mouse().click(5, 5);
        assertThat(asked).isHidden();
        delete.click();
        page.locator("#delete-confirm").click();
        expectNotice("게시판 '브라우저 둘째'을(를) 삭제했습니다.");
        page.locator("tr.board-row:has-text('browser_free') .delete-board").click();
        page.locator("#delete-confirm").click();
        expectNotice("게시판 '브라우저 자유'을(를) 삭제했습니다.");

        page.navigate("/admin/board-groups");
        page.locator(".board-group-row:has-text('browser_group') .delete-group").click();
        page.locator("#delete-confirm").click();
        expectNotice("게시판 그룹 '브라우저 그룹'을(를) 삭제했습니다.");
    }

    @Test
    void administratorsMarkAndUnmarkANoticeFromTheBoardsScreen() {
        if (boardRepository.findByCode("browser_notice").isEmpty()) {
            transactionTemplate.executeWithoutResult(status -> {
                var group = boardGroups.save(new com.javaboard.domain.board.BoardGroup("browser_ntc_group", "공지 그룹", 0, true));
                var board = boardRepository.save(new com.javaboard.domain.board.Board(group, "browser_notice",
                        new com.javaboard.domain.board.BoardSettings("브라우저 공지", null, 15,
                                com.javaboard.domain.board.DeletedCommentDisplay.SHOW_TEXT, 0, true)));
                var author = userRepository.save(new User("browser-notice-writer", passwordEncoder.encode(PASSWORD)));
                articleRepository.saveAndFlush(com.javaboard.domain.board.Article.post(board, author, "알릴 글", "내용", false))
                        .startThread();
            });
        }
        page.navigate("/admin/boards");
        followNewTab(page.locator("tr.board-row:has-text('browser_notice') .board-notices"));
        page.waitForURL("**/admin/boards/*/notices");
        // While it is a notice it is above the posts and, the same row once more, in its place.
        var row = page.locator("tr.notice-article:has-text('알릴 글')").first();
        assertThat(row.locator(".notice-toggle")).hasText("공지로");
        screenshot("admin-board-notices");
        row.locator(".notice-toggle").click();
        expectNotice("공지로 정했습니다.");
        assertThat(row.locator(".notice-toggle")).hasText("공지 해제");
        row.locator(".notice-toggle").click();
        expectNotice("공지를 해제했습니다.");
        assertThat(row.locator(".notice-toggle")).hasText("공지로");
        row.locator(".secret-toggle").click();
        expectNotice("비밀글로 바꿨습니다.");
        assertThat(row.locator(".secret-toggle")).hasText("비밀글 해제");
        assertThat((Boolean) row.evaluate("""
                row => {
                    const lock = row.querySelector(".secret-mark svg").getBoundingClientRect();
                    const title = row.querySelector(".notice-title").getBoundingClientRect();
                    return lock.height > 10 && lock.height < 20 && lock.right <= title.left;
                }""")).as("a lock as large as the letters before the title").isTrue();
        screenshot("admin-board-notices-secret");
        row.locator(".secret-toggle").click();
        expectNotice("비밀글을 해제했습니다.");

        assertThat(row.locator(".site-notice-mark")).hasCount(0);
        row.locator(".notice-toggle").click();
        expectNotice("공지로 정했습니다.");
        assertThat(row.locator(".notice-mark")).isVisible();
        assertThat(page.locator("tr.notice-article:has-text('알릴 글')")).hasCount(2);
        row.locator(".site-notice-edit").click();
        var dialog = page.locator("#site-notice-dialog");
        assertThat(dialog).isVisible();
        assertThat(dialog.locator("#site-notice-off")).isHidden();
        assertThat(dialog.locator(".when-says")).hasText("지금부터 내릴 때까지 목록 위에 보입니다.");
        dialog.getByLabel("끝나는 때 정하기").check();
        dialog.getByLabel("끝 날짜").fill("2099-12-31");
        dialog.getByLabel("끝 시").selectOption("18");
        assertThat(dialog.locator(".when-says")).hasText("지금부터 2099년 12월 31일(목) 오후 6시까지 목록 위에 보입니다.");
        screenshot("admin-site-notice-dialog");
        dialog.locator("#site-notice-submit").click();
        expectNotice("전체 공지를 저장했습니다.");
        assertThat(row.locator(".site-notice-mark")).isVisible();
        assertThat(row.locator(".site-notice-period")).containsText("지금부터 ~ ");
        screenshot("admin-board-site-notice");
        row.locator(".site-notice-edit").click();
        assertThat(dialog.locator("input[name=endsAt]")).hasValue("2099-12-31T18:00");
        assertThat(dialog.getByLabel("끝 날짜")).hasValue("2099-12-31");
        dialog.locator("#site-notice-off").click();
        expectNotice("전체 공지를 해제했습니다.");
        assertThat(row.locator(".site-notice-edit")).hasText("전체 공지로");
        row.locator(".notice-toggle").click();
        expectNotice("공지를 해제했습니다.");
    }

    @Test
    void administratorsSetUpABoardsCategories() {
        boardGroups.save(new BoardGroup("category_setup", "분류 그룹", 0, true));
        page.navigate("/admin/boards");
        page.locator("#open-create").click();
        var board = page.locator("#board-dialog");
        board.locator("input[name=code]").fill("category_board");
        board.locator("input[name=name]").fill("분류 게시판");
        board.locator("#board-setting-tabs [data-tab=list]").click();
        board.locator("input[name=photoFilter]").check();
        board.locator("#board-setting-tabs [data-tab=write]").click();
        var typed = board.locator("#new-category");
        assertThat(typed).isHidden();
        board.locator("input[name=categoryMode][value=REQUIRED]").check();
        for (var name : java.util.List.of("서버", "네트워크", "스토리지")) {
            typed.fill(name);
            typed.press("Enter");
        }
        var names = board.locator("[data-category-rows] [data-name]");
        assertThat(names).hasText(new String[]{"서버", "네트워크", "스토리지"});
        typed.fill("서버");
        board.locator("[data-category-add]").click();
        assertThat(board.locator("[data-category-error]")).containsText("같은 이름의 카테고리가 있습니다: 서버");
        typed.fill("");
        board.locator("[aria-label='스토리지 위로']").click();
        board.locator("[aria-label='서버 이름 변경']").click();
        board.locator("[data-rename]:visible").fill("서버·PC");
        board.locator("[data-rename]:visible").press("Enter");
        assertThat(names).hasText(new String[]{"서버·PC", "스토리지", "네트워크"});
        typed.fill("기타");
        screenshot("admin-board-categories");
        // A name typed but not added yet is saved too.
        saveAndClose("#board-submit", "게시판 '분류 게시판'을(를) 만들었습니다.");

        var row = page.locator("tr.board-row:has-text('category_board')");
        assertThat(row.locator(".category-setting")).hasText("카테고리 4개(필수)");
        row.locator(".edit-board").click();
        assertThat(board.locator("input[name=photoFilter]")).isChecked();
        board.locator("#board-setting-tabs [data-tab=write]").click();
        assertThat(names).hasText(new String[]{"서버·PC", "스토리지", "네트워크", "기타"});
        board.locator("[aria-label='기타 삭제']").click();
        saveAndClose("#board-submit", "게시판 '분류 게시판'을(를) 수정했습니다.");
        assertThat(row.locator(".category-setting")).hasText("카테고리 3개(필수)");

        // 다른 게시판 설정 복사 brings the names along as new ones.
        page.locator("#open-create").click();
        board.locator("#open-copy").click();
        var copy = page.locator("#copy-dialog");
        copy.locator("#copy-from").selectOption(new SelectOption().setLabel("분류 게시판 (category_board)"));
        copy.locator("#copy-apply").click();
        board.locator("#board-setting-tabs [data-tab=write]").click();
        assertThat(names).hasText(new String[]{"서버·PC", "스토리지", "네트워크"});
        assertThat(board.locator("input[name=categoryMode][value=REQUIRED]")).isChecked();
        board.locator("[data-close]").first().click();
    }

    /** Saving leaves the dialog as it is, for more changes: the next save goes by what was stored. */
    @Test
    void aBoardStaysOpenAfterItIsSaved() {
        boardGroups.save(new BoardGroup("stay_open", "그대로 그룹", 0, true));
        page.navigate("/admin/boards");
        page.locator("#open-create").click();
        var board = page.locator("#board-dialog");
        var says = board.locator("[data-unsaved]");
        board.locator("select[name=groupId]").selectOption(new SelectOption().setLabel("그대로 그룹"));
        board.locator("input[name=code]").fill("stay_board");
        board.locator("input[name=name]").fill("그대로 게시판");
        board.locator("#board-setting-tabs [data-tab=write]").click();
        board.locator("input[name=categoryMode][value=OPTIONAL]").check();
        board.locator("#new-category").fill("서버"); // Typed but not added: saved too.
        page.locator("#board-submit").click();
        expectSaved(board);
        assertThat(board).isVisible();
        assertThat(board.locator("#board-dialog-name")).hasText("그대로 게시판");
        assertThat(board.locator("input[name=code]")).hasAttribute("readonly", "");
        assertThat(board.locator("#new-category")).isVisible(); // The group chosen stays.
        assertThat(board.locator(".board-extra[data-open=edit-points]")).isEnabled();
        var categoryIds = "SELECT c.id FROM board_categories c JOIN boards b ON b.id = c.board_id WHERE b.code = 'stay_board'";
        var category = jdbcTemplate.queryForObject(categoryIds, Long.class);

        // Saved again and again: the same board, its category the same one.
        board.locator("#board-setting-tabs [data-tab=view]").click();
        for (var report : List.of(true, false, true)) {
            board.locator("input[name=useReport]").setChecked(report);
            assertThat(says).hasText("아직 저장 안 됨");
            page.locator("#board-submit").click();
            expectSaved(board);
            assertThat(board.locator("input[name=useReport]")).isVisible();
            assertThat(jdbcTemplate.queryForObject("SELECT use_report FROM boards WHERE code = 'stay_board'", Boolean.class))
                    .isEqualTo(report);
        }
        assertThat(jdbcTemplate.queryForList(categoryIds, Long.class)).containsExactly(category);
        screenshot("admin-board-saved");

        // Its points open after the list was loaded again, and once only.
        board.locator(".board-extra[data-open=edit-points]").click();
        var points = page.locator("#points-dialog");
        assertThat(points.locator("#points-title")).hasText("그대로 게시판 포인트");
        assertThat(points).isVisible();
        assertThat(board).isHidden();
        assertThat(page.locator("tr.board-row:has-text('stay_board') .report-setting")).isVisible();
        assertThat(page.url()).doesNotContain("#");
        points.locator("[data-close]").click();
    }

    /** The browser puts the list back to where it was: the board saved is shown all the same, wherever it is. */
    @Test
    void theListGoesToTheBoardSavedFarDownIt() {
        var group = boardGroups.save(new BoardGroup("far_down", "긴 목록 그룹", 0, true));
        for (int i = 10; i < 25; i++) {
            boardRepository.save(new com.javaboard.domain.board.Board(group, "far_" + i,
                    new com.javaboard.domain.board.BoardSettings("긴 목록 " + i, null, 15,
                            com.javaboard.domain.board.DeletedCommentDisplay.SHOW_TEXT, i, true)));
        }
        page.navigate("/admin/boards");
        page.locator("tr.board-row:has-text('far_24') .edit-board").click();
        page.locator("#board-dialog input[name=description]").fill("맨 아래");
        page.evaluate("scrollTo(0, 0)");
        saveAndClose("#board-submit", "게시판 '긴 목록 24'을(를) 수정했습니다.");
    }

    /** What was copied from another board goes along with one save, not with every one after it. */
    @Test
    void whatIsCopiedIntoABoardIsCopiedOnce() {
        var group = boardGroups.save(new BoardGroup("copy_once", "한 번 그룹", 0, true));
        for (var code : List.of("once_from", "once_to")) {
            boardRepository.save(new com.javaboard.domain.board.Board(group, code,
                    new com.javaboard.domain.board.BoardSettings(code, null, 15,
                            com.javaboard.domain.board.DeletedCommentDisplay.SHOW_TEXT, 0, true)));
        }
        page.navigate("/admin/boards");
        page.locator("tr.board-row:has-text('once_to') .edit-board").click();
        var board = page.locator("#board-dialog");
        board.locator("#open-copy").click();
        var copy = page.locator("#copy-dialog");
        copy.locator("#copy-from").selectOption(new SelectOption().setLabel("once_from (once_from)"));
        copy.locator("input[name=copyPoints]").check();
        copy.locator("#copy-apply").click();
        var sent = new java.util.ArrayList<String>();
        page.onRequest(request -> {
            if (request.method().equals("PUT")) {
                sent.add(request.postData());
            }
        });
        page.locator("#board-submit").click();
        expectSaved(board);
        assertThat(board.locator("#copy-summary")).isHidden();
        board.locator("input[name=description]").fill("다시 저장");
        saveAndClose("#board-submit", "게시판 'once_to'을(를) 수정했습니다.");
        assertThat(sent).hasSize(2);
        assertThat(sent.getFirst()).contains("\"points\":true");
        assertThat(sent.getLast()).contains("\"copy\":null");
    }

    /** Every setting is a row of its own: it explains itself when asked, and what counts only while another is on hides with it. */
    @Test
    void aBoardsSettingsAreRowsThatExplainThemselvesWhenAsked() {
        boardGroups.save(new BoardGroup("setting_rows", "설정 줄 그룹", 0, true));
        page.navigate("/admin/boards");
        page.locator("#open-create").click();
        var board = page.locator("#board-dialog");
        assertThat(board.locator("#board-extra-note")).isVisible();
        assertThat(board.locator(".opt-row:has(.opt-more:empty)")).hasCount(0); // A question mark has something to say.
        board.locator("#board-setting-tabs [data-tab=list]").click();
        var ask = board.locator("[aria-label='새 글 표시 설명']");
        var explained = board.locator(".opt-row:has([name=newMarkHours]) .opt-more");
        assertThat(explained).isHidden();
        ask.click();
        assertThat(ask).hasAttribute("aria-expanded", "true");
        assertThat(explained).containsText("0이면 붙이지 않습니다.");
        ask.click();
        assertThat(explained).isHidden();
        ask.click();

        assertThat(board.locator("input[name=popularMinViews]")).isHidden();
        board.locator("input[name=popularEnabled]").check();
        assertThat(board.locator("input[name=popularMinViews]")).isVisible();
        board.locator("#board-setting-tabs [data-tab=files]").click();
        // The photos of comments go by the size of one file, so it shows without attachments too.
        assertThat(board.locator("input[name=attachmentMaxCount]")).isHidden();
        assertThat(board.locator("input[name=attachmentMaxMb]")).isVisible();

        // The names of the groups stay on one line and nothing runs out of the dialog, on a phone too.
        for (int width : new int[]{1280, 390}) {
            page.setViewportSize(width, 800);
            for (var tab : board.locator("#board-setting-tabs [data-tab]").all()) {
                tab.click();
                org.assertj.core.api.Assertions.assertThat((Boolean) board.evaluate("""
                        dialog => {
                            const tabs = [...dialog.querySelectorAll("[data-tab]")].map(tab => tab.offsetTop);
                            const shown = dialog.querySelector(".opt-dialog-groups");
                            return new Set(tabs).size === 1 && shown.scrollWidth <= shown.clientWidth && shown.scrollTop === 0;
                        }""")).as(width + " " + tab.textContent()).isTrue();
            }
        }
        page.setViewportSize(1280, 800);
        board.locator("[data-close]").first().click();
        agree();
        // Opened again, every explanation is closed.
        page.locator("#open-create").click();
        assertThat(ask).hasAttribute("aria-expanded", "false");
        board.locator("[data-close]").first().click();
    }

    /** User request 2027-01-01: Tab goes to the next box, not to its question mark, whose words are read with the box and open by F1. */
    @Test
    void tabGoesFromBoxToBoxPastTheQuestionMarks() {
        boardGroups.save(new BoardGroup("tab_rows", "탭 줄 그룹", 0, true));
        page.navigate("/admin/boards");
        assertThat(page.locator(".admin-head .opt-ask")).not().hasAttribute("tabindex", "-1"); // A title has no box to go to.
        page.locator("#open-create").click();
        var board = page.locator("#board-dialog");
        var address = board.locator("input[name=code]");
        board.locator("input[name=name]").click(); // Once the window is open.
        for (var next : new String[]{"code", "description", "active"}) {
            page.keyboard().press("Tab");
            assertThat(board.locator("input[name=" + next + "]")).isFocused();
        }
        page.keyboard().press("Shift+Tab");
        page.keyboard().press("Shift+Tab");
        assertThat(address).isFocused();
        assertThat(address).hasAccessibleDescription(java.util.regex.Pattern.compile("만든 뒤에는 바꿀 수 없습니다"));
        var explained = board.locator(".opt-row:has([name=code]) .opt-more");
        assertThat(explained).isHidden();
        page.keyboard().press("F1");
        assertThat(explained).isVisible();
        assertThat(address).isFocused();
        page.keyboard().press("F1");
        assertThat(explained).isHidden();
        // Pressed, it stands over the window and nothing moves; the box is ready to be written in meanwhile.
        var next = board.locator("input[name=description]");
        var nextTop = next.boundingBox().y;
        var ask = board.locator(".opt-row:has([name=code]) .opt-ask");
        ask.click();
        assertThat(explained).isVisible();
        assertThat(address).isFocused();
        org.assertj.core.api.Assertions.assertThat(next.boundingBox().y).isEqualTo(nextTop);
        // Escape closes it only, not the window; going on to the next row does too.
        page.keyboard().press("Escape");
        assertThat(explained).isHidden();
        assertThat(board).isVisible();
        ask.click();
        page.keyboard().press("Tab");
        assertThat(explained).isHidden();
        // On a phone the box stands under its name: the words go above, so that it stays in sight.
        page.setViewportSize(390, 800);
        ask.click();
        page.waitForCondition(() -> explained.boundingBox().y + explained.boundingBox().height < ask.boundingBox().y);
        page.keyboard().press("Escape");
        page.setViewportSize(1280, 800);
        // A row of choices tells it of the whole group.
        board.locator("#board-setting-tabs [data-tab=write]").click();
        assertThat(board.locator("[role=radiogroup][aria-labelledby='contentEditor-name']")).hasAccessibleDescription(java.util.regex.Pattern.compile("^웹편집기에서"));
        board.locator("[data-close]").first().click();
    }

    private static void pickSkin(com.microsoft.playwright.Locator dialog, String id) {
        dialog.locator("#board-setting-tabs [data-tab=skin]").click();
        dialog.locator("label:has(input[name=skin][value=" + id + "])").click();
    }

    /** A skin tried and put back leaves the settings as they were, and the form shows what is saved. */
    @Test
    void aSkinChangesItsSettingsBackWhenItIsPutBack() {
        page.navigate("/admin/board-groups");
        page.locator("#open-create").click();
        page.locator("#group-dialog input[name=code]").fill("skinback_group");
        page.locator("#group-dialog input[name=name]").fill("스킨 그룹");
        saveAndClose("#group-submit", "게시판 그룹 '스킨 그룹'을(를) 등록했습니다.");

        page.navigate("/admin/boards");
        page.locator("#open-create").click();
        var board = page.locator("#board-dialog");
        board.locator("select[name=groupId]").selectOption(new SelectOption().setLabel("스킨 그룹"));
        board.locator("input[name=code]").fill("skinback_board");
        board.locator("input[name=name]").fill("스킨 게시판");
        board.locator("#board-setting-tabs [data-tab=view]").click();
        board.locator("input[name=useReport]").check();
        board.locator("#board-setting-tabs [data-tab=basic]").click();
        var changes = board.locator("#skin-changes");
        assertThat(changes).isHidden();
        pickSkin(board, "inquiry");
        assertThat(changes.locator("li")).hasText(new String[]{"비밀글: 안 씀 → 항상 비밀글",
                "보이는 글: 모든 글 → 본인 글만 (다른 회원의 글이 안 보임)", "신고: 켬 → 끔"});
        screenshot("admin-board-skin-change");
        // Another skin starts from what was there before the first.
        pickSkin(board, "jobs");
        assertThat(changes).isHidden();
        assertThat(board.locator("input[name=useReport]")).isChecked();
        pickSkin(board, "inquiry");
        pickSkin(board, "basic");
        assertThat(changes).isHidden();
        assertThat(board.locator("input[name=secretMode][value=OFF]")).isChecked();
        assertThat(board.locator("input[name=listScope][value=ALL]")).isChecked();
        saveAndClose("#board-submit", "게시판 '스킨 게시판'을(를) 만들었습니다.");
        var row = page.locator("tr.board-row:has-text('skinback_board')");
        assertThat(row.locator(".vote-settings")).containsText("신고");
        assertThat(row.locator(".secret-setting, .list-scope-setting")).hasCount(0);

        // Saved with the other skin, its settings are the board's own: they stay, and the form says so.
        row.locator(".edit-board").click();
        pickSkin(board, "inquiry");
        saveAndClose("#board-submit", "게시판 '스킨 게시판'을(를) 수정했습니다.");
        assertThat(row.locator(".secret-setting, .list-scope-setting")).hasCount(2);
        row.locator(".edit-board").click();
        assertThat(changes).isHidden();
        pickSkin(board, "basic");
        assertThat(changes).containsText("앞 스킨의 설정이 남아 있습니다");
        assertThat(changes.locator("li")).hasText(new String[]{"비밀글: 항상 비밀글", "보이는 글: 본인 글만 (다른 회원의 글이 안 보임)"});
        pickSkin(board, "inquiry");
        assertThat(changes).isHidden();
        board.locator("[data-close]").first().click();
    }

    /** Who looks after a board is typed by nickname; saving waits for the name, and one that is refused stops it. */
    @Test
    void aBoardIsGivenToMembersByNickname() {
        members().member("keeper-one", PASSWORD, "맡은하나");
        members().member("keeper-two", PASSWORD, "맡은둘");
        page.navigate("/admin/board-groups");
        page.locator("#open-create").click();
        page.locator("#group-dialog input[name=code]").fill("keeper_group");
        page.locator("#group-dialog input[name=name]").fill("맡길 그룹");
        saveAndClose("#group-submit", "게시판 그룹 '맡길 그룹'을(를) 등록했습니다.");
        page.locator(".board-group-row:has-text('keeper_group') .edit-acl").click();
        var acl = page.locator("#acl-dialog");
        var typed = acl.locator("#acl-keeper");
        var names = acl.locator("#acl-keeper-box > .name-chip span");
        assertThat(acl.locator("#acl-keepers-title")).hasText("이 그룹을 맡은 사람");
        typed.fill("맡은하나");
        typed.press("Enter");
        assertThat(names).hasText(new String[]{"맡은하나"});
        saveAndLeave("#acl-save", "'맡길 그룹' 권한을 저장했습니다.");

        page.navigate("/admin/boards");
        page.locator("#open-create").click();
        page.locator("#board-dialog select[name=groupId]").selectOption(new SelectOption().setLabel("맡길 그룹"));
        page.locator("#board-dialog input[name=code]").fill("keeper_board");
        page.locator("#board-dialog input[name=name]").fill("맡길 게시판");
        saveAndClose("#board-submit", "게시판 '맡길 게시판'을(를) 만들었습니다.");
        var row = page.locator("tr.board-row:has-text('keeper_board')");
        row.locator(".edit-acl").click();
        assertThat(names).hasText(new String[]{"맡은하나"});
        assertThat(acl.locator("#acl-parent-keepers")).hasText("맡은하나 님은 '맡길 그룹' 그룹을 맡아 이 게시판도 함께 맡습니다.");
        // Nothing changed: the board keeps following its group.
        page.locator("#acl-save").click();
        assertThat(acl.locator("#acl-status")).containsText("바꾼 것이 없어");
        acl.locator("[data-close]").click();
        assertThat(row.locator(".acl-state")).hasText("그룹과 같음");

        row.locator(".edit-acl").click();
        acl.locator("[aria-label='맡은하나 빼기']").click();
        assertThat(acl.locator("#acl-parent-keepers")).containsText("'맡길 그룹' 그룹을 맡은 맡은하나 님은 이 게시판을 맡지 않습니다.");
        expectStatus(400);
        typed.fill("없는사람");
        page.locator("#acl-save").click();
        assertThat(acl.locator(".name-box-status")).hasText("없는사람: 회원을 찾을 수 없습니다.");
        assertThat(typed).hasValue("없는사람");
        assertThat(acl).isVisible();
        screenshot("admin-acl-keeper-refused");
        // Nobody left at all is not saved: an empty table would mean following the group again.
        typed.fill("");
        var levels = acl.locator("select.acl-level");
        for (int i = 0; i < levels.count(); i++) {
            levels.nth(i).selectOption("");
        }
        page.locator("#acl-save").click();
        assertThat(acl.locator("#acl-errors")).containsText("맡은 사람이 없어 아무도 쓸 수 없게 됩니다.");
        // Typed and saved at once, without 추가.
        typed.fill("맡은둘");
        saveAndLeave("#acl-save", "'맡길 게시판' 권한을 저장했습니다.");
        row.locator(".edit-acl").click();
        assertThat(names).hasText(new String[]{"맡은둘"});
        assertThat(acl.locator("#acl-status")).containsText("이 게시판만 따로 정한 권한입니다.");
        screenshot("admin-acl-keepers");
        acl.locator("[data-close]").click();
    }

    @Test
    void aNewBoardTakesAnotherBoardsSettingsWithItsPermissionsAndPoints() {
        page.navigate("/admin/boards");
        page.locator("#open-create").click();
        var board = page.locator("#board-dialog");
        board.locator("input[name=code]").fill("copy_source");
        board.locator("input[name=name]").fill("복사 원본");
        board.locator("#board-setting-tabs [data-tab=comments]").click();
        board.locator("input[name=deletedCommentDisplay][value=HIDE]").check();
        saveAndClose("#board-submit", "게시판 '복사 원본'을(를) 만들었습니다.");
        var source = page.locator("tr.board-row:has-text('copy_source')");
        source.locator(".edit-points").click();
        var points = page.locator("#points-dialog");
        points.locator("input[name=enabled]").check();
        points.locator("input[name=write]").fill("7");
        saveAndLeave("#points-submit", "'복사 원본' 포인트를 저장했습니다.");
        source.locator(".edit-acl").click();
        var acl = page.locator("#acl-dialog");
        acl.locator("select.acl-level[data-permission=READ]").selectOption("2");
        saveAndLeave("#acl-save", "'복사 원본' 권한을 저장했습니다.");

        // 다른 게시판 설정 복사 opens a popup; 적용 fills the form and names what changed. Nothing is saved yet.
        page.locator("#open-create").click();
        var copy = page.locator("#copy-dialog");
        board.locator("#open-copy").click();
        copy.locator("#copy-apply").click();
        assertThat(page.locator(".field-tip")).containsText("가져올 게시판을 고르세요.");
        copy.locator("#copy-from").selectOption(new SelectOption().setLabel("복사 원본 (copy_source)"));
        copy.locator("#copy-apply").click();
        assertThat(copy).isHidden();
        assertThat(board.locator("input[name=deletedCommentDisplay][value=HIDE]")).isChecked();
        assertThat(board.locator("#copy-summary")).containsText("지운 댓글");
        // Only the checked groups (the names on the line of groups) are copied.
        board.locator("#open-copy").click();
        copy.locator("#copy-from").selectOption(new SelectOption().setLabel("복사 원본 (copy_source)"));
        copy.locator("input[name=copyGroup][value=comments]").uncheck();
        copy.locator("#copy-apply").click();
        assertThat(board.locator("input[name=deletedCommentDisplay][value=SHOW_TEXT]")).isChecked();
        assertThat(board.locator("#copy-summary")).containsText("바뀐 설정이 없습니다.");
        board.locator("#open-copy").click();
        copy.locator("#copy-from").selectOption(new SelectOption().setLabel("복사 원본 (copy_source)"));
        copy.locator("input[name=copyAcl]").check();
        copy.locator("input[name=copyPoints]").check();
        copy.locator("#copy-apply").click();

        assertThat(board.locator("input[name=deletedCommentDisplay][value=HIDE]")).isChecked();
        assertThat(board.locator("#copy-summary")).containsText("저장할 때 함께 복사: 권한, 포인트");
        assertThat(board.locator("input[name=code]")).hasValue("");
        // A new board has no 권한·포인트 dialogs of its own yet.
        assertThat(board.locator(".board-extra[data-open=edit-points]")).isDisabled();
        board.locator("input[name=code]").fill("copy_target");
        board.locator("input[name=name]").fill("복사 대상");
        screenshot("admin-board-copy");
        saveAndClose("#board-submit", "게시판 '복사 대상'을(를) 만들었습니다.");

        var target = page.locator("tr.board-row:has-text('copy_target')");
        assertThat(target.locator(".comment-display")).hasText("숨김");
        assertThat(target.locator(".acl-state")).hasText("따로 정함");
        target.locator(".edit-acl").click();
        assertThat(acl.locator("select.acl-level[data-permission=READ]")).hasValue("2");
        acl.locator("[data-close]").click();
        target.locator(".edit-points").click();
        assertThat(points.locator("input[name=write]")).hasValue("7");
        points.locator("[data-close]").click();
        // The board's own edit form offers the others, not itself.
        target.locator(".edit-board").click();
        assertThat(board.locator("#copy-summary")).isHidden();
        board.locator("#open-copy").click();
        assertThat(copy.locator("#copy-from option")).not().containsText(new String[]{"복사 대상 (copy_target)"});
        copy.locator("[data-close]").click();
        // The buttons under the groups open the board's own dialogs.
        board.locator(".board-extra[data-open=edit-points]").click();
        assertThat(board).isHidden();
        assertThat(points.locator("input[name=write]")).hasValue("7");
        points.locator("[data-close]").click();
    }

    @Test
    void choosingABoardSkinFillsTheSettingsItSuggests() {
        page.navigate("/admin/boards");
        page.locator(".edit-board").first().click();
        var dialog = page.locator("#board-dialog");
        assertThat(dialog).isVisible();
        dialog.locator("#board-setting-tabs [data-tab=skin]").click();
        assertThat(dialog.locator(".board-setting-group[data-group=skin] .board-extra[data-open=edit-skin-options]")).isVisible();
        assertThat(dialog.locator("input[name=skin] + span")).hasText(new String[]{"기본", "갤러리", "1:1 문의", "한줄", "Q&A", "상담 문의", "중고장터", "구인"});
        pickSkin(dialog, "inquiry");
        assertThat(dialog.locator(".skin-about").first()).hasText("1:1 문의: 쓴 회원과 관리자만 보는 문의");
        dialog.locator("label:has(input[name=latestSkin][value=gallery])").click();
        assertThat(dialog.locator("[name=latestSkin]:checked")).hasValue("gallery");
        assertThat(dialog.locator(".skin-about").last()).hasText("갤러리: 최근 글 네 개를 사진과 함께");
        assertThat(dialog.locator("[name=secretMode]:checked")).hasValue("ALWAYS");
        assertThat(dialog.locator("[name=listScope]:checked")).hasValue("OWN");
        assertThat(dialog.locator("[name=useRecommend]")).not().isChecked();
        assertThat(dialog.locator("[name=useScrap]")).not().isChecked();
        screenshot("admin-board-skin");
        dialog.locator("button[data-close]").first().click();
        agree();
        assertThat(dialog).isHidden();
    }

    /**
     * A board's popular post criteria are set in its dialog (one is needed); saving them registers a post already over
     * them, which 인기글 removes (blocks) and puts back.
     */
    @Test
    void popularPostsAreChosenOnTheBoardAndRemovedAndPutBackOnTheirScreen() {
        var now = java.sql.Timestamp.from(java.time.Instant.now());
        boardGroups.save(new BoardGroup("popular_group", "인기 브라우저 그룹", 0, true));
        page.navigate("/admin/boards");
        page.locator("#open-create").click();
        var board = page.locator("#board-dialog");
        board.locator("select[name=groupId]").selectOption(new SelectOption().setLabel("인기 브라우저 그룹"));
        board.locator("input[name=code]").fill("popular_browser");
        board.locator("input[name=name]").fill("인기 브라우저");
        saveAndClose("#board-submit", "게시판 '인기 브라우저'을(를) 만들었습니다.");
        var boardId = jdbcTemplate.queryForObject("SELECT id FROM boards WHERE code = 'popular_browser'", Long.class);
        jdbcTemplate.update("INSERT INTO articles (board_id, thread_no, reply_path, is_notice, is_secret, title, content, "
                + "content_format, view_count, recommend_count, disrecommend_count, created_at, updated_at) "
                + "VALUES (?, 1, '', false, false, '브라우저 인기글', '본문', 'TEXT', 150, 0, 0, ?, ?)", boardId, now, now);

        page.locator("tr.board-row:has-text('popular_browser') .edit-board").click();
        board.locator("#board-setting-tabs [data-tab=list]").click();
        board.locator("input[name=popularEnabled]").check();
        page.locator("#board-submit").click();
        assertThat(page.locator(".field-tip")).containsText("인기글 추천 수나 조회 수를 하나 이상 입력하세요.");
        board.locator("input[name=popularMinViews]").fill("100");
        saveAndClose("#board-submit", "게시판 '인기 브라우저'을(를) 수정했습니다.");
        assertThat(page.locator("tr.board-row:has-text('popular_browser') .popular-setting")).hasText("인기글 · 조회 100");

        openFromMenu("popular-articles");
        page.waitForURL("**/admin/popular-articles");
        var row = page.locator("tr.popular-row:has-text('브라우저 인기글')");
        assertThat(row.locator(".popular-reason")).hasText("조회");
        expectNoSidewaysScroll("admin-popular-articles");
        row.locator(".block-popular").click();
        page.locator("#block-confirm").click();
        expectNotice("'브라우저 인기글' 글을 인기글에서 뺐습니다.");
        assertThat(row.locator(".popular-state")).hasText("차단");

        row.locator(".unblock-popular").click();
        page.locator("#unblock-confirm").click();
        expectNotice("'브라우저 인기글' 글을 인기글로 돌려놓았습니다.");
        assertThat(row.locator(".popular-state")).hasText("인기글");
    }

    @Test
    void reportReasonsAreSavedAndShownAsStored() {
        try {
            page.navigate("/admin/dashboard");
            openFromMenu("reports");
            page.waitForURL("**/admin/reports");
            // The reports come before the settings of what members pick from.
            assertThat(page.locator("main section[aria-labelledby='list-title'] ~ .opt-page #reasons-form")).hasCount(1);
            assertThat(page.locator("#reasons")).hasValue(java.util.regex.Pattern.compile("스팸·광고"));
            page.locator("#reasons").fill("가".repeat(51));
            page.locator("#settings-submit").click();
            assertThat(page.locator(".field-tip")).containsText("50자 이하");

            page.locator("#reasons").fill(" 광고 \n광고\n기타\n허위 사실");
            page.locator("#settings-submit").click();
            expectNotice("신고 항목을 저장했습니다.");
            assertThat(page.locator("#reasons")).hasValue("광고\n허위 사실");
            assertThat(page.locator("#reason-count")).hasText("2");
            assertThat(page.locator("#reports")).containsText("신고 내역이 없습니다.");
            screenshot("admin-reports");
            expectNoSidewaysScroll("admin-reports");
        } finally {
            var reasons = settingRepository.findById(ReportReasons.KEY).orElseThrow();
            reasons.setSettingValue(String.join("\n", "스팸·광고", "욕설·비방", "음란·선정적인 내용", "개인정보 노출", "불법 정보", "도배"));
            settingRepository.save(reasons);
            settingCache.onSaved(new SiteSettingChangedEvent(ReportReasons.KEY));
        }
    }

    @Test
    void theFileSizeNoteOpensTheSiteSettingInANewTabAndKeepsTheOpenDialog() {
        boardGroups.save(new com.javaboard.domain.board.BoardGroup("limit_note_group", "한도 그룹", 0, true));
        page.navigate("/admin/boards");
        page.locator("#open-create").click();
        var board = page.locator("#board-dialog");
        board.locator("input[name=code]").fill("limit_note");
        board.locator("#board-setting-tabs [data-tab=files]").click();
        board.locator("[aria-label='파일 하나에 설명']").click();
        var link = board.locator(".board-setting-group[data-group=files] .site-file-limit");
        assertThat(board.locator(".board-setting-group[data-group=files]")).containsText("의 한도 20MB까지만 받습니다.");
        assertThat(link).isVisible();
        screenshot("admin-board-file-limit");
        assertThat(link).isVisible();
        var settings = page.waitForPopup(link::click);
        assertThat(settings.locator("[name='attachment.max_file_mb']")).isFocused();
        settings.close();
        assertThat(board.locator("input[name=code]")).hasValue("limit_note");
    }

    @Test
    void aFileSizeOverTheSitesLimitSaysWhereTheLimitIsChanged() {
        boardGroups.save(new com.javaboard.domain.board.BoardGroup("over_limit_group", "한도 넘김 그룹", 0, true));
        page.navigate("/admin/boards");
        page.locator("#open-create").click();
        var board = page.locator("#board-dialog");
        board.locator("input[name=code]").fill("over_limit");
        board.locator("input[name=name]").fill("한도 넘김");
        board.locator("#board-setting-tabs [data-tab=files]").click();
        var size = board.locator("input[name=attachmentMaxMb]");
        var warning = board.locator(".opt-row:has(input[name=attachmentMaxMb]) [data-over-limit]");
        size.fill("20");
        assertThat(warning).isHidden();
        size.fill("50");
        assertThat(warning).containsText("20MB까지만 올라갑니다.");
        page.locator("#board-submit").click();
        assertThat(page.locator(".field-tip")).containsText("1~20MB여야 합니다. 더 크게 하려면");
        screenshot("admin-board-over-file-limit");
        page.setViewportSize(390, 844);
        screenshot("admin-board-over-file-limit-phone");
        var settings = page.waitForPopup(() -> warning.locator("a").click());
        assertThat(settings.locator("[name='attachment.max_file_mb']")).isFocused();
        settings.close();
        try {
            siteSettings().set("attachment.max_file_mb", 60);
            page.evaluate("() => document.dispatchEvent(new Event('visibilitychange'))");
            assertThat(warning).isHidden();
            size.fill("61");
            assertThat(warning).containsText("60MB까지만 올라갑니다.");
        } finally {
            siteSettings().set("attachment.max_file_mb", 20);
        }
    }

    @Test
    void theReportsScreenOpensTheBoardsAndTheMessageSettingThatTakeReports() {
        boardGroups.save(new com.javaboard.domain.board.BoardGroup("report_place_group", "신고 그룹", 0, true));
        page.navigate("/admin/boards");
        page.locator("#open-create").click();
        var board = page.locator("#board-dialog");
        board.locator("input[name=code]").fill("report_place");
        board.locator("input[name=name]").fill("신고 받는 게시판");
        board.locator("#board-setting-tabs [data-tab=view]").click();
        board.locator("input[name=useReport]").check();
        saveAndClose("#board-submit", "게시판 '신고 받는 게시판'을(를) 만들었습니다.");

        page.navigate("/admin/reports");
        screenshot("admin-reports-places");
        followNewTab(page.locator(".report-place:has-text('신고 받는 게시판')"));
        assertThat(page.locator("#board-title")).hasText("게시판 수정");
        assertThat(board.locator("input[name=code]")).hasValue("report_place");
        assertThat(board.locator("input[name=useReport]")).isVisible();
        board.locator("input[name=useReport]").uncheck();
        saveAndClose("#board-submit", "게시판 '신고 받는 게시판'을(를) 수정했습니다.");
        // The page came back without the dialog.
        assertThat(board).isHidden();

        page.navigate("/admin/reports");
        assertThat(page.locator("#report-places")).not().containsText("신고 받는 게시판");
        followNewTab(page.locator(".report-place:has-text('받은 쪽지 신고')"));
        assertThat(page.locator("[name='report.messages']")).isFocused();
        assertThat(page.locator("section.setting-group:visible")).hasAttribute("data-group-name", "신고·차단");
        page.reload();
        assertThat(page.locator("section.setting-group:visible")).hasAttribute("data-group-name", "신고·차단");
        assertThat(page.locator("[name='report.messages']")).not().isFocused();
    }

    @Test
    void aReportStatusIsSavedForEveryReportOfItsPost() {
        jdbcTemplate.update("INSERT INTO board_reports (board_id, article_id, target_type, target_id, target_summary, reason, "
                + "created_at, status) VALUES (987001, 987002, 'ARTICLE', 987002, '브라우저 신고 글', '도배', ?, 'OPEN'), "
                + "(987001, 987002, 'ARTICLE', 987002, '브라우저 신고 글', '스팸·광고', ?, 'OPEN')",
                java.sql.Timestamp.from(java.time.Instant.now()), java.sql.Timestamp.from(java.time.Instant.now()));
        try {
            page.navigate("/admin/reports");
            var row = page.locator("tbody.report-row:has-text('브라우저 신고 글')");
            assertThat(row).hasCount(1);
            assertThat(row.locator(".report-count")).hasText("신고 2건");
            assertThat(row.locator(".report-false-toggle")).hasCount(2);
            assertThat(page.locator(".report-status-tab[data-status=OPEN]")).hasAttribute("aria-current", "page");
            row.locator(".report-status-button[data-status=NO_ACTION]").click();
            expectNotice("조치 불필요로 바꿨습니다.");
            assertThat(page.locator("#reports")).not().containsText("브라우저 신고 글");

            page.locator(".report-status-tab[data-status=NO_ACTION]").click();
            var handled = page.locator("tbody.report-row:has-text('브라우저 신고 글')");
            assertThat(handled).hasCount(1);
            assertThat(handled.locator(".report-status")).hasText("조치 불필요");
            assertThat(handled.locator(".report-handled")).containsText(" · ");
            screenshot("admin-reports-handled");
            expectNoSidewaysScroll("admin-reports-handled");
        } finally {
            jdbcTemplate.update("DELETE FROM board_reports WHERE board_id = 987001");
        }
    }

    /** The MCP screen: writing needs reading, so closing a board to reading takes its writing with it. */
    @Test
    void aBoardOpensToAiAppsForWritingOnlyWhileTheyMayReadIt() {
        boardForVisitors("bmcp_board", "에이아이 쓰기");
        page.navigate("/admin/mcp#tab-boards");
        var row = page.locator("tr.mcp-board", new Page.LocatorOptions().setHasText("에이아이 쓰기"));
        var read = row.locator("input[name=open]");
        var write = row.locator("input[name=writable]");
        assertThat(read).isChecked();
        assertThat(write).not().isChecked();
        write.check();
        page.locator("#settings-submit").click();
        expectNotice("AI를 허용할 게시판을 저장했습니다.");
        page.reload();
        assertThat(write).isChecked();
        read.uncheck();
        assertThat(write).isDisabled();
        page.locator("#settings-submit").click();
        expectNotice("AI를 허용할 게시판을 저장했습니다.");
        page.reload();
        assertThat(write).isDisabled();
        assertThat(write).not().isChecked();
    }

    /** AI로 쓴 글·댓글: found by app, and the ones picked are deleted after a question that counts the comments along. */
    @Test
    void whatAnAiAppWroteIsPickedAndDeletedTogether() {
        boardForVisitors("bmcpw_board", "에이아이 글 찾기");
        var now = java.sql.Timestamp.from(java.time.Instant.now());
        jdbcTemplate.update("INSERT INTO mcp_clients (client_id, client_name, redirect_uris, ip_address, has_written, created_at, updated_at) "
                + "VALUES ('bmcpw-app', '브라우저 에이아이', 'https://ai.example.com/back', '127.0.0.1', true, ?, ?)", now, now);
        for (int number = 1; number <= 105; number++) {
            jdbcTemplate.update("INSERT INTO articles (board_id, thread_no, reply_path, is_notice, is_secret, title, content, "
                    + "content_format, view_count, recommend_count, disrecommend_count, created_at, updated_at, mcp_client_id) "
                    + "SELECT b.id, ?, '', false, false, ?, '본문', 'TEXT', 0, 0, 0, ?, ?, c.id FROM boards b, mcp_clients c "
                    + "WHERE b.code = 'bmcpw_board' AND c.client_id = 'bmcpw-app'", number, "에이아이가 쓴 글 " + number, now, now);
        }
        page.navigate("/admin/mcp");
        page.locator("#mcp-written").click();
        page.locator("select[name=app]").selectOption(new SelectOption().setLabel("브라우저 에이아이 (ai.example.com)"));
        page.locator("select[name=board]").selectOption(new SelectOption().setLabel("에이아이 글 찾기"));
        page.locator("#content form button[type=submit]").click();
        var rows = page.locator("tr.written-row");
        assertThat(rows).hasCount(100);
        assertThat(page.locator("#written-delete")).isDisabled();
        page.locator("#written-all").check();
        assertThat(page.locator("#written-picked")).hasText("100개 고름");
        page.locator("#written-all").uncheck();
        rows.nth(0).locator("input[name=picked]").check();
        rows.nth(2).locator("input[name=picked]").check();
        screenshot("admin-mcp-written");
        expectNoSidewaysScroll("admin-mcp-written");
        page.locator("#written-delete").click();
        assertThat(page.locator("#written-title")).hasText("고른 글 2개를 지울까요?");
        page.locator("#written-confirm").click();
        expectNotice("글 2개를 지웠습니다.");
        assertThat(page.locator("#written-total")).hasText("103");
        assertThat(rows.first()).containsText("에이아이가 쓴 글 104");

        page.locator("#written-found").click();
        assertThat(page.locator("#found-title")).hasText("찾은 글 103개를 모두 지울까요?");
        assertThat(page.locator("#found-confirm")).isDisabled();
        page.locator("#found-typed").fill("10");
        assertThat(page.locator("#found-confirm")).isDisabled();
        page.locator("#found-typed").fill("103");
        screenshot("admin-mcp-written-all");
        page.locator("#found-confirm").click();
        expectNotice("글 103개를 지웠습니다.");
        assertThat(rows).hasCount(0);
        assertThat(page.locator("#written-found")).hasCount(0);
    }
}
