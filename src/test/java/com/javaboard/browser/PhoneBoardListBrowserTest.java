package com.javaboard.browser;

import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardGroup;
import com.javaboard.domain.board.BoardSettings;
import com.javaboard.domain.board.DeletedCommentDisplay;
import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclPolicy;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.service.board.ArticleFlagsChangedEvent;
import com.javaboard.support.BrowserTest;
import com.javaboard.support.BrowserTestSupport;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.assertions.LocatorAssertions;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * A board's list on a phone and an upright tablet in headless Chromium (user decisions 2026-12-25, 27 and 28): on a phone
 * the rows look like the home page's newest posts with the count of comments at their end, on a tablet all are as high as
 * the next, and what stands after a title is never cut off with it; the head is one line of the name, the count, 검색 and
 * 글쓰기, and with the search the description unfolds, the notices are hidden and only the posts with a picture show; the
 * page links and a post's buttons take one line; "목록" comes back to the post that was read. A wide screen keeps its
 * words and its notices. Usernames start with "browser-phone-".
 */
@BrowserTest
class PhoneBoardListBrowserTest extends BrowserTestSupport {

    private static final String READER = "browser-phone-reader";
    private static final String PASSWORD = "Br0wser!phone";
    private static final String TALK = "/boards/bpl_talk";
    private static final String NEWS = "/boards/bpl_news";
    private static final String LONG = "서버실을 옮기면서 케이블을 모두 새로 깔았는데 생각보다 오래 걸렸고 비용도 많이 들어서 정리해 둡니다";

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private ApplicationEventPublisher events;

    private Board talk;
    private User writer;
    /** The posts of {@link #TALK}, oldest first. */
    private final List<Long> posts = new ArrayList<>();

    @BeforeAll
    void seed() {
        var reader = members().member(READER, PASSWORD, "폰으로읽는이");
        writer = members().member("browser-phone-writer", null, "아빠는서버관리중입니다");
        long shared = transactionTemplate.execute(status -> {
            var group = group("bpl_group", "폰 목록 그룹");
            talk = board(group, "bpl_talk", "자유롭게 이야기하는 곳입니다. 거래 글은 중고장터에 올려 주세요.", 20);
            for (int i = 1; i <= 12; i++) {
                posts.add(post(talk, i + "번째 이야기", false));
            }
            for (var title : List.of("표시 많은 글: " + LONG, "표시많은글" + "긴낱말".repeat(30), "표시 없는 글: " + LONG, "짧은 글")) {
                posts.add(post(talk, title, false));
            }
            post(talk, "짧은 공지", true);
            post(talk, "긴 공지: " + LONG, true);
            var news = board(group, "bpl_news", null, 20);
            post(news, "소식 하나", false);
            var pages = board(group, "bpl_pages", null, 3);
            for (int i = 1; i <= 36; i++) {
                post(pages, "여러 쪽 글 " + i, false);
            }
            var pictures = board(group, "bpl_pics", null, 20);
            for (var title : List.of("짧은 사진", "표시 많은 사진: " + LONG, "두 줄에 걸치는 조금 긴 사진 제목")) {
                post(pictures, title, false);
            }
            var alone = board(group("bpl_single", "폰 혼자 그룹"), "bpl_alone", "그룹에 하나뿐인 게시판입니다.", 20);
            post(alone, "혼자 있는 이야기", false);
            post(alone, "혼자 있는 공지", true);
            return post(news, "그룹 모두에게 알립니다", true);
        });
        jdbcTemplate.update("UPDATE boards SET photo_filter = true, use_scrap = true, use_report = true WHERE code IN ('bpl_talk', 'bpl_alone')");
        jdbcTemplate.update("UPDATE boards SET skin = 'gallery' WHERE code = 'bpl_pics'");
        jdbcTemplate.update("UPDATE articles SET comment_count = 128, is_secret = true WHERE title LIKE '표시%많은%'");
        jdbcTemplate.update("UPDATE articles SET created_at = DATEADD('DAY', -30, created_at) WHERE title LIKE '표시 없는 글%'");
        jdbcTemplate.update("UPDATE articles SET has_photo = true WHERE title = '짧은 글'");
        jdbcTemplate.update("UPDATE articles SET notice_scope = 'GROUP', notice_by_id = ? WHERE id = ?", reader.getId(), shared);
        events.publishEvent(new ArticleFlagsChangedEvent(talk.getId(), shared));
    }

    private BoardGroup group(String code, String name) {
        var group = new BoardGroup(code, name, 0, true);
        entityManager.persist(group);
        for (var rule : Map.of(AclPermission.LIST, "1", AclPermission.READ, "1", AclPermission.WRITE, "2",
                AclPermission.REPLY, "2", AclPermission.COMMENT, "2").entrySet()) {
            entityManager.persist(AclPolicy.allow("BOARD_GROUP", String.valueOf(group.getId()), rule.getKey(),
                    AclSubjectType.LEVEL, rule.getValue()));
        }
        return group;
    }

    private Board board(BoardGroup group, String code, String description, int pageSize) {
        var board = new Board(group, code, new BoardSettings("폰 " + code.substring(4), description, pageSize,
                DeletedCommentDisplay.SHOW_TEXT, 0, true));
        entityManager.persist(board);
        return board;
    }

