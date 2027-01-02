package com.javaboard.browser;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.audit.AuditOrigin;
import com.javaboard.domain.audit.SecurityAuditLog;
import com.javaboard.repository.audit.SecurityAuditLogRepository;
import com.javaboard.repository.maillog.MailRequestRepository;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.analytics.UserAgentAddressCounter;
import com.javaboard.service.analytics.UserAgentCounter;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.javaboard.service.wordfilter.WordFilterList;
import com.javaboard.support.BrowserTest;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/** Blocks (addresses, email domains, crawlers, words), the logs and the statistics. */
@BrowserTest
class AdminBlocksAndLogsBrowserTest extends AdminBrowserTestSupport {

    @Autowired
    private SettingCache settingCache;

    @Autowired
    private UserAgentCounter agents;

    @Autowired
    private UserAgentAddressCounter agentAddresses;

    @Autowired
    private MailRequestRepository mailRequests;

    @Autowired
    private TransactionTemplate transactions;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private SecurityAuditLogRepository securityLogs;

    @Autowired
    private SiteSettingRepository settingRepository;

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
        assertThat(lines.locator("dt")).hasText(new String[]{"작업 코드", "주소", "User-Agent", "상세"});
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

    /** A reason is pressed or typed; the one in the box is marked, and pressed again it goes. */
    @Test
    void aReasonForAnIpBlockIsPressedOrTyped() {
        page.navigate("/admin/ip-blocks");
        page.locator("#open-create").click();
        var reason = page.locator("#block-reason");
        var robot = page.locator("#block-reasons button", new Page.LocatorOptions().setHasText("수집 봇"));
        robot.click();
        assertThat(reason).hasValue("수집 봇");
        assertThat(robot).hasAttribute("aria-pressed", "true");
        screenshot("admin-ip-block-reasons");
        robot.click();
        assertThat(reason).hasValue("");
        reason.fill("우리끼리 쓰는 사유");
        page.locator("#block-address").fill("198.18.7.0/24");
        page.locator("#block-submit").click();
        assertThat(page.locator("#block-dialog")).isHidden();

        // What was typed is not offered by itself but once it is in the list; taken out again, the block keeps it.
        assertThat(page.locator("#block-reasons")).not().containsText("우리끼리");
        reasons("수집 봇\n우리끼리 쓰는 사유");
        var row = page.locator(".ip-block-row", new Page.LocatorOptions().setHasText("198.18.7.0/24"));
        row.locator(".edit-block").click();
        assertThat(page.locator("#block-reasons [aria-pressed=true]")).hasText("우리끼리 쓰는 사유");
        page.setViewportSize(390, 900);
        expectNoSidewaysScroll("admin-ip-block-reasons-390");
        page.locator("#block-dialog [data-close]").first().click();
        page.setViewportSize(1440, 900);
        reasons("데이터센터\n수집 봇\n공격 시도\n광고 글");
        assertThat(row).containsText("우리끼리 쓰는 사유");
        row.locator(".delete-block").click();
        page.locator("#delete-confirm").click();
        assertThat(row).hasCount(0);
    }

    private void reasons(String lines) {
        page.locator("#open-reasons").click();
        page.locator("#reasons-list").fill(lines);
        screenshot("admin-ip-block-reason-list");
        page.locator("#reasons-submit").click();
        assertThat(page.locator("#reasons-dialog")).isHidden();
        assertThat(page.locator("#open-reasons")).hasText("차단 사유 (" + lines.lines().count() + ")");
    }

    /** What a screen is for stands behind the question mark by its title, in a small box over the page: the list stays put. */
    @Test
    void theQuestionMarkByTheTitleShowsAndHidesWhatTheScreenIsFor() {
        for (var width : new int[]{1440, 390}) {
            page.setViewportSize(width, 900);
            page.navigate("/admin/mail-requests");
            var head = page.locator(".admin-head");
            var note = head.locator(".admin-head-note");
            var ask = head.locator(".opt-ask");
            var list = page.locator(".admin-card").first();
            var listTop = list.boundingBox().y;
            assertThat(note).isHidden();
            ask.click();
            assertThat(note).isVisible();
            assertThat(ask).hasAttribute("aria-expanded", "true");
            assertThat(list.boundingBox().y).as("the list at " + width).isEqualTo(listTop);
            page.waitForFunction("() => document.querySelector('.admin-head-note').style.getPropertyValue('--ask-top')");
            assertThat(note.boundingBox().x).isNotNegative();
            assertThat(note.boundingBox().x + note.boundingBox().width).as("inside the window at " + width).isLessThanOrEqualTo(width);
            assertThat(note.boundingBox().y).as("below the title at " + width)
                    .isGreaterThan(head.locator("h1").boundingBox().y + head.locator("h1").boundingBox().height);
            assertThat(note.locator("a")).hasAttribute("href", "/admin/settings#setting-log.mail_request_retention_months");
            expectNoSidewaysScroll("admin-head-note-" + width);
            ask.click();
            assertThat(note).isHidden();
            assertThat(ask).hasAttribute("aria-expanded", "false");
            ask.click();
            page.keyboard().press("Escape");
            assertThat(note).isHidden();
            ask.click();
            page.locator("h1").click(); // Anywhere else.
            assertThat(note).isHidden();
        }
    }

