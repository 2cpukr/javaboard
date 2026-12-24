package com.javaboard.browser;

import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.javaboard.service.wordfilter.WordFilter;
import com.javaboard.service.report.ReportReasons;
import com.javaboard.service.wordfilter.WordFilterList;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.domain.member.UserGroup;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.repository.member.UserGroupRepository;
import com.javaboard.repository.settings.SiteSettingGroupRepository;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.support.BrowserTest;
import com.javaboard.support.BrowserTestSupport;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.FilePayload;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import com.microsoft.playwright.options.SelectOption;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import com.javaboard.domain.board.BoardGroup;
import com.javaboard.repository.board.BoardGroupRepository;



import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Drives the admin screens in headless Chromium against the test server, so the page scripts (dialogs, fetch calls
 * with the CSRF header, error lists, the shared notice) are exercised the way an administrator uses them.
 * Opt-in, like every {@link BrowserTestSupport} test.
 */
@BrowserTest
class AdminScreensBrowserTest extends BrowserTestSupport {

    private static final String PASSWORD = "Br0wser!pass";
    private static final String SUPER_ADMIN = "browser-super";
    private static final byte[] ONE_PIXEL_PNG = java.util.Base64.getDecoder().decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==");

    @Autowired
    private BoardGroupRepository boardGroups;

    @Autowired
    private SettingCache settingCache;


    @Autowired
    private ReportReasons reportReasons;

    @Autowired
    private WordFilter wordFilter;

    @Autowired
    private com.javaboard.repository.maillog.MailRequestRepository mailRequests;

    @Autowired
    private org.springframework.transaction.support.TransactionTemplate transactions;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private com.javaboard.repository.member.UserOAuthAccountRepository oauthLinks;

    @Autowired
    private AdminUserRepository adminUserRepository;

    @Autowired
    private UserGroupRepository groupRepository;

    @Autowired
    private SiteSettingRepository settingRepository;

    @Autowired
    private SiteSettingGroupRepository settingGroupRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private com.javaboard.repository.security.AclPolicyRepository aclPolicies;

    @Autowired
    private com.javaboard.security.otp.TotpCodes totp;

    @Autowired
    private org.springframework.jdbc.core.JdbcTemplate jdbc;

    @Autowired
    private org.springframework.context.ApplicationEventPublisher events;

    @BeforeAll
    void seedAccounts() {
        if (userRepository.findByUsername(SUPER_ADMIN).isEmpty()) {
            adminUserRepository.save(new AdminUser(
                    userRepository.save(new User(SUPER_ADMIN, passwordEncoder.encode(PASSWORD))), AdminRole.SUPER_ADMIN));
        }
        if (groupCodes().noneMatch("BROWSER_BASE"::equals)) {
            groupRepository.save(new UserGroup("BROWSER_BASE", "브라우저기본", null));
        }
    }

    @BeforeEach
    void signIn() {
        openPage(new Browser.NewContextOptions());
        page.navigate("/admin/login");
        assertThat(page.locator(".social-login")).hasCount(0);
        page.locator("#username").fill(SUPER_ADMIN);
        page.locator("#password").fill(PASSWORD);
        page.locator("button[type=submit]").click();
        page.waitForURL("**/admin/dashboard");
    }

    @Test
    void theAdminLoginPageFitsPhonesAndLogoutReturnsToIt() {
        page.locator("form.logout button[type=submit]").click();
        page.waitForURL("**/admin/login?logout");
        assertThat(page.locator(".login-notice")).hasText("로그아웃되었습니다.");
        page.setViewportSize(360, 740);
        assertThat(page.locator("main h1")).hasText("관리자 로그인");
        assertThat(page.locator("a[href*='/register'], a[href*='/oauth2/']")).hasCount(0);
        expectNoSidewaysScroll(page.url());
        screenshot("admin-login-mobile");
    }

    @Test
    void theMenuScrollsInsideTheSidebarAndShowsTheCurrentPage() {
        page.setViewportSize(1280, 560);
        page.navigate("/admin/security-logs");
        var sidebar = page.locator("aside.sidebar");
        assertThat(sidebar.evaluate("box => getComputedStyle(box).overflowY")).isEqualTo("auto");
        assertThat((Boolean) sidebar.evaluate("box => box.scrollHeight > box.clientHeight")).isTrue();
        // The last item, the current page, lies inside the dark sidebar, not over the page below it.
        assertThat((Boolean) page.locator("aside.sidebar a.active").evaluate("""
                item => { const a = item.getBoundingClientRect(), s = item.closest('aside').getBoundingClientRect();
                          return a.top >= s.top && a.bottom <= s.bottom; }""")).isTrue();
        assertThat((Number) page.evaluate("window.scrollY")).isEqualTo(0);
        screenshot("admin-menu-short-window");
    }

    @Test
    void onAPhoneTheMenuOpensFromTheHeaderWithItsGroups() {
        page.setViewportSize(390, 800);
        page.navigate("/admin/members");
        var toggle = page.locator("#admin-menu-toggle");
        var menu = page.locator("#admin-menu");
        assertThat(menu).isHidden();
        expectNoSidewaysScroll("admin-phone-menu-closed");

        toggle.click();
        assertThat(toggle).hasAttribute("aria-expanded", "true");
        assertThat(menu.locator("a.active")).isInViewport();
        assertThat(menu.locator(".nav-group").first()).isVisible();
        assertThat((Boolean) menu.evaluate("box => box.scrollWidth <= box.clientWidth")).isTrue();
        expectNoSidewaysScroll("admin-phone-menu-open");
        screenshot("admin-phone-menu-open");

        page.keyboard().press("Escape");
        assertThat(menu).isHidden();
        assertThat(toggle).isFocused();

        // Closed on a phone, then the window gets wide: the menu shows and the button goes away.
        page.setViewportSize(1280, 800);
        assertThat(menu).isVisible();
        assertThat(toggle).isHidden();
    }

    @Test
    void theButtonsOfTheMemberAndBoardListsAreInSightOnALaptop() {
        if (userRepository.findByUsername("ui_cut_member").isEmpty()) {
            userRepository.save(new User("ui_cut_member", passwordEncoder.encode(PASSWORD)));
        }
        if (boardRepository.findByCode("ui_cut_board").isEmpty()) {
            var group = boardGroups.save(new BoardGroup("ui_cut", "버튼 그룹", 0, true));
            boardRepository.save(new com.javaboard.domain.board.Board(group, "ui_cut_board",
                    new com.javaboard.domain.board.BoardSettings("버튼 게시판", null, 15,
                            com.javaboard.domain.board.DeletedCommentDisplay.SHOW_TEXT, 0, true)));
        }
        page.setViewportSize(1280, 800);
        for (var list : new String[]{"members", "boards"}) {
            page.navigate("/admin/" + list);
            assertThat((Boolean) page.locator("td.admin-table-actions").first().evaluate("""
                    cell => { const box = cell.closest('[role=region]').getBoundingClientRect();
                              return [...cell.querySelectorAll('a, button')].every(button =>
                                  button.getBoundingClientRect().left >= box.left && button.getBoundingClientRect().right <= box.right); }"""))
                    .as(list + ": every button in sight").isTrue();
            screenshot("admin-" + list + "-buttons");
        }
    }

    @Test
    void aNarrowWindowScrollsSidewaysInsteadOfSqueezingTheContent() {
        page.setViewportSize(1000, 700);
        page.navigate("/admin/security-logs");
        assertThat(((Number) page.evaluate("document.querySelector('#content > div').getBoundingClientRect().width")).doubleValue())
                .isGreaterThanOrEqualTo(960);
        assertThat((Boolean) page.evaluate("document.documentElement.scrollWidth > document.documentElement.clientWidth")).isTrue();
        // The header stays as wide as the page, so scrolling right shows no gap beside it.
        assertThat(((Number) page.evaluate("document.querySelector('header').getBoundingClientRect().width")).intValue())
                .isEqualTo(((Number) page.evaluate("document.documentElement.scrollWidth")).intValue());
        // Phones keep the stacked layout without a minimum width.
        page.setViewportSize(360, 740);
        assertThat(page.locator("body")).hasCSS("min-width", "0px");
    }

    @Test
    void moreOnAnAuditRowShowsItsUserAgent() {
        page.navigate("/admin/security-logs");
        var more = page.locator(".audit-more").first();
        var lines = page.locator(".audit-more-row").first().locator(".audit-more-lines");
        var columnWidths = "() => [...document.querySelectorAll('#audit-log-table thead th')].map(th => th.getBoundingClientRect().width)";
        var widthsBefore = page.evaluate(columnWidths);
        var rowHeight = ((Number) page.locator(".audit-row").first().evaluate("row => row.getBoundingClientRect().height")).doubleValue();
        assertThat(lines).isHidden();
        more.locator("summary").click();
        assertThat(lines.locator("dt").first()).hasText("User-Agent");
        assertThat(lines.locator("dd").first()).not().hasText("불러오는 중...");
        // The details take the row below, across 작업 구분 to 실행 일시; the log's own row keeps its height.
        assertThat(page.locator(".audit-more-row").first().locator("td").nth(1).getAttribute("colspan")).isEqualTo("4");
        assertThat(((Number) page.locator(".audit-row").first().evaluate("row => row.getBoundingClientRect().height")).doubleValue())
                .isCloseTo(rowHeight, org.assertj.core.data.Offset.offset(2.0));
        assertThat(more.locator("summary")).hasText("접기");
        assertThat(page.evaluate(columnWidths)).as("opening keeps every column's width").isEqualTo(widthsBefore);
        screenshot("admin-security-log-more");
        more.locator("summary").click();
        assertThat(lines).isHidden();
    }

    @Test
    void personalInfoOnASecurityLogRowShowsItsMemberAndAddress() {
        page.navigate("/admin/security-logs");
        var id = page.locator(".audit-row:has([data-personal=username]) td").first().innerText();
        var row = page.locator(".audit-row:has(td:first-child:text-is('" + id + "'))");
        var address = row.locator("[data-personal=ip]");
        assertThat(address).containsText("*");
        row.locator(".reveal-personal").click();
        assertThat(address).not().containsText("*");
        assertThat(row.locator("[data-personal=username]")).not().containsText("*");
        assertThat(row.locator(".reveal-personal")).hasCount(0);
        screenshot("admin-security-log-personal");
    }

    @Test
    void memberGroupsAreCreatedEditedAndDeletedThroughTheirDialogs() {
        page.navigate("/admin/member-groups");

        page.locator("#open-create").click();
        var create = page.locator("#group-dialog");
        assertThat(create.locator("#group-title")).hasText("신규 그룹 등록");
        assertThat(create.locator("input[name=active]")).isHidden();
        assertThat(create).isVisible();
        // Required fields carry the red * (code, name), the optional description does not.
        assertThat(create.locator(".required-mark")).hasCount(2);
        screenshot("admin-group-create");
        create.locator("input[name=code]").fill("x");
        create.locator("input[name=name]").fill("잘못된코드");
        page.locator("#group-submit").click();
        // The server's field errors are listed in the dialog, which stays open.
        assertThat(page.locator("#group-errors")).isVisible();
        assertThat(page.locator("#group-errors")).containsText("코드:");

        create.locator("input[name=code]").fill("BROWSER_VIP");
        create.locator("input[name=name]").fill("브라우저VIP");
        page.locator("#group-submit").click();
        expectNotice("회원그룹 '브라우저VIP'을(를) 등록했습니다.");
        var row = groupRow("BROWSER_VIP");
        assertThat(row).containsText("브라우저VIP");

        // ▲ moves the new (last) group one place up; the list comes back in the new order.
        var codes = page.locator(".group-row .group-code");
        int last = codes.count() - 1;
        assertThat(codes.nth(last)).hasText("BROWSER_VIP");
        assertThat(row.locator(".move-item[data-direction=DOWN]")).isDisabled();
        screenshot("admin-group-order-before");
        row.locator(".move-item[data-direction=UP]").click();
        assertThat(codes.nth(last - 1)).hasText("BROWSER_VIP");
        screenshot("admin-group-order-after");

        row.locator(".edit-group").click();
        var edit = page.locator("#group-dialog");
        assertThat(edit.locator("#group-title")).hasText("회원그룹 수정");
        assertThat(edit.locator("input[name=code]")).hasAttribute("readonly", "");
        assertThat(edit.locator("input[name=code]")).hasValue("BROWSER_VIP");
        edit.locator("input[name=name]").fill("브라우저VIP2");
        edit.locator("input[name=active]").uncheck();
        page.locator("#group-submit").click();
        expectNotice("회원그룹 '브라우저VIP2'을(를) 수정했습니다.");
        assertThat(groupRow("BROWSER_VIP")).containsText("비활성");

        groupRow("BROWSER_VIP").locator(".delete-group").click();
        assertThat(page.locator("#delete-name")).hasText("브라우저VIP2");
        page.locator("#delete-confirm").click();
        expectNotice("회원그룹 '브라우저VIP2'을(를) 삭제했습니다.");
        assertThat(page.locator("tr.group-row:has(.group-code:text-is('BROWSER_VIP'))")).hasCount(0);
        assertThat(groupCodes()).doesNotContain("BROWSER_VIP");
    }