    private long post(Board board, String title, boolean notice) {
        var article = Article.post(board, writer, title, "본문입니다.", notice);
        entityManager.persist(article);
        article.startThread();
        return article.getId();
    }

    private void openPhone(int width) {
        openPage(new Browser.NewContextOptions().setViewportSize(width, 740).setIsMobile(true).setHasTouch(true));
    }

    private void openDesktop() {
        openPage(new Browser.NewContextOptions().setViewportSize(1280, 800));
    }

    private Locator notices() {
        return page.locator(".notice-row:visible");
    }

    /** 검색 or 글쓰기 at the end of the logo's line. */
    private Locator tool(String name) {
        return page.locator(".top-tools .top-tool[aria-label='" + name + "']");
    }

    private Locator horn() {
        return page.locator(".notice-toggle");
    }

    /** How far the feet of the post count's figures are below those of the board's name (px). */
    private static final String BELOW_THE_NAME = """
            head => {
                const foot = words => {
                    const mark = words.appendChild(document.createElement("i"));
                    mark.style.display = "inline-block";
                    const {bottom} = mark.getBoundingClientRect();
                    mark.remove();
                    return bottom;
                };
                return foot(head.querySelector(".board-total > :last-child")) - foot(head.querySelector(".board-list-name > a"));
            }""";

    private static double middle(Locator element) {
        var box = element.boundingBox();
        return box.y + box.height / 2;
    }

    /** The visible ones stand on one line. */
    private static void expectOneLine(String name, Locator elements) {
        var middles = elements.all().stream().filter(Locator::isVisible).map(PhoneBoardListBrowserTest::middle).toList();
        assertThat(middles).as(name).hasSizeGreaterThan(1)
                .allSatisfy(each -> assertThat(each).isCloseTo(middles.getFirst(), within(2.0)));
    }

    @ParameterizedTest
    @ValueSource(ints = {320, 360, 412, 820})
    @SuppressWarnings("unchecked")
    void theRowsAreAsHighAsTheyShouldBeAndTheMarksAfterATitleStay(int width) {
        openPhone(width);
        for (var list : List.of(TALK, "/boards/bpl_pics")) {
            page.navigate(list);
            var name = list + " " + width;
            screenshot("phone-list" + list.substring(list.lastIndexOf('_')) + "-" + width);
            expectNoSidewaysScroll(name);
            var rows = (List<Map<String, Object>>) page.evaluate("""
                    () => [...document.querySelectorAll(".article-row")].map(row => {
                        const line = row.querySelector(".title-line"), room = line.getBoundingClientRect();
                        const phone = innerWidth < 768;
                        const marks = [...row.querySelectorAll(phone ? ".comment-mark" : ".comment-mark, .fresh-mark")]
                            .map(mark => mark.getBoundingClientRect()).filter(mark => mark.width > 0);
                        const end = phone ? row.getBoundingClientRect().right : room.right + 1;
                        return {
                            notice: row.matches(".notice-row"), card: row.matches(".gallery-card"), title: row.querySelector(".post-title").textContent,
                            height: (row.querySelector(".gallery-text") ?? row.firstElementChild).getBoundingClientRect().height,
                            marks: marks.length, sign: !!row.querySelector(".title-notice")?.getClientRects().length,
                            seen: marks.every(mark => mark.bottom <= room.bottom + 1 && mark.right <= end)
                        };
                    })""");
            // The cards of a picture board, and every row on a tablet; a phone's are as high as their titles need.
            for (var card : width < 768 ? List.of(true) : List.of(false, true)) {
                var heights = rows.stream().filter(row -> row.get("card").equals(card))
                        .map(row -> ((Number) row.get("height")).doubleValue()).toList();
                assertThat(heights).as(name).allSatisfy(height -> assertThat(height).isCloseTo(heights.getFirst(), within(0.6)));
            }
            assertThat(rows).as(name).filteredOn(row -> row.get("title").toString().startsWith("표시") && !row.get("marks").equals(0))
                    .isNotEmpty().allSatisfy(row -> assertThat(row).containsEntry("marks", width < 768 ? 1 : 2).containsEntry("seen", true));
            if (width < 768) {
                assertThat(rows).as(name).filteredOn(row -> row.get("notice").equals(true))
                        .allSatisfy(row -> assertThat(((Number) row.get("height")).doubleValue()).isGreaterThan(50))
                        .as("two lines like the others, and the mark, not a word").allSatisfy(row -> assertThat(row).containsEntry("sign", true));
            }
            // Cut or not, the whole title is there to be read out.
            assertThat(rows).as(name).extracting(row -> row.get("title").toString()).anyMatch(title -> title.endsWith(LONG));
        }
    }