    /** On a computer the search stands in one line on top of the list, with the count at its right end. */
    @Test
    void aListIsSearchedInOneLineOnTopOfIt() {
        page.setViewportSize(1440, 900);
        page.navigate("/admin/security-logs");
        var line = page.locator(".admin-find");
        var button = line.locator("button[type=submit]");
        var count = line.locator(".admin-count").boundingBox();
        assertThat(button).hasText("찾기");
        assertThat(Math.abs(line.locator("input[name=from]").boundingBox().y - button.boundingBox().y)).as("one line").isLessThan(4);
        assertThat(count.y).isBetween(button.boundingBox().y, button.boundingBox().y + button.boundingBox().height);
        assertThat(line.boundingBox().x + line.boundingBox().width - count.x - count.width).as("the count at the right end").isBetween(0.0, 32.0);
    }

    /** Also at the narrowest an admin screen gets, with every condition a screen can have. */
    @ParameterizedTest
    @ValueSource(strings = {"security-logs", "security-logs?hours=24&q=a", "audit-logs", "member-audit-logs?hours=24", "board-audit-logs",
            "error-logs", "mail-requests", "mail-request-stats", "rate-limits", "attachment-downloads", "slow-queries", "members", "points", "mcp/written",
            "agent-search", "agent-search?q=a"})
    void theSearchButtonStaysOnTheLineOfItsBoxes(String screen) {
        page.setViewportSize(1264, 900);
        page.navigate("/admin/" + screen);
        var line = page.locator(".admin-find:has(button[type=submit])").first();
        var middles = line.locator("select:visible, input:visible, button[type=submit], .admin-count").all().stream()
                .map(Locator::boundingBox).map(box -> box.y + box.height / 2).toList();
        assertThat(middles).hasSizeGreaterThan(1).allSatisfy(middle -> assertThat(middle).isCloseTo(middles.getFirst(), within(4.0)));
        expectNoSidewaysScroll("admin-find-" + screen.replaceAll("\\W+", "-"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"rate-limits", "attack-logs"})
    void addressBlocksOpenInANewTabAndLeaveTheSearchHere(String screen) {
        page.navigate("/admin/" + screen + "?from=2026-01-02&to=2026-01-03");
        var blocks = page.waitForPopup(() -> page.locator(".admin-head-tools a[href='/admin/ip-blocks']").click());
        blocks.waitForLoadState();
        assertThat(blocks.locator("h1")).hasText("IP 차단");
        blocks.close();
        assertThat(page.locator("h1")).hasText(screen.equals("rate-limits") ? "스로틀링" : "공격 시도");
        assertThat(page.locator("input[name=from]")).hasValue("2026-01-02");
        screenshot("admin-" + screen + "-ip-blocks-link");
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

    /** One press names the member in all their rows; an address that was not opened keeps its row's button. */
    @Test
    void personalInfoOfAMemberOpensAllTheirRows() {
        var member = userRepository.save(new com.javaboard.domain.member.User("logrows-member", "x"));
        for (var ip : new String[]{"203.0.113.41", "203.0.113.41", "198.51.100.42"}) {
            securityLogs.save(new SecurityAuditLog(member, AuditAction.LOGIN_SUCCESS, "/login", true, new AuditOrigin(ip, null), null));
        }
        page.navigate("/admin/security-logs?member=" + member.getId());
        var names = page.locator(".audit-row [data-personal=username]");
        assertThat(names).hasText(new String[]{"lo************", "lo************", "lo************"});
        page.locator(".audit-row:has([data-personal=ip]:text-is('203.0.113.*')) .reveal-personal").first().click();
        var whole = new String[]{"logrows-member", "logrows-member", "logrows-member"};
        assertThat(names).hasText(whole);
        assertThat(page.locator(".reveal-personal")).hasCount(1);
        assertThat(page.locator(".audit-row:has(.reveal-personal) [data-personal=ip]")).hasText("198.51.100.*");
        screenshot("admin-security-log-same-member");
        page.reload();
        assertThat(names).hasText(whole);
        assertThat(page.locator(".reveal-personal")).hasCount(1);
    }

    @Test
    void anAddressThatKeepsAskingForPagesThatDoNotExistIsBlockedFromTheErrorRecords() {
        var day = java.time.LocalDate.now(java.time.ZoneId.of("Asia/Seoul"));
        jdbcTemplate.update("INSERT INTO not_found_logs (ip_address, seen_on, status, admin_area, hit_count, last_path, first_seen_at, last_seen_at) "
                + "VALUES ('203.0.113.99', ?, 404, TRUE, 640, '/admin/phpmyadmin', ?, ?)", day, day.atStartOfDay(), day.atStartOfDay());
        try {
            page.navigate("/admin/error-logs");
            assertThat(page.locator("nav[aria-label='기록 종류'] a[aria-current=page]")).hasText("서버 오류 (500)");
            page.locator("nav[aria-label='기록 종류'] a").getByText("관리자 404").click();
            // Another period keeps the list.
            page.locator("input[name=from]").fill(day.minusDays(30).toString());
            page.locator(".admin-filter button[type=submit]").click();
            page.waitForURL("**/admin/error-logs?*from=" + day.minusDays(30) + "*");
            assertThat(page.locator("nav[aria-label='기록 종류'] a[aria-current=page]")).hasText("관리자 404");
            // The address is masked, also where it is asked about; the row tells the server which one is meant.
            var row = page.locator(".address-row", new Page.LocatorOptions().setHasText("203.0.113.*"));
            assertThat(row.locator(".address-hits")).hasText("640");
            screenshot("admin-not-found");
            row.locator(".block-address").click();
            assertThat(page.locator("#block-name")).hasText("203.0.113.*");
            page.locator("#block-confirm").click();
            expectNotice("203.0.113.*을 차단했습니다.");
            assertThat(row.locator(".address-blocked")).hasText("차단됨");
            var check = row.locator(".address-check a");
            assertThat(check).isHidden();
            row.locator(".reveal-personal").click();
            assertThat(page.locator(".address-ip:has-text('203.0.113.99')")).hasCount(1);
            // Opened, the address can be looked up at AbuseIPDB, and still can once the page is loaded again.
            row = page.locator(".address-row", new Page.LocatorOptions().setHasText("203.0.113.99"));
            check = row.locator(".address-check a");
            assertThat(check).isVisible();
            assertThat(check).hasAttribute("href", "https://www.abuseipdb.com/check/203.0.113.99");
            page.reload();
            assertThat(check).isVisible();
            assertThat(check).hasAttribute("href", "https://www.abuseipdb.com/check/203.0.113.99");
        } finally {
            jdbcTemplate.update("DELETE FROM access_blocks WHERE block_value LIKE '203.0.113.99%'");
            jdbcTemplate.update("DELETE FROM not_found_logs WHERE ip_address = '203.0.113.99'");
        }
    }

    @Test
    void aRareBrowserIsFoundAndItsAddressesOpenAndClose() {
        var agent = "Mozilla/4.0 (compatible; MSIE 5.5; Windows 95; uaip)";
        for (var ip : new String[]{"203.0.113.81", "203.0.113.81", "198.51.100.81"}) {
            agents.count(agent, false);
            agentAddresses.count(agent, ip, false);
        }
        agents.flush();
        agentAddresses.flush();
        page.navigate("/admin/agent-search");
        assertThat(page.locator(".agent-row").first()).isInViewport();
        page.locator("button[name=old]").click();
        page.locator(".agent-name").getByText(agent).click();
        page.waitForURL("**/admin/agent-search/*");
        assertThat(page.locator("#agent-ips")).containsText("2개, 대역 2곳");
        var toggles = page.locator(".range-toggle");
        assertThat(page.locator("#range-0")).isVisible();
        assertThat(page.locator("#range-1")).isHidden();
        toggles.nth(1).click();
        assertThat(page.locator("#range-1")).isVisible();
        assertThat(toggles.nth(1)).hasText("접기");
        page.locator("#range-1 .reveal-personal").click();
        assertThat(page.locator("#range-1 .record-ip")).hasText("198.51.100.81");
        screenshot("admin-agent-addresses");
        toggles.nth(1).click();
        assertThat(page.locator("#range-1")).isHidden();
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
        page.locator("#settings-bar [type=reset]").click();
        assertThat(rules).hasValue("");
        assertThat(page.locator("#rule-count")).hasText("0");
    }

    @Test
    void bannedWordsAreSavedTogetherAndShownAsStored() {
        try {
            page.navigate("/admin/dashboard");
            openFromMenu("word-filter");
            page.waitForURL("**/admin/word-filter");
            assertThat(page.locator("#words-nickname")).hasValue(java.util.regex.Pattern.compile("관리자"));

            page.locator("#words-content").fill("정상\n!!!");
            page.locator("#settings-submit").click();
            assertThat(page.locator("#settings-errors")).containsText("글자나 숫자가 없는 단어");

            page.locator("#words-content").fill(" 병신 \n병 신, 지랄");
            assertThat(page.locator(".word-count[data-for='content']")).hasText("3");
            page.locator("#settings-submit").click();
            expectNotice("금지어를 저장했습니다.");
            assertThat(page.locator("#words-content")).hasValue("병신\n지랄");
            assertThat(page.locator(".word-count[data-for='content']")).hasText("2");
            assertThat(page.locator("#settings-errors")).isHidden();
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
        openFromMenu("visit-stats");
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
        openFromMenu("search-stats");
        page.waitForURL("**/admin/search-stats");
        assertThat(page.locator("#search-stats-note")).containsText("쪽지함에서 찾은 것은 남기지 않습니다");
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
            mailRequests.gaveUp(failed.getId(), failed.getCreatedAt(), com.javaboard.domain.maillog.MailRequestResult.FAILED, "trash.example", now);
        });
        try {
            page.navigate("/admin/dashboard");
            openFromMenu("mail-request-stats");
            page.waitForURL("**/admin/mail-request-stats");
            assertThat(page.locator("#mail-stats-note")).containsText("요청한 횟수");
            assertThat(page.locator(".mail-top-ip-row").first()).containsText("203.0.113.*");
            screenshot("admin-mail-request-stats");
            expectNoSidewaysScroll("admin-mail-request-stats");
            followNewTab(page.locator(".mail-top-ip-row").first().locator("a[href*='field=ip']"));
            page.waitForURL("**/admin/mail-requests?*field=ip*");
            assertThat(page.locator("#mail-requests-total")).hasText("총 3건");

            page.locator("#mail-request-field").selectOption("email");
            page.locator("#mail-request-value").fill("Stranger@example.test");
            page.locator("#mail-requests-search button[type=submit]").click();
            page.waitForURL("**/admin/mail-requests?*field=email*");
            assertThat(page.locator("#mail-requests-total")).hasText("총 4건");
            org.assertj.core.api.Assertions.assertThat(page.url()).doesNotContain("tranger");

            openFromMenu("mail-requests");
            page.waitForURL("**/admin/mail-requests");
            assertThat(page.locator("#mail-requests-total")).hasText("총 1건");
            assertThat(page.locator(".mail-reason")).containsText("받는 주소 거절 (응답 550)");
            screenshot("admin-mail-requests");
            expectNoSidewaysScroll("admin-mail-requests");
            page.locator(".block-domain").click();
            assertThat(page.locator("#block-dialog")).containsText("trash.example을 차단할까요?");
            assertThat(page.locator("#block-members")).hasText("0명");
            page.locator("#block-confirm").click();
            assertThat(page.locator(".domain-blocked")).hasText("차단됨");
            page.navigate("/admin/email-domain-blocks");
            assertThat(page.locator("tr", new Page.LocatorOptions().setHasText("trash.example"))).containsText("보내지 못한 메일: 받는 주소 거절");
        } finally {
            mailRequests.deleteAllInBatch();
            jdbcTemplate.update("DELETE FROM access_blocks WHERE block_value = 'trash.example'");
        }
    }

    @Test
    void anIpRangeIsBlockedChangedAndRemovedThroughItsDialogs() {
        page.navigate("/admin/dashboard");
        openFromMenu("ip-blocks");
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
        openFromMenu("email-domain-blocks");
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
}