    @Test
    void boardGroupsAndBoardsAreSetUpWithTheirPermissionTables() {
        page.navigate("/admin/board-groups");
        page.locator("#open-create").click();
        var group = page.locator("#group-dialog");
        assertThat(group.locator(".required-mark")).hasCount(2);
        group.locator("input[name=code]").fill("browser_group");
        group.locator("input[name=name]").fill("브라우저 그룹");
        page.locator("#group-submit").click();
        expectNotice("게시판 그룹 '브라우저 그룹'을(를) 등록했습니다.");

        // A new group starts with everyone reading and members writing, replying and commenting.
        page.locator(".board-group-row:has-text('browser_group') .edit-acl").click();
        var acl = page.locator("#acl-dialog");
        assertThat(acl.locator("#acl-title")).hasText("브라우저 그룹 권한");
        assertThat(acl.locator("select.acl-level[data-permission=LIST]")).hasValue("1");
        assertThat(acl.locator("select.acl-level[data-permission=READ]")).hasValue("1");
        assertThat(acl.locator("select.acl-level[data-permission=WRITE]")).hasValue("2");
        assertThat(acl.locator("select.acl-level[data-permission=MANAGE]")).hasValue("");
        assertThat(acl.locator("#acl-inherit")).isHidden();
        screenshot("admin-board-group-acl");
        acl.locator("[data-close]").click();

        page.navigate("/admin/boards");
        page.locator("#open-create").click();
        var board = page.locator("#board-dialog");
        board.locator("select[name=groupId]").selectOption(new SelectOption().setLabel("브라우저 그룹"));
        board.locator("input[name=code]").fill("browser_free");
        board.locator("input[name=name]").fill("브라우저 자유");
        board.locator("#board-setting-tabs [data-tab=comments]").click();
        board.locator("input[name=deletedCommentDisplay][value=HIDE]").check();
        screenshot("admin-board-create");
        page.locator("#board-submit").click();
        expectNotice("게시판 '브라우저 자유'을(를) 만들었습니다.");
        var row = page.locator("tr.board-row:has-text('browser_free')");
        assertThat(row).containsText("그룹 따름");
        assertThat(row.locator(".comment-display")).hasText("숨김");

        // While the board follows its group, the table starts from the group's checkboxes; saving makes them its own.
        row.locator(".edit-acl").click();
        assertThat(acl.locator("#acl-status")).containsText("'브라우저 그룹'의 권한을 따릅니다");
        assertThat(acl.locator("select.acl-level[data-permission=READ]")).hasValue("1");
        acl.locator("select.acl-level[data-permission=READ]").selectOption("2");
        page.locator("#acl-save").click();
        expectNotice("'브라우저 자유' 권한을 저장했습니다.");
        assertThat(page.locator("tr.board-row:has-text('browser_free') .acl-state")).hasText("게시판 권한");

        page.locator("tr.board-row:has-text('browser_free') .edit-acl").click();
        assertThat(acl.locator("select.acl-level[data-permission=READ]")).hasValue("2");
        assertThat(acl.locator("select.acl-level[data-permission=LIST]")).hasValue("1");
        assertThat(acl.locator("#acl-inherit")).hasText("'브라우저 그룹' 권한 따르기");
        acl.locator("#acl-inherit").click();
        expectNotice("'브라우저 자유'이(가) 이제 '브라우저 그룹'의 권한을 따릅니다.");
        assertThat(page.locator("tr.board-row:has-text('browser_free') .acl-state")).hasText("그룹 따름");

        // The permission overview lists the board under its group and opens the same permission table.
        page.navigate("/admin/acl");
        var overviewRow = page.locator("tr.acl-row:has-text('브라우저 자유')");
        assertThat(overviewRow.locator(".acl-state")).hasText("브라우저 그룹 따름");
        overviewRow.locator(".edit-acl").click();
        assertThat(acl.locator("#acl-status")).containsText("'브라우저 그룹'의 권한을 따릅니다");
        acl.locator("select.acl-level[data-permission=READ]").selectOption("2");
        page.locator("#acl-save").click();
        expectNotice("'브라우저 자유' 권한을 저장했습니다.");
        assertThat(overviewRow.locator(".acl-state")).hasText("자체");
        page.locator("#acl-subject").selectOption("LEVEL:1");
        page.locator("#acl-subject-form button[type=submit]").click();
        assertThat(overviewRow.locator("td.acl-cell").nth(0)).containsText("허용");
        assertThat(overviewRow.locator("td.acl-cell").nth(1)).containsText("거부");
        screenshot("admin-acl-overview");
        page.navigate("/admin/boards");

        page.locator("tr.board-row:has-text('browser_free') .edit-board").click();
        assertThat(board.locator("input[name=code]")).hasAttribute("readonly", "");
        assertThat(board.locator("input[name=deletedCommentDisplay][value=HIDE]")).isChecked();
        board.locator("[data-close]").click();
        // The board's points, saved and read back; they go with the board.
        page.locator("tr.board-row:has-text('browser_free') .edit-points").click();
        var points = page.locator("#points-dialog");
        assertThat(points.locator("#points-title")).hasText("브라우저 자유 포인트");
        points.locator("input[name=enabled]").check();
        points.locator("input[name=write]").fill("10");
        points.locator("input[name=read]").fill("-5");
        points.locator("input[name=recommended]").fill("3");
        screenshot("admin-board-points");
        page.locator("#points-submit").click();
        expectNotice("'브라우저 자유' 포인트를 저장했습니다.");
        page.locator("tr.board-row:has-text('browser_free') .edit-points").click();
        assertThat(points.locator("input[name=read]")).hasValue("-5");
        assertThat(points.locator("input[name=recommended]")).hasValue("3");
        points.locator("[data-close]").click();
        // Picking the Q&A skin brings its 스킨 설정 button; the board's fee and reward limits are saved and read back.
        assertThat(page.locator("tr.board-row:has-text('browser_free') .edit-skin-options")).hasCount(0);
        page.locator("tr.board-row:has-text('browser_free') .edit-board").click();
        board.locator("select[name=skin]").selectOption("qna");
        page.locator("#board-submit").click();
        expectNotice("게시판 '브라우저 자유'을(를) 수정했습니다.");
        page.locator("tr.board-row:has-text('browser_free') .edit-skin-options").click();
        var skinOptions = page.locator("#skin-options-dialog");
        assertThat(skinOptions.locator("#skin-options-title")).hasText("브라우저 자유 Q&A 스킨 설정");
        assertThat(skinOptions.locator("input[name=feePercent]")).hasValue("10");
        skinOptions.locator("input[name=feePercent]").fill("20");
        skinOptions.locator("input[name=maxReward]").fill("5000");
        screenshot("admin-board-skin-options");
        page.locator("#skin-options-submit").click();
        expectNotice("'브라우저 자유' 스킨 설정을 저장했습니다.");
        page.locator("tr.board-row:has-text('browser_free') .edit-skin-options").click();
        assertThat(skinOptions.locator("input[name=feePercent]")).hasValue("20");
        assertThat(skinOptions.locator("input[name=maxReward]")).hasValue("5000");
        skinOptions.locator("input[name=feePercent]").fill("101");
        page.locator("#skin-options-submit").click();
        assertThat(skinOptions.locator("#skin-options-errors")).containsText("채택 수수료(%)은(는) 0 이상 100 이하로 입력하세요.");
        skinOptions.locator("[data-close]").click();
        // The write template and post notice: switching the notice on needs its text, then both are saved and read back.
        page.locator("tr.board-row:has-text('browser_free') .edit-write-texts").click();
        var writeTexts = page.locator("#write-texts-dialog");
        assertThat(writeTexts.locator("#write-texts-title")).hasText("브라우저 자유 양식·안내문");
        writeTexts.locator("input[name=noticePosition][value=BOTTOM]").check();
        page.locator("#write-texts-submit").click();
        assertThat(writeTexts.locator("#write-texts-errors")).containsText("안내문을 입력하세요.");
        writeTexts.locator("input[name=templateEnabled]").check();
        writeTexts.locator("textarea[name=template]").fill("■ 상품명:\n■ 가격:");
        writeTexts.locator("textarea[name=notice]").fill("거래 전 확인하세요.");
        screenshot("admin-board-write-texts");
        page.locator("#write-texts-submit").click();
        expectNotice("'브라우저 자유' 양식·안내문을 저장했습니다.");
        page.locator("tr.board-row:has-text('browser_free') .edit-write-texts").click();
        assertThat(writeTexts.locator("textarea[name=template]")).hasValue("■ 상품명:\n■ 가격:");
        assertThat(writeTexts.locator("input[name=noticePosition][value=BOTTOM]")).isChecked();
        writeTexts.locator("[data-close]").click();

        // The order is set on the group screen with ▲▼ (saved at once): the group's boards are listed in its card.
        page.locator("#open-create").click();
        board.locator("select[name=groupId]").selectOption(new SelectOption().setLabel("브라우저 그룹"));
        board.locator("input[name=code]").fill("browser_second");
        board.locator("input[name=name]").fill("브라우저 둘째");
        page.locator("#board-submit").click();
        expectNotice("게시판 '브라우저 둘째'을(를) 만들었습니다.");
        page.navigate("/admin/board-groups");
        var card = page.locator(".board-group-row:has-text('browser_group')");
        assertThat(card.locator(".board-order-row")).hasCount(2);
        assertThat(card.locator(".board-order-row").first()).containsText("브라우저 자유");
        card.locator(".board-order-row:has-text('browser_second') .move-item[data-direction=UP]").click();
        assertThat(card.locator(".board-order-row").first()).containsText("브라우저 둘째");
        assertThat(card.locator(".board-order-row").first().locator(".move-item[data-direction=UP]")).isDisabled();
        page.navigate("/admin/boards");
        page.locator("tr.board-row:has-text('browser_second') .delete-board").click();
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

    @Autowired
    private com.javaboard.repository.board.BoardGroupRepository boardGroupRepository;

    @Autowired
    private com.javaboard.repository.board.BoardRepository boardRepository;

    @Autowired
    private com.javaboard.repository.board.ArticleRepository articleRepository;

    @Autowired
    private org.springframework.transaction.support.TransactionTemplate transactionTemplate;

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
        assertThat(((Number) page.locator("#stat-mcp").evaluate("card => card.getBoundingClientRect().height")).doubleValue())
                .as("as tall as the card beside it").isEqualTo(((Number) page.locator("#stat-online")
                        .evaluate("card => card.getBoundingClientRect().height")).doubleValue());
        page.locator("#stat-online").click();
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
        assertThat(page.locator("#admin-notice-text")).containsText("AI 허용 게시판을 저장했습니다");
        page.reload();
        assertThat(box).not().isChecked();
        box.check();
        page.locator("#mcp-boards-form button[type=submit]").click();
        assertThat(page.locator("#admin-notice-text")).containsText("AI 허용 게시판을 저장했습니다");
        screenshot("admin-mcp");
        page.locator(".mcp-settings-link").first().click();
        page.waitForURL("**/admin/settings#tab-*");
        assertThat(page.locator("#setting-tabs .setting-tab[aria-pressed=true]")).containsText("MCP");
    }

    @Test
    void aFormDialogAsksBeforeItClosesOverChangesThatAreNotSaved() {
        boardGroups.save(new BoardGroup("dialog_group", "닫기 그룹", 0, true));
        page.navigate("/admin/boards");
        // The browser tests say yes to every question; here the answer is no until told otherwise.
        page.evaluate("() => { window.asked = []; window.answer = false;"
                + " window.confirm = (question) => { window.asked.push(question); return window.answer; }; }");
        var board = page.locator("#board-dialog");
        page.locator("#open-create").click();
        page.keyboard().press("Escape");
        assertThat(board).isHidden();
        assertThat(page.evaluate("() => window.asked.length")).as("nothing was changed").isEqualTo(0);

        page.locator("#open-create").click();
        board.locator("input[name=name]").fill("쓰던 게시판");
        page.keyboard().press("Escape");
        page.keyboard().press("Escape");
        board.locator("[data-close]").first().click();
        assertThat((java.util.List<?>) page.evaluate("() => window.asked")).hasSize(3)
                .allMatch("저장하지 않은 내용이 있습니다. 저장하지 않고 닫을까요?"::equals);
        assertThat(board).isVisible();
        assertThat(board.locator("input[name=name]")).hasValue("쓰던 게시판");
        page.evaluate("() => { window.answer = true; }");
        page.keyboard().press("Escape");
        assertThat(board).isHidden();
    }