    /** The mark is as high as the title's letters in every list, whatever the font and whatever stands beside them (user request 2026-12-29). */
    @ParameterizedTest
    @ValueSource(ints = {360, 820, 1280})
    @SuppressWarnings("unchecked")
    void aNoticesMarkStandsLevelWithItsTitle(int width) {
        openPhone(width);
        for (var list : List.of("/", "/recent", TALK, TALK + "?field=TITLE&q=서버실을")) {
            page.navigate(list);
            var middles = (List<Number>) page.evaluate("""
                    () => [...document.querySelectorAll(".title-notice")].filter(mark => mark.getClientRects().length).map(mark => {
                        const title = mark.closest(".title-line").querySelector(".post-title"), foot = document.createElement("i");
                        foot.style.display = "inline-block";
                        title.prepend(foot);
                        const box = mark.getBoundingClientRect(), base = foot.getBoundingClientRect().bottom;
                        foot.remove();
                        return (base - (box.top + box.bottom) / 2) / parseFloat(getComputedStyle(title).fontSize);
                    })""");
            assertThat(middles).as(list + " " + width).allSatisfy(middle -> assertThat(middle.doubleValue()).isCloseTo(0.35, within(0.03)));
            if (!list.equals(TALK) || width < 768) {
                assertThat(middles).as(list + " " + width).isNotEmpty();
            }
        }
    }

    /** User decision 2026-12-27: the same step from post to post, the same small faint line under a title; a faint line parts them (2026-12-28). */
    @Test
    @SuppressWarnings("unchecked")
    void aPhonesRowsLookLikeTheNewestPostsOfTheHomePage() {
        openPhone(360);
        var look = """
                rows => rows.filter(row => row.querySelector(".title-line").getBoundingClientRect().height < 25).slice(0, 1).map(row => {
                    const title = getComputedStyle(row.querySelector(".title-line")), facts = getComputedStyle(row.querySelector(".row-facts, .row-author"));
                    const gap = parseFloat(getComputedStyle(row).marginTop);
                    return {step: Math.round(row.getBoundingClientRect().height + gap), line: getComputedStyle(row).borderTopWidth,
                        title: title.fontSize, small: facts.fontSize, faint: facts.color};
                })[0]""";
        page.navigate("/");
        var newest = (Map<String, Object>) page.locator("#phone-posts li + li, #recent-posts li + li").evaluateAll(look);
        assertThat(newest).containsEntry("line", "0px").containsEntry("small", "12px");
        for (var list : List.of(TALK, "/recent")) {
            page.navigate(list);
            assertThat((Map<String, Object>) page.locator(".article-row:not(.notice-row) + .article-row").evaluateAll(look)).as(list).isEqualTo(newest);
        }
    }

    /** User decision 2026-12-29: a finger aimed at the title often meets the name under it, so there the name opens the post too; its menu is on the post. */
    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void aNameInAPhonesListOpensThePost(boolean member) {
        openPhone(360);
        if (member) {
            signInAs(READER, PASSWORD);
        }
        for (var list : List.of(TALK, "/boards/bpl_pics")) {
            page.navigate(list);
            var row = page.locator(".article-row:not(.notice-row)").first();
            var name = row.locator(member ? ".member-name" : ".member-plain").boundingBox();
            var post = row.locator("a").first().getAttribute("href");
            page.touchscreen().tap(name.x + name.width / 2, name.y + name.height / 2);
            page.waitForURL("**" + post);
        }
        if (member) {
            page.locator(".article-author .member-name").click();
            assertThat(page.locator(".member-menu")).isVisible();
            openDesktop();
            signInAs(READER, PASSWORD);
            page.navigate(TALK);
            page.locator(".article-row:not(.notice-row) .member-name").first().click();
            assertThat(page.locator(".member-menu")).isVisible();
            assertThat(page).hasURL(Pattern.compile(TALK + "$"));
        }
    }

    /** Wherever an upright tablet's line ends: an emoji is two letters to a script, and half of one shows as a broken sign. */
    @Test
    void aTitleIsNeverCutInTheMiddleOfAnEmoji() {
        openPhone(820);
        page.navigate(TALK);
        assertThat((List<?>) page.evaluate("""
                () => {
                    const line = document.querySelector(".comment-mark").closest(".title-line");
                    const title = line.querySelector(".post-title");
                    return Array.from({length: 40}, (_, width) => {
                        title.classList.remove("is-cut");
                        title.textContent = "😂".repeat(60);
                        line.style.width = `${280 + width}px`;
                        document.dispatchEvent(new CustomEvent("javaboard:rows"));
                        return title.matches(".is-cut") && title.firstChild.data.isWellFormed();
                    });
                }""")).hasSize(40).allMatch(Boolean.TRUE::equals);
    }

    /** User decision 2026-12-28: 검색 and 글쓰기 on the line of the logo, the name in the row of boards; what narrows the list comes with the search and stays while it is on. */
    @ParameterizedTest
    @ValueSource(ints = {320, 360, 412, 820})
    void theHeadIsOneLineAndTheRestComesWithTheSearch(int width) {
        openPhone(width);
        signInAs(READER, PASSWORD);
        page.navigate(TALK);
        var head = page.locator(".board-list-box > header");
        var search = tool("검색");
        var write = tool("글쓰기");
        assertThat(search).hasAccessibleName("검색");
        assertThat(write).hasAccessibleName("글쓰기");
        expectOneLine("logo and icons " + width, page.locator("#site-header img, .top-tool"));
        assertThat(page.locator("#board-strip [aria-current]")).hasText(head.locator("#board-title > a").textContent().strip());
        assertThat(head.locator(".search-open")).isHidden();
        assertThat(head.locator(".write-link")).isHidden();
        for (var icon : List.of(search, write)) {
            var box = icon.boundingBox();
            assertThat(Math.min(box.width, box.height)).as("room for a finger").isGreaterThanOrEqualTo(40);
        }
        var folded = List.of(head.locator(".board-about-button"), horn(), head.locator(".photo-filter"));
        folded.forEach(each -> assertThat(each).isHidden());
        expectNoSidewaysScroll("list head " + width);
        screenshot("phone-list-head-" + width);

        search.click();
        assertThat(head.locator("#search-query")).isFocused();
        folded.forEach(each -> assertThat(each).isVisible());
        assertThat(folded.get(0)).hasText("게시판 설명");
        assertThat(folded.get(1)).hasText("공지 숨기기");
        assertThat(folded.get(2)).hasText("사진 글만");
        expectOneLine("what narrows the list " + width, head.locator(".board-about-button, .notice-toggle, .photo-filter"));
        expectNoSidewaysScroll("list head with the search " + width);
        screenshot("phone-list-search-" + width);

        // The description, folded until it is asked for.
        var about = page.locator("#board-about");
        assertThat(about).isHidden();
        folded.get(0).click();
        assertThat(about).isVisible();
        assertThat(folded.get(0)).hasAttribute("aria-expanded", "true");
        folded.get(0).click();
        assertThat(about).isHidden();

        // "사진 글만" is seen as long as it is on, and pressed once more it gives all posts.
        var photos = folded.get(2);
        photos.click();
        page.waitForURL("**" + TALK + "?photos=true");
        assertThat(page.locator(".article-row")).hasCount(1);
        assertThat(photos).isVisible();
        assertThat(photos).hasAttribute("aria-current", "true");
        assertThat(horn()).isHidden();
        photos.click();
        page.waitForURL("**" + TALK);

        write.click();
        page.waitForURL("**" + TALK + "/write");
    }

    /** What was found stands right under the row of boards, and 목록 beside the name over a post goes back to it. */
    @ParameterizedTest
    @ValueSource(ints = {360, 412, 820})
    void whatWasFoundIsKeptForTheWayBackFromAPost(int width) {
        openPhone(width);
        signInAs(READER, PASSWORD);
        page.navigate("/boards/bpl_alone");
        var head = page.locator(".board-list-box > header");
        tool("검색").click();
        head.locator("#search-query").fill("이야기");
        page.keyboard().press("Enter");
        var found = head.locator(".search-result");
        assertThat(found).containsText("1");
        assertThat(found).isInViewport();

        page.locator(".article-row a").first().click();
        page.waitForURL("**/boards/bpl_alone/*");
        var back = page.locator(".post-top [data-list-button]");
        assertThat(middle(back)).as("목록 on the line of the name").isCloseTo(middle(page.locator(".board-name-link")), within(2.0));
        back.click();
        page.waitForURL("**/boards/bpl_alone?*q=*");
    }

    /** User decision 2026-12-27: the author, the date and the views stand apart without a dot between them. */
    @Test
    void noDotStandsBetweenTheFactsOfAPost() {
        openPhone(360);
        for (var list : List.of(TALK, "/boards/bpl_pics", "/recent", "/")) {
            page.navigate(list);
            assertThat((String) page.evaluate("document.querySelector('#content').innerText")).as(list).isNotBlank().doesNotContain(" · ");
        }
    }

    @Test
    void hiddenNoticesStayHiddenOnEveryBoardUntilTheyAreAskedForOrANewOneComes() {
        openPhone(360);
        page.navigate(TALK);
        assertThat(notices()).hasCount(3);
        assertThat(horn()).hasAttribute("aria-pressed", "false");
        tool("검색").click();
        horn().click();
        assertThat(notices()).hasCount(0);
        assertThat(horn()).hasAttribute("aria-pressed", "true");
        screenshot("phone-list-notices-hidden");
        page.reload();
        assertThat(notices()).hasCount(0);
        assertThat(horn()).hasAttribute("aria-pressed", "true");

        // The group's notice is hidden on its own board too, where it is the only one; it stays in its place among the posts.
        page.navigate(NEWS);
        assertThat(page.locator(".article-row:visible")).hasCount(2);
        assertThat(horn()).hasAttribute("aria-pressed", "true");

        // One that is new shows, and hiding it leaves the others hidden.
        long late = transactionTemplate.execute(status -> post(entityManager.getReference(Board.class, talk.getId()), "새로 올린 공지", true));
        try {
            page.navigate(TALK);
            assertThat(notices()).hasCount(1);
            assertThat(notices()).containsText("새로 올린 공지");
            assertThat(horn()).hasAttribute("aria-pressed", "false");
            tool("검색").click();
            horn().click();
            assertThat(notices()).hasCount(0);

            // A wide screen has no such button and always shows them.
            page.setViewportSize(1280, 800);
            assertThat(notices()).hasCount(4);
            assertThat(horn()).isHidden();
            page.setViewportSize(360, 740);
            assertThat(notices()).hasCount(0);

            // Shown again, in a list left open in another tab too.
            var other = context.newPage();
            other.navigate(TALK);
            horn().click();
            assertThat(notices()).hasCount(4);
            assertThat(other.locator(".notice-row:visible")).hasCount(4);
            assertThat(other.locator(".notice-toggle")).hasAttribute("aria-pressed", "false");
        } finally {
            jdbcTemplate.update("DELETE FROM articles WHERE id = ?", late);
        }
    }