    @Test
    void administratorsMarkAndUnmarkANoticeFromTheBoardsScreen() {
        if (boardRepository.findByCode("browser_notice").isEmpty()) {
            transactionTemplate.executeWithoutResult(status -> {
                var group = boardGroupRepository.save(new com.javaboard.domain.board.BoardGroup("browser_ntc_group", "공지 그룹", 0, true));
                var board = boardRepository.save(new com.javaboard.domain.board.Board(group, "browser_notice",
                        new com.javaboard.domain.board.BoardSettings("브라우저 공지", null, 15,
                                com.javaboard.domain.board.DeletedCommentDisplay.SHOW_TEXT, 0, true)));
                var author = userRepository.save(new User("browser-notice-writer", passwordEncoder.encode(PASSWORD)));
                articleRepository.saveAndFlush(com.javaboard.domain.board.Article.post(board, author, "알릴 글", "내용", false))
                        .startThread();
            });
        }
        page.navigate("/admin/boards");
        page.locator("tr.board-row:has-text('browser_notice') .board-notices").click();
        page.waitForURL("**/admin/boards/*/notices");
        var row = page.locator("tr.notice-article:has-text('알릴 글')");
        assertThat(row.locator(".notice-toggle")).hasText("공지로");
        screenshot("admin-board-notices");
        row.locator(".notice-toggle").click();
        expectNotice("공지로 정했습니다.");
        assertThat(page.locator("tr.notice-article:has-text('알릴 글') .notice-toggle")).hasText("공지 해제");
        page.locator("tr.notice-article:has-text('알릴 글') .notice-toggle").click();
        expectNotice("공지를 해제했습니다.");
        assertThat(page.locator("tr.notice-article:has-text('알릴 글') .notice-toggle")).hasText("공지로");
        page.locator("tr.notice-article:has-text('알릴 글') .secret-toggle").click();
        expectNotice("비밀글로 바꿨습니다.");
        assertThat(page.locator("tr.notice-article:has-text('알릴 글') .secret-toggle")).hasText("비밀글 해제");
        page.locator("tr.notice-article:has-text('알릴 글') .secret-toggle").click();
        expectNotice("비밀글을 해제했습니다.");

        var notice = page.locator("tr.notice-article:has-text('알릴 글')");
        assertThat(notice.locator(".site-notice-mark")).hasCount(0);
        notice.locator(".notice-toggle").click();
        expectNotice("공지로 정했습니다.");
        assertThat(notice.locator(".notice-mark")).isVisible();
        notice.locator(".site-notice-edit").click();
        var dialog = page.locator("#site-notice-dialog");
        assertThat(dialog).isVisible();
        assertThat(dialog.locator("#site-notice-off")).isHidden();
        dialog.locator("input[name=endsAt]").fill("2099-12-31T18:00");
        screenshot("admin-site-notice-dialog");
        dialog.locator("#site-notice-submit").click();
        expectNotice("전체 공지를 저장했습니다.");
        assertThat(notice.locator(".site-notice-mark")).isVisible();
        assertThat(notice.locator(".site-notice-period")).containsText("지금부터 ~ ");
        screenshot("admin-board-site-notice");
        notice.locator(".site-notice-edit").click();
        assertThat(dialog.locator("input[name=endsAt]")).hasValue("2099-12-31T18:00");
        dialog.locator("#site-notice-off").click();
        expectNotice("전체 공지를 해제했습니다.");
        assertThat(notice.locator(".site-notice-edit")).hasText("전체 공지로");
        notice.locator(".notice-toggle").click();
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
        page.locator("#board-submit").click();
        expectNotice("게시판 '분류 게시판'을(를) 만들었습니다.");

        var row = page.locator("tr.board-row:has-text('category_board')");
        assertThat(row.locator(".category-setting")).hasText("카테고리 4개(필수)");
        row.locator(".edit-board").click();
        assertThat(board.locator("input[name=photoFilter]")).isChecked();
        board.locator("#board-setting-tabs [data-tab=write]").click();
        assertThat(names).hasText(new String[]{"서버·PC", "스토리지", "네트워크", "기타"});
        board.locator("[aria-label='기타 삭제']").click();
        page.locator("#board-submit").click();
        expectNotice("게시판 '분류 게시판'을(를) 수정했습니다.");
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

    @Test
    void aNewBoardTakesAnotherBoardsSettingsWithItsPermissionsAndPoints() {
        page.navigate("/admin/boards");
        page.locator("#open-create").click();
        var board = page.locator("#board-dialog");
        board.locator("input[name=code]").fill("copy_source");
        board.locator("input[name=name]").fill("복사 원본");
        board.locator("#board-setting-tabs [data-tab=comments]").click();
        board.locator("input[name=deletedCommentDisplay][value=HIDE]").check();
        page.locator("#board-submit").click();
        expectNotice("게시판 '복사 원본'을(를) 만들었습니다.");
        var source = page.locator("tr.board-row:has-text('copy_source')");
        source.locator(".edit-points").click();
        var points = page.locator("#points-dialog");
        points.locator("input[name=enabled]").check();
        points.locator("input[name=write]").fill("7");
        page.locator("#points-submit").click();
        expectNotice("'복사 원본' 포인트를 저장했습니다.");
        source.locator(".edit-acl").click();
        var acl = page.locator("#acl-dialog");
        acl.locator("select.acl-level[data-permission=READ]").selectOption("2");
        page.locator("#acl-save").click();
        expectNotice("'복사 원본' 권한을 저장했습니다.");

        // 다른 게시판 설정 복사 opens a popup; 적용 fills the form and names what changed. Nothing is saved yet.
        page.locator("#open-create").click();
        var copy = page.locator("#copy-dialog");
        board.locator("#open-copy").click();
        copy.locator("#copy-apply").click();
        assertThat(copy.locator("#copy-errors")).containsText("가져올 게시판을 고르세요.");
        copy.locator("#copy-from").selectOption(new SelectOption().setLabel("복사 원본 (copy_source)"));
        copy.locator("#copy-apply").click();
        assertThat(copy).isHidden();
        assertThat(board.locator("input[name=deletedCommentDisplay][value=HIDE]")).isChecked();
        assertThat(board.locator("#copy-summary")).containsText("삭제된 댓글 표시");
        // Only the checked groups (the names of the tags) are copied.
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
        page.locator("#board-submit").click();
        expectNotice("게시판 '복사 대상'을(를) 만들었습니다.");

        var target = page.locator("tr.board-row:has-text('copy_target')");
        assertThat(target.locator(".comment-display")).hasText("숨김");
        assertThat(target.locator(".acl-state")).hasText("게시판 권한");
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
        // The buttons beside the tags open the board's own dialogs.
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
        dialog.locator("select[name=skin]").selectOption("inquiry");
        assertThat(dialog.locator("[name=secretMode]:checked")).hasValue("ALWAYS");
        assertThat(dialog.locator("[name=listScope]:checked")).hasValue("OWN");
        assertThat(dialog.locator("[name=useRecommend]")).not().isChecked();
        assertThat(dialog.locator("[name=useScrap]")).not().isChecked();
        screenshot("admin-board-skin");
        dialog.locator("button[data-close]").first().click();
        assertThat(dialog).isHidden();
    }

    @Test
    void anAdministratorWhoMayOnlyLookSeesNoChangeButtonsAndLockedForms() {
        var viewer = adminUserRepository.save(new AdminUser(
                userRepository.save(new User("browser-viewer", passwordEncoder.encode(PASSWORD))), AdminRole.ADMIN));
        var key = String.valueOf(viewer.getId());
        for (var menu : java.util.List.of("member-groups", "bot-block")) {
            aclPolicies.save(com.javaboard.domain.security.AclPolicy.allow(com.javaboard.security.menu.AdminMenuAccess.RESOURCE_TYPE,
                    menu, com.javaboard.domain.security.AclPermission.READ, com.javaboard.domain.security.AclSubjectType.ADMIN, key));
        }
        try {
            page.locator("form.logout button[type=submit]").click();
            page.waitForURL("**/admin/login?logout");
            page.locator("#username").fill("browser-viewer");
            page.locator("#password").fill(PASSWORD);
            page.locator("button[type=submit]").click();
            page.waitForURL("**/admin/dashboard");

            page.navigate("/admin/member-groups");
            assertThat(page.locator(".group-row").first()).isVisible();
            assertThat(page.locator("#open-create")).isHidden();
            assertThat(page.locator(".group-row .edit-group").first()).isHidden();
            assertThat(page.locator(".group-row .delete-group").first()).isHidden();

            page.navigate("/admin/bot-block");
            var form = page.locator("#bot-block-form");
            assertThat(form.locator("textarea, input").first()).isDisabled();
            assertThat(form.locator("button[type=submit]")).isHidden();
            assertThat(form.locator("#add-recommended")).isHidden();
            screenshot("admin-read-only");
        } finally {
            jdbc.update("DELETE FROM acl_policies WHERE subject_type = 'ADMIN' AND subject_key = ?", key);
            adminUserRepository.delete(viewer);
            jdbc.update("UPDATE security_audit_logs SET user_id = NULL WHERE user_id = ?", viewer.getUser().getId());
            userRepository.delete(viewer.getUser());
        }
    }

    @Test
    void anAddressThatKeepsAskingForPagesThatDoNotExistIsBlockedFromTheErrorRecords() {
        var month = java.time.LocalDate.now(java.time.ZoneId.of("Asia/Seoul")).withDayOfMonth(1);
        jdbc.update("INSERT INTO not_found_logs (ip_address, month_start, hit_count, last_path, first_seen_at, last_seen_at) "
                + "VALUES ('203.0.113.99', ?, 640, '/wp-login.php', ?, ?)", month, month.atStartOfDay(), month.atStartOfDay());
        try {
            page.navigate("/admin/error-logs");
            assertThat(page.locator("nav[aria-label='기록 종류'] a[aria-current=page]")).hasText("서버 오류 (500)");
            page.locator("nav[aria-label='기록 종류'] a").last().click();
            // The address is masked, also where it is asked about; the row tells the server which one is meant.
            var row = page.locator(".address-row", new Page.LocatorOptions().setHasText("203.0.113.*"));
            assertThat(row.locator(".address-hits")).hasText("640");
            screenshot("admin-not-found");
            row.locator(".block-address").click();
            assertThat(page.locator("#block-name")).hasText("203.0.113.*");
            page.locator("#block-confirm").click();
            expectNotice("203.0.113.*을 차단했습니다.");
            assertThat(row.locator(".address-blocked")).hasText("차단됨");
            row.locator(".reveal-personal").click();
            assertThat(page.locator(".address-ip")).containsText("203.0.113.99");
        } finally {
            jdbc.update("DELETE FROM access_blocks WHERE block_value LIKE '203.0.113.99%'");
            jdbc.update("DELETE FROM not_found_logs WHERE ip_address = '203.0.113.99'");
        }
    }

    @Test
    void theRecommendedCrawlersAreAddedToTheBoxWithoutRepeatsAndWaitForSaving() {
        page.navigate("/admin/bot-block");
        var rules = page.locator("#user-agents");
        rules.fill("python-requests\nGPTBot");
        page.locator("#add-recommended").click();
        var lines = java.util.List.of(rules.inputValue().split("\n"));
        assertThat(lines.getFirst()).isEqualTo("python-requests");
        assertThat(lines.stream().filter(line -> line.equalsIgnoreCase("gptbot")).count()).isEqualTo(1);
        assertThat(lines).contains("ahrefsbot", "bytespider");
        org.assertj.core.api.Assertions.assertThat(lines).hasSize(1 + com.javaboard.service.block.RecommendedBotRules.RULES.size());
        assertThat(page.locator("#rule-count")).hasText(String.valueOf(lines.size()));
        page.locator("#add-recommended").click();
        org.assertj.core.api.Assertions.assertThat(rules.inputValue().split("\n")).hasSize(lines.size());
    }

    @Test
    void cloudflareTurnstileKeysAreSavedAndTheSecretIsNeverShown() {
        page.navigate("/admin/bot-block");
        var form = page.locator("#turnstile-form");
        form.locator("#turnstile-enabled").check();
        form.locator("button[type=submit]").click();
        assertThat(page.locator("#turnstile-errors")).containsText("사용하려면 사이트 키와 비밀 키를 입력하세요.");
        form.locator("#turnstile-enabled").uncheck();
        form.locator("#turnstile-site-key").fill("1x00000000000000000000AA");
        form.locator("#turnstile-secret-key").fill("browser-turnstile-secret");
        form.locator("#turnstile-pass-hours").fill("12");
        screenshot("admin-turnstile");
        form.locator("button[type=submit]").click();
        expectNotice("Cloudflare Turnstile 설정을 저장했습니다.");
        assertThat(page.locator("#turnstile-secret-key")).hasValue("");
        assertThat(page.locator("#turnstile-secret-key")).hasAttribute("placeholder", "저장됨");
        assertThat(page.locator("#turnstile-pass-hours")).hasValue("12");
        assertThat(page.locator(".turnstile-state")).hasText("꺼짐");
        org.assertj.core.api.Assertions.assertThat(page.content()).doesNotContain("browser-turnstile-secret");
    }

    @Test
    void attendanceSettingsAreSavedFromTheirScreen() {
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
    void administratorsGivePointsToOneMemberAndSeeTheHistory() {
        if (userRepository.findByUsername("browser-points").isEmpty()) {
            members().member("browser-points", PASSWORD, "포인트받는이");
        }
        page.navigate("/admin/points");
        page.locator("#open-grant").click();
        var grant = page.locator("#grant-dialog");
        grant.locator("input[name=nickname]").fill("포인트받는이");
        grant.locator("input[name=points]").fill("0");
        grant.locator("input[name=reason]").fill("축하");
        page.locator("#grant-submit").click();
        assertThat(page.locator("#grant-errors")).containsText("0이 아닌 포인트를 입력하세요.");
        grant.locator("input[name=points]").fill("100");
        screenshot("admin-point-grant");
        page.locator("#grant-submit").click();
        expectNotice("포인트받는이: +100점 (보유 100점)");
        page.locator("#point-member").fill("포인트받는이");
        page.locator("form:has(#point-member) button[type=submit]").click();
        assertThat(page.locator("tr.point-row").first()).containsText("축하");
        assertThat(page.locator(".point-balance")).not().hasText("0");

        // From the member list the member is meant by id: the nickname is only a hint, and points go to that member.
        page.navigate("/admin/points?memberId=" + userRepository.findByUsername("browser-points").orElseThrow().getId());
        assertThat(page.locator("#point-member")).hasAttribute("placeholder", "포*****");
        page.locator("#open-grant").click();
        grant.locator("input[name=points]").fill("5");
        grant.locator("input[name=reason]").fill("한 번 더");
        page.locator("#grant-submit").click();
        expectNotice("포*****: +5점 (보유 105점)");
    }

    @Test
    void aMemberGoesFromSignUpThroughBlockingAndDeletionToPurge() {
        page.navigate("/admin/members");

        page.locator("#open-create").click();
        var create = page.locator("#create-dialog");
        create.locator("input[name=username]").fill("browser-member");
        create.locator("input[name=nickname]").fill("브라우저회원");
        create.locator("input[name=email]").fill("browser-member@example.com");
        create.locator("input[name=password]").fill("password1");
        create.locator("input[name=groupCodes][value=BROWSER_BASE]").check();
        page.locator("#create-submit").click();
        assertThat(page.locator("#create-errors")).containsText("비밀번호:");

        create.locator("input[name=password]").fill(PASSWORD);
        page.locator("#create-submit").click();
        expectNotice("회원 'browser-member'을(를) 등록했습니다.");
        assertThat(memberRow("browser-member").locator(".member-group-badge")).hasText("브라우저기본");

        // "포인트" opens that member's point history (by id; the nickname stays masked).
        screenshot("admin-member-points-link");
        memberRow("browser-member").locator(".member-points").click();
        assertThat(page.locator("#point-member")).hasAttribute("placeholder", "브*****");
        screenshot("admin-member-points-page");
        page.navigate("/admin/members");

        memberRow("browser-member").locator(".edit-groups").click();
        var groups = page.locator("#groups-dialog");
        assertThat(groups.locator("input[name=groupCodes][value=BROWSER_BASE]")).isChecked();
        groups.locator("input[name=groupCodes][value=BROWSER_BASE]").uncheck();
        page.locator("#groups-submit").click();
        // The list shows the member masked, so the notices name them that way too.
        expectNotice("회원 'br************'의 회원그룹을 변경했습니다.");
        assertThat(memberRow("browser-member").locator(".member-group-badge")).hasCount(0);

        // "정보 조회" shows the member whole in their row (audited); the edit dialog reads the details the same way.
        assertThat(memberRow("browser-member").locator(".username")).hasText("br************");
        memberRow("browser-member").locator(".reveal-info").click();
        assertThat(memberRow("browser-member").locator(".username")).hasText("browser-member");
        assertThat(memberRow("browser-member").locator(".email")).hasText("browser-member@example.com");
        assertThat(memberRow("browser-member").locator(".reveal-info")).hasCount(0);
        screenshot("admin-member-info-shown");
        oauthLinks.save(new com.javaboard.domain.member.UserOAuthAccount(
                userRepository.findByUsername("browser-member").orElseThrow(), "naver", "browser-member-naver", "br***@naver.com"));
        memberRow("browser-member").locator(".edit-info").click();
        var info = page.locator("#info-dialog");
        assertThat(info.locator("input[name=nickname]")).hasValue("브라우저회원");
        // The account part: email verified box, SNS links with "해제" (at once) and the sign-in log link.
        assertThat(info.locator("input[name=emailVerified]")).not().isChecked();
        assertThat(info.locator("#info-social-list")).containsText("br***@naver.com");
        assertThat(info.locator("#info-sign-ins")).hasAttribute("href", java.util.regex.Pattern.compile("/admin/security-logs\\?member=\\d+$"));
        screenshot("admin-member-account");
        info.locator(".social-unlink[data-provider=naver]").click();
        assertThat(info.locator(".social-unlink[data-provider=naver]")).hasCount(0);
        info.locator("input[name=emailVerified]").check();
        assertThat(info.locator("input[name=email]")).hasValue("browser-member@example.com");
        info.locator("input[name=email]").fill("bad");
        page.locator("#info-submit").click();
        assertThat(page.locator("#info-errors")).containsText("이메일:");
        info.locator("input[name=nickname]").fill("브라우저회원2");
        info.locator("input[name=email]").fill("browser-member2@example.com");
        assertThat(info.locator("select[name=level]")).hasValue("2");
        info.locator("select[name=level]").selectOption("4");
        page.locator("#info-submit").click();
        expectNotice("회원 'browser-member'의 정보를 수정했습니다.");
        assertThat(memberRow("browser-member").locator(".nickname")).hasText("브******");
        assertThat(memberRow("browser-member").locator(".member-level")).hasAttribute("data-level", "4");

        // The level filter keeps only the members at that level; the bulk tool moves them back.
        page.locator("#member-filter select[name=level]").selectOption("4");
        page.waitForURL("**/admin/members?*level=4");
        assertThat(memberRow("browser-member")).hasCount(1);
        page.locator("#open-bulk-level").click();
        var bulk = page.locator("#bulk-level-dialog");
        assertThat(bulk.locator("select[name=from]")).hasValue("");
        assertThat(bulk.locator("select[name=to]")).hasValue("");
        page.locator("#bulk-level-submit").click();
        assertThat(page.locator("#bulk-level-errors")).hasText("두 레벨을 모두 고르세요.");
        screenshot("admin-bulk-level-empty");
        bulk.locator("select[name=from]").selectOption("4");
        bulk.locator("select[name=to]").selectOption("2");
        screenshot("admin-member-level-bulk");
        page.locator("#bulk-level-submit").click();
        expectNotice("회원 1명의 레벨을 2(으)로 바꿨습니다.");
        page.navigate("/admin/members");

        // A mistake is taken back from the same dialog, then made right.
        page.locator("#open-bulk-level").click();
        assertThat(bulk).containsText("레벨 4 이상 → 2, 회원 1명");
        screenshot("admin-bulk-level-latest");
        page.locator("#level-undo-open").click();
        assertThat(page.locator("#level-undo-dialog")).containsText("레벨 2로 바뀐 회원 1명을 원래 레벨로 되돌립니다.");
        screenshot("admin-bulk-level-undo");
        page.locator("#level-undo-confirm").click();
        expectNotice("레벨 변경을 되돌렸습니다.");
        assertThat(memberRow("browser-member").locator(".member-level")).hasAttribute("data-level", "4");
        page.locator("#open-bulk-level").click();
        assertThat(page.locator("#level-undo-open")).hasCount(0);
        bulk.locator("select[name=from]").selectOption("4");
        bulk.locator("select[name=to]").selectOption("2");
        page.locator("#bulk-level-submit").click();
        expectNotice("회원 1명의 레벨을 2(으)로 바꿨습니다.");
        page.navigate("/admin/members");

        // Blocking asks for a reason and for how long, with nothing chosen beforehand.
        memberRow("browser-member").locator(".toggle-status").click();
        var block = page.locator("#block-dialog");
        assertThat(block.locator("#block-username")).hasText("br************");
        assertThat(block.locator("input[name=period]:checked")).hasCount(0);
        page.locator("#block-submit").click();
        assertThat(page.locator("#block-errors")).containsText("차단하는 이유를 입력하세요.");
        block.locator("input[name=reason]").fill("광고 글 반복");
        page.locator("#block-submit").click();
        assertThat(page.locator("#block-errors")).containsText("차단 기간을 고르세요.");
        block.locator("input[name=period][value=none]").check();
        assertThat(page.locator("#block-ends")).hasText("차단을 풀 때까지 계속됩니다.");
        block.locator("input[name=period][value=day]").check();
        assertThat(block.locator("input[name=expiresOn]")).isVisible();
        assertThat(page.locator("#block-ends")).isHidden();
        block.locator("input[name=period][value='7']").check();
        assertThat(block.locator("input[name=expiresOn]")).isHidden();
        assertThat(page.locator("#block-ends")).containsText("일이 끝나면 저절로 풀립니다.");
        screenshot("admin-member-block");
        page.locator("#block-submit").click();
        expectNotice("회원 'br************'을(를) 차단했습니다.");
        assertThat(memberRow("browser-member").locator(".member-status-badge")).hasText("차단");
        assertThat(memberRow("browser-member").locator(".blocked-until")).containsText("까지");
        assertThat(memberRow("browser-member").locator(".block-reason")).hasText("이유: 광고 글 반복");
        screenshot("admin-member-blocked");

        memberRow("browser-member").locator(".delete-member").click();
        page.locator("#delete-confirm").click();
        expectNotice("회원 'br************'을(를) 삭제했습니다. 탈퇴 회원 메뉴에서 확인할 수 있습니다.");
        assertThat(memberRow("browser-member")).hasCount(0);

        page.navigate("/admin/withdrawn-members");
        memberRow("browser-member").locator(".restore-member").click();
        assertThat(page.locator("#restore-username")).hasText("br************");
        page.locator("#restore-confirm").click();
        expectNotice("탈퇴 회원 'br************'을(를) 복구했습니다. 회원 관리에서 볼 수 있습니다.");
        assertThat(memberRow("browser-member")).hasCount(0);
        page.navigate("/admin/members");
        memberRow("browser-member").locator(".delete-member").click();
        page.locator("#delete-confirm").click();
        expectNotice("회원 'br************'을(를) 삭제했습니다. 탈퇴 회원 메뉴에서 확인할 수 있습니다.");

        // A purge waits until the member's number is typed.
        page.navigate("/admin/withdrawn-members");
        var row = memberRow("browser-member");
        var number = row.locator(".purge-member").getAttribute("data-confirm-text");
        row.locator(".purge-member").click();
        assertThat(page.locator("#purge-username")).hasText("br************");
        assertThat(page.locator("#purge-confirm")).isDisabled();
        page.locator("#purge-typed").fill("1" + number);
        assertThat(page.locator("#purge-confirm")).isDisabled();
        page.locator("#purge-typed").fill(number);
        screenshot("admin-withdrawn-purge");
        page.locator("#purge-confirm").click();
        expectNotice("탈퇴 회원 'br************'을(를) 완전 삭제했습니다.");
        assertThat(userRepository.findByUsername("browser-member")).isEmpty();
    }

    @Test
    void memberLevelsAreRenamedAndTheHighestLevelChanges() {
        page.navigate("/admin/member-levels");
        assertThat(page.locator("tr.level-row")).hasCount(10);
        page.locator("tr.level-row[data-level='3'] .edit-level").click();
        var dialog = page.locator("#level-dialog");
        assertThat(dialog.locator("input[name=name]")).hasValue("레벨 3");
        dialog.locator("input[name=name]").fill("새싹");
        screenshot("admin-member-level-edit");
        page.locator("#level-submit").click();
        expectNotice("레벨 3 '새싹'을(를) 저장했습니다.");
        assertThat(page.locator("tr.level-row[data-level='3'] .level-name")).hasText("새싹");

        page.locator("#highest-level").fill("12");
        page.locator("#highest-submit").click();
        expectNotice("최고 레벨을 12(으)로 저장했습니다.");
        assertThat(page.locator("tr.level-row")).hasCount(12);
        page.locator("#highest-level").fill("10");
        page.locator("#highest-submit").click();
        expectNotice("최고 레벨을 10(으)로 저장했습니다.");

        // Lowering asks where the members and settings of the levels that go away move to.
        long member = members().member("browser-level", PASSWORD, "레벨회원").getId();
        jdbc.update("UPDATE users SET member_level = 9 WHERE id = ?", member);
        siteSettings().set("block.min_level", "10");
        page.locator("#highest-level").fill("8");
        page.locator("#highest-submit").click();
        var lower = page.locator("#lower-dialog");
        assertThat(lower).containsText("없어지는 레벨: 9~10");
        assertThat(lower.locator("select[name='member:9']")).hasValue("8");
        lower.locator("select[name='member:9']").selectOption("7");
        screenshot("admin-member-levels-lower");
        page.locator("#lower-submit").click();
        expectNotice("최고 레벨을 8(으)로 저장했습니다.");
        assertThat(page.locator("tr.level-row[data-level='7'] .level-members")).hasText("1");
        screenshot("admin-member-levels-latest");
        page.locator("#level-undo-open").click();
        var undo = page.locator("#level-undo-dialog");
        assertThat(undo).containsText("최고 레벨을 8에서 10으로 되돌리고");
        assertThat(undo).containsText("회원 1명의 원래 레벨");
        screenshot("admin-member-levels-undo");
        page.locator("#level-undo-confirm").click();
        expectNotice("레벨 변경을 되돌렸습니다.");
        assertThat(page.locator("tr.level-row")).hasCount(10);
        assertThat(page.locator("tr.level-row[data-level='9'] .level-members")).hasText("1");
        page.locator("tr.level-row[data-level='3'] .edit-level").click();
        dialog.locator("input[name=name]").fill("레벨 3");
        page.locator("#level-submit").click();
        expectNotice("레벨 3 '레벨 3'을(를) 저장했습니다.");
    }

    @Test
    void aSuperAdminAddsEditsAndDeletesAnAdministrator() {
        page.navigate("/admin/users");

        // A super administrator cannot leave OTP out, so their own dialog does not offer it.
        adminRow(SUPER_ADMIN).locator(".edit-user").click();
        assertThat(page.locator("#edit-dialog input[name=nickname]")).isFocused();
        assertThat(page.locator("#edit-dialog input[name=otpExempt]")).isHidden();
        page.keyboard().press("Escape");

        page.locator("#open-create").click();
        var create = page.locator("#create-dialog");
        create.locator("input[name=username]").fill("browser-admin");
        create.locator("input[name=nickname]").fill("브라우저관리자");
        create.locator("input[name=email]").fill("browser-admin@example.com");
        create.locator("input[name=password]").fill(PASSWORD);
        page.locator("#create-submit").click();
        expectNotice("관리자 'browser-admin' 계정을 추가했습니다.");

        adminRow("browser-admin").locator(".edit-user").click();
        var edit = page.locator("#edit-dialog");
        assertThat(edit.locator("input[name=nickname]")).hasValue("브라우저관리자");
        assertThat(edit.locator("input[name=email]")).hasValue("browser-admin@example.com");
        edit.locator("input[name=email]").fill("browser-admin2@example.com");
        edit.locator("input[name=password]").fill("N3w!password");
        edit.locator("input[name=passwordConfirm]").fill("N3w!different");
        page.locator("#edit-submit").click();
        // Checked in the page before anything is sent.
        assertThat(page.locator("#edit-errors")).containsText("새 비밀번호와 확인 값이 일치하지 않습니다.");

        edit.locator("input[name=password]").fill("");
        edit.locator("input[name=passwordConfirm]").fill("");
        page.locator("#edit-submit").click();
        expectNotice("관리자 'browser-admin' 계정 정보를 수정했습니다.");
        assertThat(adminRow("browser-admin")).containsText("browser-admin2@example.com");

        // 역할·활성: off, then the row says 비활성.
        screenshot("admin-standing-list-before");
        adminRow("browser-admin").locator(".edit-standing").click();
        var standing = page.locator("#standing-dialog");
        assertThat(standing.locator("#standing-name")).hasText("browser-admin");
        assertThat(standing.locator("input[name=role][value=ADMIN]")).isChecked();
        assertThat(standing.locator("input[name=active]")).isChecked();
        standing.locator("input[name=active]").uncheck();
        screenshot("admin-standing-dialog");
        page.locator("#standing-submit").click();
        expectNotice("관리자 'browser-admin'의 역할·활성을 바꿨습니다.");
        assertThat(adminRow("browser-admin").locator(".active-badge")).hasText("비활성");
        screenshot("admin-standing-list-after");

        adminRow("browser-admin").locator(".delete-user").click();
        page.locator("#delete-confirm").click();
        expectNotice("관리자 'browser-admin' 계정을 삭제했습니다.");
        assertThat(page.locator("tr.admin-user-row:has(.username:text-is('browser-admin'))")).hasCount(0);
    }

    @Test
    void miniGameSettingsAreSavedFromTheirOwnMenu() {
        page.navigate("/admin/minigames");
        var snail = page.locator("form.game-form[data-game=snail]");
        snail.locator("input[name='minigame.snail.snails']").fill("6");
        snail.locator("button[type=submit]").click();
        expectNotice("달팽이 경주 설정을 저장했습니다.");
        assertThat(page.locator("form.game-form[data-game=snail] input[name='minigame.snail.snails']")).hasValue("6");

        page.locator("form.game-form[data-game=snail] input[name='minigame.snail.snails']").fill("30");
        page.locator("form.game-form[data-game=snail] button[type=submit]").click();
        assertThat(page.locator("#game-snail-errors")).containsText("달팽이 수는");
        page.locator("form.game-form[data-game=snail] input[name='minigame.snail.snails']").fill("5");
        page.locator("form.game-form[data-game=snail] button[type=submit]").click();
        expectNotice("달팽이 경주 설정을 저장했습니다.");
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
        page.locator("#rules-form button[type=submit]").click();
        expectNotice("스로틀링 급증 조건을 저장했습니다.");

        row.locator(".delete-recipient").click();
        page.locator("#delete-confirm").click();
        expectNotice("브라우저 운영자을(를) 삭제했습니다.");
        assertThat(row).hasCount(0);
    }

    @Test
    void aSuperAdminAppointsAMemberWithoutOtpAndDismissesThem() {
        if (userRepository.findByUsername("browser-appointee").isEmpty()) {
            members().member("browser-appointee", PASSWORD, "지정될회원");
        }
        page.navigate("/admin/users");

        page.locator("#open-appoint").click();
        var appoint = page.locator("#appoint-dialog");
        appoint.locator("input[name=nickname]").fill("지정될회원");
        appoint.locator("input[name=otpExempt]").check();
        page.locator("#appoint-submit").click();
        expectNotice("회원 '지정될회원'을(를) 관리자로 지정했습니다. \"메뉴 권한\"에서 맡길 메뉴를 주세요.");
        assertThat(adminRow("browser-appointee").locator(".kind-badge")).hasText("지정");
        assertThat(adminRow("browser-appointee").locator(".otp-exempt-badge")).isVisible();

        // The edit dialog shows the choice and turns it off.
        adminRow("browser-appointee").locator(".edit-user").click();
        var edit = page.locator("#edit-dialog");
        assertThat(edit.locator("input[name=otpExempt]")).isChecked();
        assertThat(edit.locator("input[name=nickname]")).hasValue("지정될회원");
        edit.locator("input[name=nickname]").fill("지정된관리자");
        edit.locator("input[name=email]").fill("browser-appointee@example.com");
        edit.locator("input[name=otpExempt]").uncheck();
        page.locator("#edit-submit").click();
        expectNotice("관리자 'browser-appointee' 계정 정보를 수정했습니다.");
        assertThat(adminRow("browser-appointee").locator(".otp-exempt-badge")).hasCount(0);

        adminRow("browser-appointee").locator(".dismiss-user").click();
        page.locator("#dismiss-confirm").click();
        expectNotice("'browser-appointee' 계정의 관리자를 해제했습니다. 회원으로는 그대로 활동합니다.");
        assertThat(page.locator("tr.admin-user-row:has(.username:text-is('browser-appointee'))")).hasCount(0);
    }

    @Test
    void anAdministratorSetsUpOtpFromTheHeaderAndASuperAdminResetsIt() {
        try {
            page.locator("a.otp-link").click();
            page.waitForURL("**/admin/otp#otp-app");
            assertThat(page.locator("#otp-state")).hasText("사용 안 함");
            assertThat(page.locator(".otp-qr img")).isVisible();
            var secret = page.locator(".otp-secret").textContent().replace(" ", "");
            page.locator("#code").fill(totp.code(secret, com.javaboard.security.otp.TotpCodes.step(java.time.Instant.now())));
            page.locator("#otp-enable button[type=submit]").click();
            assertThat(page.locator("#otp-state")).hasText("OTP 사용 중");
            assertThat(page.locator("#otp-lost")).containsText("2단계 인증 초기화");
            screenshot("admin-otp-on");

            page.navigate("/admin/users");
            adminRow(SUPER_ADMIN).locator(".reset-otp").click();
            assertThat(page.locator("#reset-otp-username")).hasText(SUPER_ADMIN);
            page.locator("#reset-otp-confirm").click();
            expectNotice("관리자 '" + SUPER_ADMIN + "' 계정의 2단계 인증을 초기화했습니다.");
            assertThat(adminRow(SUPER_ADMIN).locator(".otp-badge")).hasCount(0);
        } finally {
            jdbc.update("UPDATE users SET totp_enabled = FALSE, totp_secret_enc = NULL, totp_last_step = NULL WHERE username = ?",
                    SUPER_ADMIN);
        }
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
            tabs.filter(new Locator.FilterOptions().setHasText(group)).click();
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
            screenshot("admin-settings-move-group");
            page.locator("#groupId").selectOption(new com.microsoft.playwright.options.SelectOption().setLabel("브라우저 그룹"));
            page.locator("#setting-submit").click();
            expectNotice("설정 'seo.robots_txt'을(를) '브라우저 그룹' 그룹으로 옮겼습니다.");
            assertThat(page.locator("section[data-group-name='브라우저 그룹'] tr.setting-row[data-key='seo.robots_txt']")).isVisible();
            assertThat(settingRepository.findById("seo.robots_txt")).hasValueSatisfying(setting ->
                    assertThat(setting.getSettingValue()).isEqualTo(robots.getSettingValue()));

            page.locator("section[data-group-name='브라우저 그룹'] .delete-group").click();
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
    void superAdministratorsGroupTheMenusAndSetEachAdministratorsMenusInThoseGroups() {
        var places = jdbc.queryForList("SELECT menu_key, group_id, sort_order FROM admin_menu_positions");
        var target = userRepository.findByUsername("browser-menu-admin").map(user -> adminUserRepository
                .findByUser_Id(user.getId()).orElseThrow()).orElseGet(() -> adminUserRepository.save(new AdminUser(
                userRepository.save(new User("browser-menu-admin", passwordEncoder.encode(PASSWORD))), AdminRole.ADMIN)));
        try {
            page.navigate("/admin/menus");
            assertThat(page.locator("nav[aria-label='관리자 메뉴'] a[href='/admin/menus']")).hasAttribute("aria-current", "page");
            page.locator("#new-group").click();
            page.locator("#group-form input[name=name]").fill("브라우저 메뉴");
            page.locator("#group-submit").click();
            expectNotice("그룹 '브라우저 메뉴'을(를) 추가했습니다.");

            page.locator(".menu-row[data-key='search-stats'] select.menu-group")
                    .selectOption(new com.microsoft.playwright.options.SelectOption().setLabel("브라우저 메뉴"));
            expectNotice("메뉴 '검색어 통계'을(를) '브라우저 메뉴'(으)로 옮겼습니다.");
            assertThat(page.locator("section[data-group-name='브라우저 메뉴'] .menu-row[data-key='search-stats']")).isVisible();
            assertThat(page.locator("nav[aria-label='관리자 메뉴'] li.nav-group:not(.help-group)").last()).hasText("브라우저 메뉴");
            // Group headings stay readable on the light sidebar (slate-500 on the page colour; the exact colour is the theme's).
            assertThat(page.locator("nav[aria-label='관리자 메뉴'] li.nav-group:not(.help-group)").last())
                    .hasClass(java.util.regex.Pattern.compile("\\btext-slate-500\\b"));
            assertThat(page.locator("nav[aria-label='관리자 메뉴'] li:not(.help-link) > a").last()).hasAttribute("href", "/admin/search-stats");

            page.locator("section[data-group-name='브라우저 메뉴'] .move-group[data-direction=UP]").click();
            page.waitForLoadState();
            // Moved up, the group is no longer last: the sidebar ends with a menu of another group (whichever is last
            // there, so adding a menu does not break this).
            assertThat(page.locator("nav[aria-label='관리자 메뉴'] li:not(.help-link) > a").last()).not().hasAttribute("href", "/admin/search-stats");

            // 관리자 관리: the menus of the administrator, set a whole group at once.
            page.navigate("/admin/users");
            page.locator(".menu-permissions[data-username='browser-menu-admin']").click();
            assertThat(page.locator("#permission-dialog")).isVisible();
            assertThat(page.locator("#level-menus")).hasCount(0);
            page.locator(".permission-group:has(legend:text-is('회원')) .set-group[data-level=READ]").click();
            assertThat(page.locator("#level-member-groups")).hasValue("READ");
            page.locator("#permission-submit").click();
            expectNotice("관리자 'browser-menu-admin'의 메뉴 권한을 저장했습니다.");
            page.locator(".menu-permissions[data-username='browser-menu-admin']").click();
            assertThat(page.locator("#level-members")).hasValue("READ");
            assertThat(page.locator("#level-settings")).hasValue("NONE");
        } finally {
            for (var place : places) {
                jdbc.update("UPDATE admin_menu_positions SET group_id = ?, sort_order = ? WHERE menu_key = ?",
                        place.get("group_id"), place.get("sort_order"), place.get("menu_key"));
            }
            jdbc.update("DELETE FROM admin_menu_groups WHERE name = '브라우저 메뉴'");
            jdbc.update("DELETE FROM acl_policies WHERE subject_type = 'ADMIN' AND subject_key = ?", String.valueOf(target.getId()));
            events.publishEvent(new com.javaboard.service.admin.menu.AdminMenuLayoutChangedEvent());
        }
    }

    @Test
    void thePolicyTextIsSavedAsADraftPublishedAndShownOnThePublicPageWithItsLineBreaks() {
        try {
            page.navigate("/admin/dashboard");
            page.locator("nav[aria-label='관리자 메뉴'] a[href='/admin/policies']").click();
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
            jdbc.update("DELETE FROM policy_versions");
            jdbc.update("DELETE FROM policy_drafts");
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
            jdbc.update("DELETE FROM policy_drafts");
        }
    }

    @Test
    void aMailIsPreviewedAsItsBoxesStandWithoutSaving() {
        page.navigate("/admin/mail");
        var form = page.locator("#template-password-reset");
        var saved = form.locator("textarea[name=body]").inputValue();
        form.locator("textarea[name=body]").fill("링크 없는 본문");
        form.locator("[data-preview]").click();
        assertThat(form.locator("[role=alert]")).containsText("{재설정링크}");
        assertThat(page.locator("#preview-dialog")).isHidden();

        form.locator("textarea[name=body]").fill("첫 줄\n{재설정링크}");
        form.locator("[data-preview]").click();
        assertThat(page.locator("#preview-title")).hasText("비밀번호 재설정 메일 미리보기");
        assertThat(page.locator("#preview-body")).hasText("첫 줄 https://example.com/reset-password?token=example");
        assertThat(form.locator("[role=alert]")).isHidden();
        screenshot("admin-mail-preview");
        page.locator("#preview-dialog [data-close]").click();
        assertThat(page.locator("#preview-dialog")).isHidden();

        page.locator("#verification-form [data-preview]").click();
        assertThat(page.locator("#preview-title")).hasText("가입 이메일 인증 메일 미리보기");
        assertThat(page.locator("#preview-body")).containsText("https://example.com/verify-email?token=example");
        page.reload();
        assertThat(form.locator("textarea[name=body]")).hasValue(saved);
    }

    @Test
    void bannedWordsAreSavedTogetherAndShownAsStored() {
        try {
            page.navigate("/admin/dashboard");
            page.locator("nav[aria-label='관리자 메뉴'] a[href='/admin/word-filter']").click();
            page.waitForURL("**/admin/word-filter");
            assertThat(page.locator("#words-nickname")).hasValue(java.util.regex.Pattern.compile("관리자"));

            page.locator("#words-content").fill("정상\n!!!");
            page.locator("#word-filter-form button[type=submit]").click();
            assertThat(page.locator("#word-filter-errors")).containsText("글자나 숫자가 없는 단어");

            page.locator("#words-content").fill(" 병신 \n병 신, 지랄");
            assertThat(page.locator(".word-count[data-for='content']")).hasText("3");
            page.locator("#word-filter-form button[type=submit]").click();
            expectNotice("금지어를 저장했습니다.");
            assertThat(page.locator("#words-content")).hasValue("병신\n지랄");
            assertThat(page.locator(".word-count[data-for='content']")).hasText("2");
            assertThat(page.locator("#word-filter-errors")).isHidden();
            screenshot("admin-word-filter");

            // The search of saved texts looks for the typed words only.
            page.getByLabel("찾을 단어").fill("");
            page.locator("#word-scan-form button[type=submit]").click();
            assertThat(page.locator("#word-scan-errors")).containsText("찾을 단어를 입력하세요.");
            page.locator("#word-scan-words").fill("상품권, 카톡문의");
            page.locator("#word-scan-form button[type=submit]").click();
            assertThat(page.locator("#word-scan-summary")).containsText("\"상품권, 카톡문의\"",
                    new com.microsoft.playwright.assertions.LocatorAssertions.ContainsTextOptions().setTimeout(15000));
            assertThat(page.locator("#word-scan-summary")).containsText("모두 살펴",
                    new com.microsoft.playwright.assertions.LocatorAssertions.ContainsTextOptions().setTimeout(15000));
            page.locator("#word-scan").scrollIntoViewIfNeeded();
            screenshot("admin-word-scan");
        } finally {
            var content = settingRepository.findById(WordFilterList.CONTENT.settingKey()).orElseThrow();
            content.setSettingValue("");
            settingRepository.save(content);
            settingCache.onSaved(new SiteSettingChangedEvent(WordFilterList.CONTENT.settingKey()));
        }
    }

    @Test
    void visitorStatisticsAreShownAndTheSidebarSwitchIsSaved() {
        // Headless Chromium counts as a robot (VisitorAgent), so the numbers stay as they are.
        page.navigate("/admin/dashboard");
        page.locator("nav[aria-label='관리자 메뉴'] a[href='/admin/visit-stats']").click();
        page.waitForURL("**/admin/visit-stats");
        assertThat(page.locator("#visits-today")).hasText(java.util.regex.Pattern.compile("^[\\d,]+$"));
        assertThat(page.locator("tr.day-row").last()).isVisible();
        page.locator("#show-in-sidebar").check();
        page.locator("#sidebar-form button[type=submit]").click();
        expectNotice("사이드바에 방문자 수를 보입니다.");
        screenshot("admin-visit-stats");
        expectNoSidewaysScroll("admin-visit-stats");

        page.navigate("/");
        assertThat(page.locator("#today-visitors")).containsText("오늘 방문자");
        assertThat(page.locator("#month-visitors")).containsText("이번 달 방문자");
        page.navigate("/admin/visit-stats");
        assertThat(page.locator("#show-in-sidebar")).isChecked();
        page.locator("#show-in-sidebar").uncheck();
        page.locator("#sidebar-form button[type=submit]").click();
        expectNotice("사이드바에서 방문자 수를 숨깁니다.");
    }

    @Test
    void searchStatisticsAreFilteredByPeriodAndBoard() {
        page.navigate("/admin/dashboard");
        page.locator("nav[aria-label='관리자 메뉴'] a[href='/admin/search-stats']").click();
        page.waitForURL("**/admin/search-stats");
        assertThat(page.locator("#search-stats-note")).containsText("쪽지함 검색은 기록하지 않음");
        page.locator("input[name=from]").fill("2020-01-01");
        page.locator("input[name=to]").fill("2020-01-31");
        page.locator("main form button[type=submit]").click();
        page.waitForURL("**/admin/search-stats?board=&from=2020-01-01&to=2020-01-31");
        assertThat(page.locator("#popular-title")).isVisible();
        assertThat(page.locator("#search-total")).containsText("이 기간 검색 0회");
        assertThat(page.locator("#missing-title")).isVisible();
        screenshot("admin-search-stats");
        expectNoSidewaysScroll("admin-search-stats");
    }

    /** The mail request records: per day and kind, who asked most, the latest with why a mail failed, and one IP's. */
    @Test
    void mailRequestsAreCountedPerDayAndFoundByIp() {
        mailRequests.deleteAllInBatch();
        var member = userRepository.findByUsername(SUPER_ADMIN).orElseThrow().getId();
        var rows = new java.util.ArrayList<com.javaboard.domain.maillog.MailRequest>();
        for (var ip : java.util.List.of("203.0.113.45", "203.0.113.45", "203.0.113.45", "198.51.100.7")) {
            rows.add(mailRequests.save(new com.javaboard.domain.maillog.MailRequest(
                    com.javaboard.domain.maillog.MailRequestKind.PASSWORD_RESET,
                    com.javaboard.domain.maillog.MailRequestResult.NO_MEMBER, null,
                    com.javaboard.service.mailrequest.MailRequests.emailHash("stranger@example.test"), ip)));
        }
        var sent = mailRequests.save(new com.javaboard.domain.maillog.MailRequest(
                com.javaboard.domain.maillog.MailRequestKind.FIND_USERNAME,
                com.javaboard.domain.maillog.MailRequestResult.SENDING, member, null, "192.0.2.10"));
        var failed = mailRequests.save(new com.javaboard.domain.maillog.MailRequest(
                com.javaboard.domain.maillog.MailRequestKind.VERIFY_EMAIL,
                com.javaboard.domain.maillog.MailRequestResult.SENDING, member, null, "192.0.2.10"));
        transactions.executeWithoutResult(status -> {
            var now = java.time.Instant.now();
            mailRequests.sent(sent.getId(), sent.getCreatedAt(), com.javaboard.domain.maillog.MailRequestResult.SENT, now);
            mailRequests.failed(failed.getId(), failed.getCreatedAt(), com.javaboard.domain.mail.MailFailure.RECIPIENT, 550, now);
            mailRequests.gaveUp(failed.getId(), failed.getCreatedAt(), com.javaboard.domain.maillog.MailRequestResult.FAILED, now);
        });
        try {
            page.navigate("/admin/dashboard");
            page.locator("nav[aria-label='관리자 메뉴'] a[href='/admin/mail-requests']").click();
            page.waitForURL("**/admin/mail-requests");
            assertThat(page.locator("#mail-requests-note")).containsText("되돌릴 수 없는 값");
            assertThat(page.locator(".mail-top-ip-row").first()).containsText("203.0.113.*");
            assertThat(page.locator(".mail-reason")).containsText("받는 주소 거절 (응답 550)");
            screenshot("admin-mail-requests");
            expectNoSidewaysScroll("admin-mail-requests");

            page.locator(".mail-top-ip-row").first().locator("a").click();
            page.waitForURL("**/admin/mail-requests?*field=ip*");
            assertThat(page.locator("#mail-requests-total")).hasText("요청 3회");

            page.locator("#mail-request-field").selectOption("email");
            page.locator("#mail-request-value").fill("Stranger@example.test");
            page.locator("#mail-requests-search button[type=submit]").click();
            page.waitForURL("**/admin/mail-requests");
            assertThat(page.locator("#mail-requests-total")).hasText("요청 4회");
            org.assertj.core.api.Assertions.assertThat(page.url()).doesNotContain("stranger");
        } finally {
            mailRequests.deleteAllInBatch();
        }
    }

    /** H2 has no partitions: the screen opens from the menu (super administrators) and says so. */
    @Test
    void theDbPartitionScreenOpensFromTheMenu() {
        page.navigate("/admin/dashboard");
        page.locator("nav[aria-label='관리자 메뉴'] a[href='/admin/partitions']").click();
        page.waitForURL("**/admin/partitions");
        assertThat(page.locator(".partition-empty")).isVisible();
        expectNoSidewaysScroll("admin-partitions");
    }

    /** The system status screen opens from the menu and lists this server's queues and scheduled jobs. */
    @Test
    void theSystemStatusScreenOpensFromTheMenu() {
        page.navigate("/admin/dashboard");
        page.locator("nav[aria-label='관리자 메뉴'] a[href='/admin/system-status']").click();
        page.waitForURL("**/admin/system-status");
        assertThat(page.locator(".status-queue").first()).isVisible();
        assertThat(page.locator(".status-job").first()).isVisible();
        expectNoSidewaysScroll("admin-system-status");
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
        page.locator("#board-submit").click();
        expectNotice("게시판 '인기 브라우저'을(를) 만들었습니다.");
        var boardId = jdbc.queryForObject("SELECT id FROM boards WHERE code = 'popular_browser'", Long.class);
        jdbc.update("INSERT INTO articles (board_id, thread_no, reply_path, is_notice, is_secret, title, content, "
                + "content_format, view_count, recommend_count, disrecommend_count, created_at, updated_at) "
                + "VALUES (?, 1, '', false, false, '브라우저 인기글', '본문', 'TEXT', 150, 0, 0, ?, ?)", boardId, now, now);

        page.locator("tr.board-row:has-text('popular_browser') .edit-board").click();
        board.locator("#board-setting-tabs [data-tab=list]").click();
        board.locator("input[name=popularEnabled]").check();
        page.locator("#board-submit").click();
        assertThat(page.locator("#board-errors")).containsText("인기글 추천 수나 조회 수를 하나 이상 입력하세요.");
        board.locator("input[name=popularMinViews]").fill("100");
        page.locator("#board-submit").click();
        expectNotice("게시판 '인기 브라우저'을(를) 수정했습니다.");
        assertThat(page.locator("tr.board-row:has-text('popular_browser') .popular-setting")).hasText("인기글 · 조회 100");

        page.locator("nav[aria-label='관리자 메뉴'] a[href='/admin/popular-articles']").click();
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
            page.locator("nav[aria-label='관리자 메뉴'] a[href='/admin/reports']").click();
            page.waitForURL("**/admin/reports");
            // The reports come before the settings of what members pick from.
            assertThat(page.locator("main section[aria-labelledby='list-title'] ~ #reasons-form")).hasCount(1);
            assertThat(page.locator("#reasons")).hasValue(java.util.regex.Pattern.compile("스팸·광고"));
            page.locator("#reasons").fill("가".repeat(51));
            page.locator("#reasons-form button[type=submit]").click();
            assertThat(page.locator("#reasons-errors")).containsText("50자 이하");

            page.locator("#reasons").fill(" 광고 \n광고\n기타\n허위 사실");
            page.locator("#reasons-form button[type=submit]").click();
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
    void theReportsScreenOpensTheBoardsAndTheMessageSettingThatTakeReports() {
        boardGroupRepository.save(new com.javaboard.domain.board.BoardGroup("report_place_group", "신고 그룹", 0, true));
        page.navigate("/admin/boards");
        page.locator("#open-create").click();
        var board = page.locator("#board-dialog");
        board.locator("input[name=code]").fill("report_place");
        board.locator("input[name=name]").fill("신고 받는 게시판");
        board.locator("#board-setting-tabs [data-tab=comments]").click();
        board.locator("input[name=useReport]").check();
        page.locator("#board-submit").click();
        expectNotice("게시판 '신고 받는 게시판'을(를) 만들었습니다.");

        page.navigate("/admin/reports");
        screenshot("admin-reports-places");
        page.locator(".report-place:has-text('신고 받는 게시판')").click();
        assertThat(page.locator("#board-title")).hasText("게시판 수정");
        assertThat(board.locator("input[name=code]")).hasValue("report_place");
        assertThat(board.locator("input[name=useReport]")).isVisible();
        board.locator("input[name=useReport]").uncheck();
        page.locator("#board-submit").click();
        expectNotice("게시판 '신고 받는 게시판'을(를) 수정했습니다.");
        // The page came back without the dialog.
        assertThat(board).isHidden();

        page.navigate("/admin/reports");
        assertThat(page.locator("#report-places")).not().containsText("신고 받는 게시판");
        page.locator(".report-place:has-text('받은 쪽지 신고')").click();
        assertThat(page.locator("#setting-dialog")).isVisible();
        assertThat(page.locator("#settingKey")).hasValue("report.messages");
        assertThat(page.locator("section.setting-group:visible")).hasAttribute("data-group-name", "신고·차단");
        page.locator("#setting-dialog [data-close]").click();
        page.reload();
        assertThat(page.locator("section.setting-group:visible")).hasAttribute("data-group-name", "신고·차단");
        assertThat(page.locator("#setting-dialog")).isHidden();
    }

    @Test
    void aReportStatusIsSavedForEveryReportOfItsPost() {
        jdbc.update("INSERT INTO board_reports (board_id, article_id, target_type, target_id, target_summary, reason, "
                + "created_at, status) VALUES (987001, 987002, 'ARTICLE', 987002, '브라우저 신고 글', '도배', ?, 'OPEN'), "
                + "(987001, 987002, 'ARTICLE', 987002, '브라우저 신고 글', '스팸·광고', ?, 'OPEN')",
                java.sql.Timestamp.from(java.time.Instant.now()), java.sql.Timestamp.from(java.time.Instant.now()));
        try {
            page.navigate("/admin/reports");
            var row = page.locator("tr.report-row:has-text('브라우저 신고 글')").first();
            assertThat(row.locator(".report-status")).hasText("미처리");
            assertThat(page.locator(".report-status-tab[data-status=OPEN]")).hasAttribute("aria-current", "page");
            row.locator(".report-status-select").selectOption("NO_ACTION");
            row.locator(".report-status-save").click();
            expectNotice("신고 2건을 '조치 불필요'(으)로 바꿨습니다.");
            assertThat(page.locator("#reports")).not().containsText("브라우저 신고 글");

            page.locator(".report-status-tab[data-status=NO_ACTION]").click();
            var handled = page.locator("tr.report-row:has-text('브라우저 신고 글')");
            assertThat(handled).hasCount(2);
            assertThat(handled.first().locator(".report-handled")).containsText(" · ");
            screenshot("admin-reports-handled");
            expectNoSidewaysScroll("admin-reports-handled");
        } finally {
            jdbc.update("DELETE FROM board_reports WHERE board_id = 987001");
        }
    }

    @Test
    void anIpRangeIsBlockedChangedAndRemovedThroughItsDialogs() {
        page.navigate("/admin/dashboard");
        page.locator("nav[aria-label='관리자 메뉴'] a[href='/admin/ip-blocks']").click();
        page.waitForURL("**/admin/ip-blocks");
        page.locator("#open-create").click();
        var dialog = page.locator("#block-dialog");
        dialog.locator("input[name=address]").fill("10.9.8.300");
        page.locator("#block-submit").click();
        assertThat(page.locator("#block-errors")).containsText("192.168.1.0/24처럼");
        dialog.locator("input[name=address]").fill("10.9.8.7 / 24");
        dialog.locator("input[name=reason]").fill("브라우저 테스트 봇");
        page.locator("#block-submit").click();
        expectNotice("IP 10.9.8.0/24 차단을 등록했습니다.");
        var row = page.locator("tr.ip-block-row:has-text('10.9.8.0/24')");
        assertThat(row).containsText("10.9.8.0 ~ 10.9.8.255");
        assertThat(row.locator(".block-status")).hasText("차단 중");
        screenshot("admin-ip-blocks");
        expectNoSidewaysScroll("admin-ip-blocks");

        row.locator(".edit-block").click();
        assertThat(dialog.locator("input[name=address]")).hasValue("10.9.8.0/24");
        dialog.locator("input[name=address]").fill("10.9.8.7");
        page.locator("#block-submit").click();
        expectNotice("IP 10.9.8.7/32 차단을 수정했습니다.");

        page.locator("tr.ip-block-row:has-text('10.9.8.7/32') .delete-block").click();
        page.locator("#delete-confirm").click();
        expectNotice("IP 10.9.8.7/32 차단을 풀었습니다.");
        assertThat(page.locator("tr.ip-block-row")).hasCount(0);
    }

    @Test
    void emailDomainsAreBlockedSeveralAtOnceChangedAndRemoved() {
        page.navigate("/admin/dashboard");
        page.locator("nav[aria-label='관리자 메뉴'] a[href='/admin/email-domain-blocks']").click();
        page.waitForURL("**/admin/email-domain-blocks");
        page.locator("#open-create").click();
        var dialog = page.locator("#block-dialog");
        dialog.locator("textarea[name=domains]").fill("browser-fake.com\nbad_domain");
        page.locator("#block-submit").click();
        assertThat(page.locator("#block-errors")).containsText("bad_domain");
        dialog.locator("textarea[name=domains]").fill("@browser-fake.com\nbrowser-temp.net");
        dialog.locator("input[name=reason]").fill("일회용");
        page.locator("#block-submit").click();
        expectNotice("도메인 2개(browser-fake.com, browser-temp.net)를 차단했습니다.");
        var row = page.locator("tr.email-domain-block-row:has-text('browser-fake.com')");
        assertThat(row.locator(".block-status")).hasText("차단 중");
        screenshot("admin-email-domain-blocks");
        expectNoSidewaysScroll("admin-email-domain-blocks");

        row.locator(".edit-block").click();
        assertThat(dialog.locator("textarea[name=domains]")).hasValue("browser-fake.com");
        dialog.locator("textarea[name=domains]").fill("browser-fake.org");
        page.locator("#block-submit").click();
        expectNotice("도메인 browser-fake.org 차단을 수정했습니다.");

        for (var domain : new String[]{"browser-fake.org", "browser-temp.net"}) {
            page.locator("tr.email-domain-block-row:has-text('" + domain + "') .delete-block").click();
            page.locator("#delete-confirm").click();
            expectNotice("도메인 " + domain + " 차단을 풀었습니다.");
        }
        assertThat(page.locator("tr.email-domain-block-row")).hasCount(0);
    }

    /**
     * 메일 설정: verification cannot be switched on before a mail server is set, a test mail shows what the server
     * answered (nothing listens on the saved port), and verification is switched on once the server is saved.
     */
    @Test
    void theMailServerIsSavedTestedAndVerificationSwitchedOn() {
        try {
            page.navigate("/admin/dashboard");
            page.locator("nav[aria-label='관리자 메뉴'] a[href='/admin/mail']").click();
            page.waitForURL("**/admin/mail");
            assertThat(page.locator("#mail-state")).hasText("발송 안 됨");
            var verification = page.locator("#verification-form");
            verification.locator("input[name=enabled]").check();
            verification.locator("button[type=submit]").click();
            assertThat(page.locator("#verification-errors")).containsText("메일 서버");

            var server = page.locator("#server-form");
            server.locator("input[name=host]").fill("127.0.0.1");
            server.locator("input[name=port]").fill("1");
            server.locator("input[name=security][value=NONE]").check();
            server.locator("input[name=from]").fill("Javaboard <no-reply@example.test>");
            server.locator("input[name=siteUrl]").fill("https://board.example.test");
            server.locator("button[type=submit]").click();
            expectNotice("메일 서버 설정을 저장했습니다.");
            assertThat(page.locator("#mail-state")).hasText("발송 가능");

            var test = page.locator("#test-form");
            test.locator("input[name=to]").fill("admin@example.test");
            test.locator("button[type=submit]").click();
            assertThat(page.locator("#test-errors")).containsText("메일을 보내지 못했습니다");

            verification.locator("input[name=enabled]").check();
            verification.locator("button[type=submit]").click();
            expectNotice("가입 이메일 인증 설정을 저장했습니다.");
            assertThat(verification.locator("input[name=enabled]")).isChecked();
            screenshot("admin-mail");
            expectNoSidewaysScroll("admin-mail");
        } finally {
            jdbc.update("UPDATE site_settings SET setting_value = 'false' WHERE setting_key = 'member.email_verification'");
            jdbc.update("UPDATE site_settings SET setting_value = '' WHERE setting_key IN "
                    + "('mail.host', 'mail.security', 'mail.from', 'mail.site_url')");
            jdbc.update("UPDATE site_settings SET setting_value = '0' WHERE setting_key = 'mail.port'");
        }
    }

    private java.util.stream.Stream<String> groupCodes() {
        return groupRepository.findAllByOrderBySortOrderAscIdAsc().stream().map(UserGroup::getCode);
    }

    @Test
    void bannersAreSetUpWithAnUploadedImageAndShownOnTheHomePage() {
        page.navigate("/admin/banner-groups");
        page.locator("#open-create").click();
        var group = page.locator("#group-dialog");
        group.locator("select[name=slot]").selectOption("HOME_TOP");
        group.locator("input[name=code]").fill("browser_banner");
        group.locator("input[name=name]").fill("브라우저 배너 그룹");
        page.locator("#group-submit").click();
        expectNotice("배너 그룹 '브라우저 배너 그룹'을(를) 등록했습니다.");

        page.navigate("/admin/banners");
        page.locator("#open-create").click();
        var dialog = page.locator("#banner-dialog");
        assertThat(dialog.locator("#image-fields")).isVisible();
        assertThat(dialog.locator("#adsense-fields")).isHidden();
        // Choosing AdSense shows only its two ids, and back.
        dialog.locator("input[name=type][value=ADSENSE]").check();
        assertThat(dialog.locator("#image-fields")).isHidden();
        assertThat(dialog.locator("input[name=adsenseClient]")).isVisible();
        dialog.locator("input[name=type][value=IMAGE]").check();

        dialog.locator("input[name=name]").fill("브라우저 배너");
        dialog.locator("input[name=imageUpload]").setInputFiles(new FilePayload("not-image.png", "image/png",
                "<svg/>".getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        assertThat(page.locator("#banner-errors")).containsText("PNG, JPEG, GIF, WebP 이미지만 올릴 수 있습니다.");
        dialog.locator("input[name=imageUpload]").setInputFiles(new FilePayload("banner.png", "image/png", ONE_PIXEL_PNG));
        assertThat(dialog.locator("#image-preview")).isVisible();
        assertThat(dialog.locator("input[name=imageFile]")).hasValue(java.util.regex.Pattern.compile("[0-9a-f]{32}\\.png"));
        dialog.locator("input[name=imageAlt]").fill("브라우저 배너 안내");
        dialog.locator("input[name=linkUrl]").fill("https://example.com/browser");
        screenshot("admin-banner-create");
        page.locator("#banner-submit").click();
        expectNotice("배너 '브라우저 배너'을(를) 등록했습니다.");
        var row = page.locator("tr.banner-row:has-text('브라우저 배너')");
        assertThat(row.locator(".showing-status")).hasText("게시 중");

        // Editing keeps the uploaded image.
        row.locator(".edit-banner").click();
        assertThat(dialog.locator("#image-preview")).isVisible();
        dialog.locator("input[name=sortOrder]").fill("3");
        page.locator("#banner-submit").click();
        expectNotice("배너 '브라우저 배너'을(를) 수정했습니다.");

        page.locator("#settings-form input[name=flushSeconds]").fill("2");
        page.locator("#settings-submit").click();
        assertThat(page.locator("#settings-errors")).containsText("통계 반영 주기는 5~3600초");
        page.locator("#settings-form input[name=flushSeconds]").fill("60");
        page.locator("#settings-submit").click();
        expectNotice("통계 반영 주기를 60초로 저장했습니다.");

        page.navigate("/");
        assertThat(page.locator(".site-slot[data-slot=HOME_TOP] img[alt='브라우저 배너 안내']")).isVisible();

        // The slot's mouse effect: chosen on the slots screen, it raises the banner under the mouse, and not for
        // people who ask for less motion.
        page.navigate("/admin/banner-slots");
        var effect = page.locator(".slot-hover[data-slot=HOME_TOP]");
        effect.selectOption("lift");
        expectNotice("홈 상단의 마우스 효과를 '떠오르기'(으)로 바꿨습니다.");
        page.navigate("/");
        var banner = page.locator(".site-slot[data-slot=HOME_TOP] a.slot-item");
        assertThat(banner).hasCSS("transform", "none");
        banner.hover();
        assertThat(banner).hasCSS("transform", "matrix(1, 0, 0, 1, 0, -4)");
        page.emulateMedia(new Page.EmulateMediaOptions().setReducedMotion(com.microsoft.playwright.options.ReducedMotion.REDUCE));
        assertThat(banner).hasCSS("transform", "none");
        page.emulateMedia(new Page.EmulateMediaOptions().setReducedMotion(com.microsoft.playwright.options.ReducedMotion.NO_PREFERENCE));
        page.navigate("/admin/banner-slots");
        effect.selectOption("none");
        expectNotice("홈 상단의 마우스 효과를 '없음'(으)로 바꿨습니다.");
        page.navigate("/admin/banner-stats");
        assertThat(page.locator("#banner-totals")).containsText("브라우저 배너");

        page.navigate("/admin/banners");
        page.locator("tr.banner-row:has-text('브라우저 배너') .delete-banner").click();
        page.locator("#delete-confirm").click();
        expectNotice("배너 '브라우저 배너'을(를) 삭제했습니다.");
        page.navigate("/admin/banner-groups");
        page.locator("tr.banner-group-row:has-text('browser_banner') .delete-group").click();
        page.locator("#delete-confirm").click();
        expectNotice("배너 그룹 '브라우저 배너 그룹'을(를) 삭제했습니다.");
    }

    @Test
    void aPopupIsWrittenWithTheEditorAndOpensAsALayerUntilHiddenForToday() {
        page.navigate("/admin/popups");
        page.locator("#open-create").click();
        var form = page.locator("#popup-form");
        form.locator("input[name=name]").fill("브라우저 팝업");
        assertThat(page.locator("#rich-fields")).isHidden();
        form.locator("input[name=contentFormat][value=RICH]").check();
        assertThat(page.locator("#text-fields")).isHidden();
        page.locator("#rich-fields .ProseMirror").click();
        page.keyboard().type("브라우저 팝업 본문");
        form.locator("input[name=positionTop]").fill("30");
        form.locator("input[name=positionLeft]").fill("40");
        form.locator("input[name=backgroundUpload]").setInputFiles(new FilePayload("bg.png", "image/png", ONE_PIXEL_PNG));
        assertThat(page.locator("#background-preview")).isVisible();
        screenshot("admin-popup-create");
        page.locator("#popup-submit").click();
        expectNotice("팝업 '브라우저 팝업'을(를) 등록했습니다.");
        assertThat(page.locator("tr.popup-row:has-text('브라우저 팝업') .showing-status")).hasText("게시 중");

        page.navigate("/");
        var layer = page.locator("dialog.site-popup:has-text('브라우저 팝업 본문')");
        assertThat(layer).isVisible();
        assertThat(layer).hasCSS("top", "30px");
        assertThat(layer).hasCSS("left", "40px");
        assertThat(layer).hasCSS("width", "400px");
        assertThat(layer.locator(".popup-close")).isFocused();
        screenshot("site-popup-layer");
        layer.locator(".popup-hide").check();
        layer.locator(".popup-close").click();
        assertThat(layer).isHidden();
        page.reload();
        assertThat(page.locator("dialog.site-popup:has-text('브라우저 팝업 본문')")).isHidden();

        page.navigate("/admin/popups");
        page.locator("tr.popup-row:has-text('브라우저 팝업') .delete-popup").click();
        page.locator("#delete-confirm").click();
        expectNotice("팝업 '브라우저 팝업'을(를) 삭제했습니다.");
    }

    @Test
    void theMarketingConsentReminderIsPreviewedBeforeItIsSaved() {
        page.navigate("/admin/marketing");
        var form = page.locator("#notice-form");
        form.locator("input[name=subject]").fill("미리 보는 제목");
        page.locator("#notice-preview").click();
        var preview = page.locator("#notice-preview-dialog");
        assertThat(preview).containsText("사이트에서 보낸 안내입니다.");
        assertThat(preview.locator(".notice-preview-subject")).hasText(new String[]{"미리 보는 제목", "미리 보는 제목"});
        assertThat(page.locator("#notice-preview-body")).containsText("받는 방법: 알림, 쪽지");
        screenshot("admin-consent-notice-preview");
        preview.locator("[data-close]").click();
        assertThat(preview).isHidden();

        form.locator("textarea[name=body]").fill("날짜 없는 본문");
        page.locator("#notice-preview").click();
        assertThat(page.locator("#notice-errors")).containsText("{동의날짜}");
        assertThat(preview).isHidden();
        page.reload();
        assertThat(form.locator("input[name=subject]")).not().hasValue("미리 보는 제목");
    }

    @Test
    void aMarketingMailingIsWrittenWithTheEditorQueuedAndCanceled() {
        jdbc.update("UPDATE site_settings SET setting_value = 'true' WHERE setting_key = 'policy.marketing.enabled'");
        page.navigate("/admin/marketing/new");
        var form = page.locator("#marketing-form");
        assertThat(form.locator("input[name=channel][value=EMAIL]")).isDisabled();
        assertThat(form.locator("input[name=channel][value=SMS]")).isDisabled();
        assertThat(page.locator("#sender-field")).isVisible();
        assertThat(page.locator("#sender-field")).containsText("사이트 이름");
        form.locator("input[name=channel][value=NOTIFICATION]").check();
        assertThat(page.locator("#sender-field")).isHidden();
        assertThat(page.locator("#level-field")).isHidden();
        form.locator("input[name=audience][value=LEVEL]").check();
        assertThat(page.locator("#level-field")).isVisible();
        form.locator("input[name=title]").fill("브라우저 소식");
        page.locator("#marketing-form .ProseMirror").click();
        page.keyboard().type("브라우저 소식 본문");
        form.locator("input[name=sendAt]").fill("2099-01-01T09:00");
        screenshot("admin-marketing-create");
        page.locator("#marketing-submit").click();
        expectNotice("'브라우저 소식' 발송을 예약했습니다.");
        var row = page.locator("tr.campaign-row:has-text('브라우저 소식')");
        assertThat(row.locator(".campaign-status")).hasText("예약");

        page.locator("#footer-form textarea[name=footer]").fill("브라우저 공통 문구");
        page.locator("#footer-submit").click();
        expectNotice("공통 아래 문구를 저장했습니다.");
        assertThat(page.locator("#footer-form textarea[name=footer]")).hasValue("브라우저 공통 문구");
        screenshot("admin-marketing");

        var notice = page.locator("#notice-form");
        notice.locator("textarea[name=body]").fill("날짜 없는 안내");
        page.locator("#notice-submit").click();
        assertThat(page.locator("#notice-errors")).isVisible();
        notice.locator("textarea[name=body]").fill(com.javaboard.service.marketing.MarketingConsentNotice.DEFAULT_BODY);
        page.locator("#notice-submit").click();
        expectNotice("마케팅 동의 2년 안내를 저장했습니다.");
        notice.scrollIntoViewIfNeeded();
        screenshot("admin-marketing-consent-notice");

        row.locator(".cancel-campaign").click();
        page.locator("#cancel-confirm").click();
        expectNotice("'브라우저 소식' 발송을 취소했습니다.");
        assertThat(row.locator(".campaign-status")).hasText("취소");
        page.locator("#footer-form textarea[name=footer]").fill(com.javaboard.service.marketing.MarketingFooter.DEFAULT);
        page.locator("#footer-submit").click();
        expectNotice("공통 아래 문구를 저장했습니다.");
    }

    @Test
    void aNoticeShowsOnlyItsWaysAndALastDay() {
        page.navigate("/admin/marketing/new");
        var form = page.locator("#marketing-form");
        assertThat(page.locator("#expires-field")).isHidden();
        assertThat(page.locator("#notice-hint")).isHidden();
        assertThat(page.locator("#footer-note")).isVisible();
        form.locator("input[name=kind][value=NOTICE]").check();
        assertThat(page.locator("#expires-field")).isVisible();
        assertThat(page.locator("#notice-hint")).isVisible();
        assertThat(page.locator("#footer-note")).isHidden();
        assertThat(form.locator("input[name=channel][value=EMAIL]")).isHidden();
        assertThat(form.locator("input[name=channel][value=MESSAGE]")).isVisible();
        assertThat(form.locator("input[name=channel][value=NOTIFICATION]")).isVisible();
        form.locator("input[name=title]").fill("[공지] 1월 5일 새벽 2시~4시 서버 점검 안내");
        page.locator("#marketing-form .ProseMirror").click();
        page.keyboard().type("서버 점검으로 1월 5일 새벽 2시부터 4시까지 사이트를 쓸 수 없습니다.");
        form.locator("input[name=sendAt]").fill("2099-01-01T09:00");
        form.locator("input[name=expiresOn]").fill("2099-01-30");
        screenshot("admin-notice-create");
        page.locator("#marketing-submit").click();
        expectNotice("'[공지] 1월 5일 새벽 2시~4시 서버 점검 안내' 발송을 예약했습니다.");
        var row = page.locator("tr.campaign-row:has-text('서버 점검 안내')");
        assertThat(row.locator(".campaign-kind")).hasText("공지");
        assertThat(row.locator(".campaign-expires")).hasText("~ 2099-01-30까지");
        screenshot("admin-notice-list");
        row.locator(".cancel-campaign").click();
        page.locator("#cancel-confirm").click();
        assertThat(row.locator(".campaign-status")).hasText("취소");
    }

    private void expectNotice(String message) {
        assertThat(page.locator("#admin-notice")).isVisible();
        assertThat(page.locator("#admin-notice-text")).hasText(message);
    }

    private Locator groupRow(String code) {
        return page.locator("tr.group-row:has(.group-code:text-is('" + code + "'))");
    }

    /** The member's row, by id: the lists show usernames masked. */
    private Locator memberRow(String username) {
        return page.locator("tr.member-row[data-id='" + userRepository.findByUsername(username).orElseThrow().getId() + "']");
    }

    private Locator adminRow(String username) {
        return page.locator("tr.admin-user-row:has(.username:text-is('" + username + "'))");
    }
}