    @Test
    void aWideScreenHasTheWordsOnTheLineOfTheBoardsName() {
        openDesktop();
        signInAs(READER, PASSWORD);
        page.navigate(TALK);
        var head = page.locator(".board-list-box > header");
        assertThat(head.locator(".board-description")).isVisible();
        assertThat(head.locator(".photo-filter:visible")).hasText("사진 글만");
        assertThat(head.locator(".write-link:visible")).hasText("글쓰기");
        assertThat(head.locator(".board-about-button")).isHidden();
        assertThat(horn()).isHidden();
        assertThat(notices()).hasCount(3);
        // One line over the box, no taller than the name for its buttons (user decision 2026-12-26), however long the description.
        for (int wide : new int[]{1280, 1024}) {
            page.setViewportSize(wide, 800);
            expectOneLine("list head " + wide, head.locator("#board-title, .board-total, .board-description, .photo-filter, .write-link"));
            assertThat(head.boundingBox().height).isCloseTo(page.locator("#board-title").boundingBox().height, within(0.5));
            var box = page.locator(".board-list-paper").boundingBox();
            var write = head.locator(".write-link").boundingBox();
            assertThat(write.y + write.height).as("over the box").isLessThan(box.y);
            assertThat(write.x + write.width).as("at its right end").isCloseTo(box.x + box.width, within(1.0));
            expectNoSidewaysScroll("list head " + wide);
        }
        // The count of posts is smaller than the name and stands on its line (user decision 2026-12-27).
        assertThat(page.locator("#board-title")).hasCSS("font-size", "14px");
        assertThat(head.locator(".board-total > .text-mark")).hasCSS("font-size", "12px");
        assertThat(((Number) head.evaluate(BELOW_THE_NAME)).doubleValue()).as("below the name").isCloseTo(0, within(0.1));
        // The names of the columns do not outdo the titles under them: thin, and in the faint tone of the icons (user decisions
        // 2026-12-26 and 27).
        var columns = page.locator(".board-list-paper .article-columns.bg-slate-50");
        assertThat(columns).hasCSS("font-weight", "400");
        assertThat(style(columns, "color")).isEqualTo(style(page.locator(".faint-icon").first(), "color"));
        screenshot("wide-list-head");
        page.setViewportSize(1280, 800);
        // A post's row is one line there.
        assertThat(page.locator(".article-row").last().boundingBox().height).isLessThan(60);
    }

    /** User decision 2026-12-30: close together, and 이전 and 다음 are arrows that keep their places while pages are turned. */
    @ParameterizedTest
    @ValueSource(ints = {320, 412})
    void thePageLinksTakeOneLineAndStayInTheirPlaces(int width) {
        openPhone(width);
        var links = page.locator(".board-pagination > *");
        var numbers = Map.of(2, "1 2 3 4 5", 6, "4 5 6 7 8", 7, "5 6 7 8 9", 11, "8 9 10 11 12");
        var next = new ArrayList<Double>();
        for (int at : List.of(2, 6, 7, 11)) {
            page.navigate("/boards/bpl_pages?page=" + at);
            expectOneLine("page " + at + ", " + width, links);
            var seen = links.all().stream().filter(Locator::isVisible).map(link -> link.textContent().trim()).toList();
            assertThat(String.join(" ", seen)).isEqualTo("이전 " + numbers.get(at) + " 다음");
            next.add(page.locator(".board-pagination [rel=next]").boundingBox().x);
            expectNoSidewaysScroll("page links " + width);
        }
        assertThat(next).allSatisfy(x -> assertThat(x).isCloseTo(next.getFirst(), within(0.5)));
        // The last page looked at is in the middle: its two arrows are links that a reader hears by name, as wide as a finger.
        for (String rel : List.of("prev", "next")) {
            var arrow = page.locator(".board-pagination [rel=" + rel + "]");
            assertThat(arrow).hasAccessibleName(rel.equals("prev") ? "이전" : "다음");
            assertThat(arrow.locator("span").boundingBox().width).as("the word is not seen").isLessThanOrEqualTo(1);
            assertThat(arrow.boundingBox().height).isGreaterThanOrEqualTo(44);
            assertThat(arrow.boundingBox().width).isGreaterThanOrEqualTo(width == 320 ? 40 : 44);
        }
        // On the first page there is no link back, only its faint arrow, and the next one stands where it always does.
        page.navigate("/boards/bpl_pages");
        assertThat(page.locator(".board-pagination [rel=prev]")).hasCount(0);
        assertThat(page.locator(".board-pagination [rel=next]").boundingBox().x).isCloseTo(next.getFirst(), within(0.5));
        screenshot("phone-page-links-" + width);
    }

    @Test
    void theListOpensAtThePostThatWasRead() {
        openPhone(360);
        page.navigate(TALK);
        var post = TALK + "/" + posts.get(3);
        page.locator("#post-" + posts.get(3) + " a").first().click();
        page.waitForURL("**" + post);
        page.locator("a.list-button:visible").first().click();
        page.waitForURL("**" + TALK + "#post-" + posts.get(3));
        page.waitForFunction("() => window.scrollY > 0");
        assertThat(middle(page.locator("#post-" + posts.get(3)))).as("in the middle of the screen").isBetween(740 * 0.3, 740 * 0.7);

        openDesktop();
        page.navigate(TALK);
        page.locator("#post-" + posts.get(3) + " a").first().click();
        page.waitForURL("**" + post);
        page.locator(".list-button").first().click();
        assertThat(page).hasURL(Pattern.compile(TALK + "$"));
    }

    /** User decision 2026-12-27: a post's lines stand about half as far apart as on a wide screen, however short it is. */
    @Test
    void thePartsOfAPostStandCloseOnAPhone() {
        openPhone(360);
        page.navigate("/boards/bpl_alone");
        page.locator(".article-row a").first().click();
        page.waitForURL("**/boards/bpl_alone/*");
        assertThat((String) page.evaluate("""
                () => {
                    const at = selector => document.querySelector(selector).getBoundingClientRect();
                    const box = at("#content > article"), title = at("#article-title"), by = at("#content > article > header dl"),
                        text = at(".article-content"), buttons = at(".post-end"), comments = at("#comments");
                    const inText = document.createRange();
                    inText.selectNodeContents(document.querySelector(".article-content"));
                    return [box.top - at("#content > .board-name-link").bottom, title.top - box.top, by.top - title.bottom,
                        text.top - by.bottom, inText.getBoundingClientRect().top - text.top,
                        buttons.top - inText.getBoundingClientRect().bottom, comments.top - buttons.bottom,
                        parseFloat(getComputedStyle(document.querySelector("#comments-title")).paddingTop)]
                        .map(room => room < 20).join(" ");
                }""")).as("room between the parts").doesNotContain("false");
        // Under the title one line in the one faint tone (user decision 2026-12-27); after a name as long as this one it goes on below.
        expectOneLine("the date and the views", page.locator("#content > article > header dl > div:visible:not(:first-child)"));
        // Room between the title and the author, whose icon is smaller and fainter than the title (user decision 2026-12-31).
        assertThat((String) page.evaluate("""
                () => {
                    const head = document.querySelector("#content > article > header"), author = head.querySelector(".article-author");
                    const room = head.querySelector("dl").getBoundingClientRect().top - head.querySelector("h1").getBoundingClientRect().bottom;
                    const icon = author.appendChild(new Image(80, 20));
                    icon.className = "member-icon";
                    const look = getComputedStyle(icon), seen = room >= 10 && look.maxHeight === "12px" && look.opacity === "0.6";
                    icon.remove();
                    return seen + " " + room + " " + look.maxHeight;
                }""")).as("the title apart from the author").startsWith("true");
        var faint = page.locator(".article-views").evaluate("views => getComputedStyle(views).color");
        assertThat(page.locator(".article-author").evaluate("author => getComputedStyle(author).color")).isEqualTo(faint);
        // Their title is one of the page's names (user decision 2026-12-28).
        assertThat(page.locator("#comments-title").evaluate("title => getComputedStyle(title).color"))
                .isEqualTo(page.locator(".board-name-link").evaluate("name => getComputedStyle(name).color")).isNotEqualTo(faint);
        screenshot("phone-post-close");
    }

    /** User decision 2026-12-31: every button under a post is its word in a small square, since pictures alone were not understood; 목록 is the last. */
    @ParameterizedTest
    @ValueSource(ints = {320, 360})
    void theButtonsUnderAPostAreWordsInSquaresOnOneLine(int width) {
        openPhone(width);
        signInAs(READER, PASSWORD);
        page.navigate(TALK + "/" + posts.getFirst());
        assertThat(page.locator(".post-actions .more-button")).hasCount(0);
        var line = page.locator(".post-end :is(a, button):visible");
        expectOneLine("post buttons", line);
        for (var button : line.all()) {
            var room = button.boundingBox();
            assertThat(room.height).as("room for a finger").isGreaterThanOrEqualTo(40);
            assertThat(room.width).as("room for a finger").isGreaterThanOrEqualTo(30);
        }
        var buttons = page.locator(".post-actions :is(a, button):visible");
        assertThat(buttons).hasText(new String[]{"답글", "신고", "목록"});
        assertThat(buttons.locator("svg")).hasCount(0);
        for (var square : buttons.locator(".word-box").all()) {
            assertThat(square).hasCSS("border-top-width", "1px");
            expectWordInside(square);
        }
        // 목록 again under the comments, in the same square and at the same edge.
        var top = page.locator(".post-end .list-button .word-box").boundingBox();
        var again = page.locator(".list-again .word-box");
        assertThat(again).hasText("목록");
        assertThat(again).hasCSS("border-top-width", "1px");
        assertThat(again.boundingBox().width).isEqualTo(top.width);
        assertThat(again.boundingBox().height).isEqualTo(top.height);
        assertThat(again.boundingBox().x).isEqualTo(top.x);
        expectNoSidewaysScroll("post buttons");
        screenshot("phone-post-buttons-" + width);
    }

    /** What can be done with a comment is its word in a small square, 댓글 for answering it, on every screen (user decisions 2026-12-31). */
    @ParameterizedTest
    @ValueSource(ints = {320, 800, 1280})
    void theButtonsOfACommentAreWordsInSquares(int width) {
        openPhone(width);
        signInAs(READER, PASSWORD);
        page.navigate(TALK + "/" + posts.get(7));
        page.locator("#comment-write textarea").fill("버튼을 볼 댓글입니다 " + width);
        page.locator("#comment-write button[type=submit]").click();
        var mine = page.locator(".comment").filter(new Locator.FilterOptions().setHasText("버튼을 볼 댓글입니다 " + width));
        assertThat(mine.locator(".comment-reply-button")).hasAccessibleName("댓글");
        if (width < 640) {
            mine.locator(".more-button").click();
        }
        var buttons = mine.locator(".comment-actions :is(button, a):not(.more-button):visible");
        assertThat(buttons.first()).hasText("댓글");
        assertThat(buttons.last()).hasText("삭제");
        assertThat(buttons.locator("svg")).hasCount(0);
        expectOneLine("a comment's buttons", buttons);
        for (var square : buttons.locator(".word-box").all()) {
            assertThat(square).hasCSS("border-top-width", "1px");
            expectWordInside(square);
        }
        expectNoSidewaysScroll("a comment's buttons");
        screenshot("comment-buttons-" + width);
    }

    /** On a wide screen too 사진 and 동영상 are icons without a box, starting where the box for the text does (user decision 2026-12-31). */
    @Test
    void theIconsForAPhotoAndAVideoHaveNoBoxOnAWideScreen() {
        jdbcTemplate.update("UPDATE boards SET comment_photos = TRUE, comment_videos = TRUE WHERE code = 'bpl_talk'");
        openPhone(1280);
        signInAs(READER, PASSWORD);
        page.navigate(TALK + "/" + posts.getFirst());
        for (var name : List.of("photo", "video")) {
            assertThat(page.locator("#comment-write .comment-media-" + name)).hasCSS("border-top-width", "0px");
        }
        var icon = page.locator("#comment-write .comment-media-photo svg").boundingBox();
        assertThat(icon.x).isCloseTo(page.locator("#comment-write .comment-box").boundingBox().x, within(3.0));
    }

    private static void expectWordInside(Locator square) {
        assertThat((Boolean) square.evaluate("box => box.scrollWidth <= box.clientWidth && box.scrollHeight <= box.clientHeight"))
                .as("the word fits its square").isTrue();
    }

    /** User decision 2026-12-30: the box that answers a comment starts further in than the one for a new comment, and its button says 댓글 as well. */
    @ParameterizedTest
    @ValueSource(ints = {360, 1280})
    void theBoxOfAnAnswerIsFurtherIn(int width) {
        openPhone(width);
        signInAs(READER, PASSWORD);
        page.navigate(TALK + "/" + posts.get(6));
        if (page.locator(".comment-reply-button").count() == 0) {
            page.locator("#comment-write textarea").fill("칸을 견줄 댓글입니다");
            page.locator("#comment-write button[type=submit]").click();
        }
        page.locator(".comment-reply-button").first().click();
        var answer = page.locator(".comment-form.is-reply");
        assertThat(answer.locator("button[type=submit]")).hasText("댓글");
        var fresh = page.locator("#comment-write .comment-box").boundingBox();
        var box = answer.locator(".comment-box").boundingBox();
        assertThat(box.x).isGreaterThan(fresh.x + 30);
        assertThat(box.x + box.width).as("its right edge as the other's").isCloseTo(fresh.x + fresh.width, within(1.0));
    }

    /** User decision 2026-12-30: on a phone 사진 and 동영상 are icons without a box in one line with the button that sends the comment. */
    @Test
    void theIconsForAPhotoAndAVideoStandInTheLineOfTheButton() {
        jdbcTemplate.update("UPDATE boards SET comment_photos = TRUE, comment_videos = TRUE WHERE code = 'bpl_talk'");
        openPhone(360);
        signInAs(READER, PASSWORD);
        page.navigate(TALK + "/" + posts.getFirst());
        page.locator("#comment-write textarea").click();
        var photo = page.locator("#comment-write .comment-media-photo");
        assertThat(photo).hasCSS("border-top-width", "0px");
        var icon = photo.boundingBox();
        var video = page.locator("#comment-write .comment-media-video").boundingBox();
        var send = page.locator("#comment-write button[type=submit]").boundingBox();
        assertThat(icon.y).isCloseTo(video.y, within(1.0));
        assertThat(icon.y + icon.height / 2).isCloseTo(send.y + send.height / 2, within(2.0));
        assertThat(video.x + video.width).isLessThan(send.x);
        assertThat(Math.min(icon.width, icon.height)).as("easy to press").isGreaterThanOrEqualTo(44);
    }

    /** User decision 2026-12-29: 스크랩 and URL stand before 검색 over the post, a long board name gives way to them. */
    @ParameterizedTest
    @ValueSource(ints = {320, 360})
    void scrapAndUrlStandBeforeTheSearchOverThePost(int width) {
        var name = jdbcTemplate.queryForObject("SELECT name FROM boards WHERE code = 'bpl_talk'", String.class);
        jdbcTemplate.update("UPDATE boards SET name = '서버와 네트워크 장비를 묻고 답하는 긴 이름의 게시판' WHERE code = 'bpl_talk'");
        try {
            openPhone(width);
            signInAs(READER, PASSWORD);
            page.navigate(TALK + "/" + posts.getFirst());
            var tools = page.locator(".post-top :is(a, button):visible");
            assertThat(tools).hasCount(4);
            expectOneLine("the tools over a post", tools);
            var scrap = tools.nth(1);
            var url = tools.nth(2);
            assertThat(scrap).hasAccessibleName("스크랩");
            assertThat(url).hasAccessibleName("URL");
            assertThat(tools.nth(3)).hasAccessibleName("검색");
            for (var tool : tools.all()) {
                assertThat(Math.min(tool.boundingBox().width, tool.boundingBox().height)).as("room for a finger").isGreaterThanOrEqualTo(44);
            }
            var end = (Number) page.locator(".board-name-link").evaluate("e => e.getBoundingClientRect().right - parseFloat(getComputedStyle(e).paddingRight)");
            assertThat(end.doubleValue()).as("the name ends before them").isLessThanOrEqualTo(scrap.boundingBox().x + 1);
            assertThat(page.locator(".post-end :is(.scrap-button, .share-button):visible")).hasCount(0);
            expectNoSidewaysScroll("the tools over a post");
            page.evaluate("window.samePage = true");
            var toast = page.locator(".site-toast");
            scrap.click();
            assertThat(toast).hasText("스크랩했습니다.");
            assertThat(scrap).hasAccessibleName("스크랩 취소");
            screenshot("phone-post-tools-" + width);
            scrap.click();
            assertThat(toast).hasText("스크랩을 취소했습니다.");
            assertThat(scrap).hasAccessibleName("스크랩");
            url.click();
            assertThat(toast).containsText("복사");
            assertThat(page.evaluate("window.samePage")).as("the page was not loaded again").isEqualTo(true);
        } finally {
            jdbcTemplate.update("UPDATE boards SET name = ? WHERE code = 'bpl_talk'", name);
        }
    }

    /** User decision 2026-12-29: a visitor has no 스크랩 and 신고, which only led to signing in, so no "…" with nothing else behind it. */
    @Test
    void aVisitorSeesOnlyTheButtonsTheyCanUse() {
        openPhone(360);
        page.navigate(TALK + "/" + posts.getFirst());
        assertThat(page.locator(".post-top .share-button:visible")).hasCount(1);
        assertThat(page.locator("#content :is(.scrap-button, .scrap-top, .report-link, .comment-report-link)")).hasCount(0);
        assertThat(page.locator(".post-actions .list-button:visible")).hasCount(1);
        assertThat(page.locator("#content .more-button:visible")).hasCount(0);
        screenshot("phone-post-visitor");
    }

    /** The box with the words is open again, at the top of the list, and the reason right under it. */
    @ParameterizedTest
    @ValueSource(strings = {"phone", "desktop"})
    void aRefusedSearchKeepsItsBoxOpenWithTheReasonUnderIt(String screen) {
        if (screen.equals("phone")) {
            openPhone(360);
        } else {
            openPage(new Browser.NewContextOptions().setViewportSize(1280, 500));
        }
        page.navigate(TALK);
        (screen.equals("phone") ? tool("검색") : page.locator(".search-open")).click();
        page.locator("#search-query").fill("글");
        page.keyboard().press("Enter");
        var reason = page.locator(".search-refused");
        assertThat(reason).hasText("3글자 이상인 낱말을 하나는 넣어 주세요.");
        assertThat(reason).isInViewport();
        assertThat(page.locator("#search-query")).isInViewport();
        assertThat(page.locator("#search-query")).hasValue("글");
        assertThat(page.locator(".search-open")).isHidden();
        var box = page.locator(".board-search").boundingBox();
        // A phone has what narrows the list between them, on one line.
        assertThat(reason.boundingBox().y).as("right under the box").isBetween(box.y + box.height - 1, box.y + box.height + (screen.equals("phone") ? 50 : 24));
        expectNoSidewaysScroll("refused search " + screen);
        screenshot("refused-search-" + screen);
    }

    @ParameterizedTest
    @CsvSource({"320, 65", "390, 135", "820, 400"})
    void theSearchFieldHasRoom(int width, int room) {
        openPhone(width);
        page.navigate(TALK);
        tool("검색").click();
        var words = page.locator("#search-query");
        assertThat(words.boundingBox().width).isGreaterThanOrEqualTo(room);
        expectNoSidewaysScroll("search opened " + width);
        words.fill("이야기");
        page.locator(".board-search button[type=submit]").click();
        assertThat(page.locator(".board-list-box > header .search-result")).containsText("12");
        assertThat(horn()).hasCount(0);
    }
}
