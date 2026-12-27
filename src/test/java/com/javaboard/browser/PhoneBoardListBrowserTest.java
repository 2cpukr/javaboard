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
 * A board's list on a phone and an upright tablet in headless Chromium (user decisions 2026-12-25 and 27): on a phone
 * the rows look like the home page's newest posts, on a tablet all are as high as the next, and what stands after a title is never cut off with it; the head is one line of the count
 * and icons, with which the description unfolds, the notices are hidden and only the posts with a picture show; the page
 * links and a post's buttons take one line; "목록" comes back to the post that was read. A wide screen keeps its words and
 * its notices. Usernames start with "browser-phone-".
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
                        const marks = [...row.querySelectorAll(".comment-mark, .fresh-mark")].map(mark => mark.getBoundingClientRect());
                        return {
                            card: row.matches(".gallery-card"), title: row.querySelector(".post-title").textContent,
                            height: (row.querySelector(".gallery-text") ?? row.firstElementChild).getBoundingClientRect().height,
                            marks: marks.length,
                            seen: marks.every(mark => mark.width > 0 && mark.bottom <= room.bottom + 1 && mark.right <= room.right + 1)
                        };
                    })""");
            // The cards of a picture board, and every row on a tablet; a phone's are as high as their titles need.
            for (var card : width < 768 ? List.of(true) : List.of(false, true)) {
                var heights = rows.stream().filter(row -> row.get("card").equals(card))
                        .map(row -> ((Number) row.get("height")).doubleValue()).toList();
                assertThat(heights).as(name).allSatisfy(height -> assertThat(height).isCloseTo(heights.getFirst(), within(0.6)));
            }
            assertThat(rows).as(name).filteredOn(row -> row.get("title").toString().startsWith("표시") && !row.get("marks").equals(0))
                    .isNotEmpty().allSatisfy(row -> assertThat(row).containsEntry("marks", 2).containsEntry("seen", true));
            // Cut or not, the whole title is there to be read out.
            assertThat(rows).as(name).extracting(row -> row.get("title").toString()).anyMatch(title -> title.endsWith(LONG));
        }
    }

    /** User decision 2026-12-27: the same step from post to post, no line between them, the same small faint line under a title. */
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
        var newest = (Map<String, Object>) page.locator("#recent-posts li + li").evaluateAll(look);
        assertThat(newest).containsEntry("line", "0px").containsEntry("small", "12px");
        for (var list : List.of(TALK, "/recent")) {
            page.navigate(list);
            assertThat((Map<String, Object>) page.locator(".article-row:not(.notice-row) + .article-row").evaluateAll(look)).as(list).isEqualTo(newest);
        }
    }

    /** Wherever the line ends: an emoji is two letters to a script, and half of one shows as a broken sign. */
    @Test
    void aTitleIsNeverCutInTheMiddleOfAnEmoji() {
        openPhone(360);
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

    @ParameterizedTest
    @ValueSource(ints = {320, 360, 412})
    void theHeadIsOneLineOfTheCountAndIcons(int width) {
        openPhone(width);
        signInAs(READER, PASSWORD);
        page.navigate(TALK);
        var head = page.locator(".board-list-box > header");
        var ask = head.locator(".board-about-button");
        var photos = head.locator(".photo-filter:visible");
        var write = head.locator(".write-link:visible");
        assertThat(ask).hasAccessibleName("게시판 설명");
        assertThat(horn()).hasAccessibleName("공지 숨기기");
        assertThat(photos).hasAccessibleName("사진 글만");
        assertThat(write).hasAccessibleName("글쓰기");
        for (var icon : List.of(ask, horn(), photos, write)) {
            var box = icon.boundingBox();
            assertThat(Math.min(box.width, box.height)).as("room for a finger").isGreaterThanOrEqualTo(40);
            assertThat(middle(icon)).as("one line").isCloseTo(middle(page.locator(".board-total")), within(2.0));
        }
        expectNoSidewaysScroll("list head " + width);

        // The description, folded until it is asked for.
        var about = page.locator("#board-about");
        assertThat(about).isHidden();
        ask.click();
        assertThat(about).isVisible();
        assertThat(ask).hasAttribute("aria-expanded", "true");
        screenshot("phone-list-head-" + width);
        ask.click();
        assertThat(about).isHidden();

        // "사진 글만", and once more for all posts.
        photos.click();
        page.waitForURL("**" + TALK + "?photos=true");
        assertThat(page.locator(".article-row")).hasCount(1);
        assertThat(photos).hasAttribute("aria-current", "true");
        photos.click();
        page.waitForURL("**" + TALK);

        write.click();
        page.waitForURL("**" + TALK + "/write");
    }

    /**
     * Without tabs over the list the board's name is on that line too (user decision 2026-12-27), the search opens in place of
     * it all, and the name and the box are where a post's page has them. What was found has a line of its own.
     */
    @ParameterizedTest
    @ValueSource(ints = {360, 412, 820})
    void theBoardsNameStandsOnTheLineOfTheCountAndIcons(int width) {
        openPhone(width);
        signInAs(READER, PASSWORD);
        page.navigate("/boards/bpl_alone");
        var head = page.locator(".board-list-box > header");
        var name = head.locator("#board-title > a");
        expectOneLine("name, count and icons " + width, head.locator("#board-title > a, .board-total, .list-tool"));
        assertThat(head.locator(".list-tool:visible")).hasCount(5);
        expectNoSidewaysScroll("list head with a name " + width);
        screenshot("phone-list-name-" + width);
        var box = page.locator(".board-list-paper");
        double nameMiddle = middle(name);
        double boxTop = box.boundingBox().y;

        head.locator(".search-open").click();
        assertThat(name).isHidden();
        assertThat(box.boundingBox().y).as("the list stays").isCloseTo(boxTop, within(0.5));
        head.locator("#search-query").fill("이야기");
        page.keyboard().press("Enter");
        var found = head.locator(".search-result");
        assertThat(found).containsText("1");
        assertThat(name).isVisible();
        assertThat(found.boundingBox().y).isGreaterThan(name.boundingBox().y + name.boundingBox().height);

        page.locator(".article-row a").first().click();
        page.waitForURL("**/boards/bpl_alone/*");
        assertThat(middle(page.locator(".board-name-link"))).as("the name").isCloseTo(nameMiddle, within(1.5));
        assertThat(page.locator("#content > article").boundingBox().y).as("the box").isCloseTo(boxTop, within(1.5));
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

    /** 이전 and 다음 keep their places while pages are turned. */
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
        screenshot("phone-page-links-" + width);
    }

    @Test
    void theListOpensAtThePostThatWasRead() {
        openPhone(360);
        page.navigate(TALK);
        var post = TALK + "/" + posts.get(3);
        page.locator("#post-" + posts.get(3) + " a").first().click();
        page.waitForURL("**" + post);
        page.locator(".list-button").first().click();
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
                        text = at(".article-content"), buttons = at(".post-actions"), comments = at("#comments");
                    const inText = document.createRange();
                    inText.selectNodeContents(document.querySelector(".article-content"));
                    return [box.top - at("#content > .board-name-link").bottom, title.top - box.top, by.top - title.bottom,
                        text.top - by.bottom, inText.getBoundingClientRect().top - text.top,
                        buttons.top - inText.getBoundingClientRect().bottom, comments.top - buttons.bottom,
                        parseFloat(getComputedStyle(document.querySelector("#comments-title")).paddingTop)]
                        .map(room => room < 20).join(" ");
                }""")).as("room between the parts").doesNotContain("false");
        assertThat(page.locator(".post-share button").first().boundingBox().height).as("still easy to press").isGreaterThanOrEqualTo(32);
        // Under the title one line in the one faint tone (user decision 2026-12-27); after a name as long as this one it goes on below.
        expectOneLine("the date and the views", page.locator("#content > article > header dl > div:visible:not(:first-child)"));
        var faint = page.locator("#comments-title").evaluate("title => getComputedStyle(title).color");
        assertThat(page.locator(".article-views").evaluate("views => getComputedStyle(views).color")).isEqualTo(faint);
        screenshot("phone-post-close");
    }

    @Test
    void theButtonsUnderAPostTakeOneLine() {
        openPhone(360);
        signInAs(READER, PASSWORD);
        page.navigate(TALK + "/" + posts.getFirst());
        // Icons alone, without a border; "목록" is at both ends (user decisions 2026-12-26).
        var buttons = page.locator(".post-actions :is(a, button)");
        expectOneLine("post buttons", buttons);
        assertThat(buttons.first()).hasAccessibleName("목록");
        assertThat(buttons.last()).hasAccessibleName("목록");
        for (var button : buttons.all()) {
            assertThat(button.locator("svg")).isVisible();
            assertThat(button).hasCSS("border-top-width", "0px");
            assertThat(button.boundingBox().width).isEqualTo(32);
        }
        assertThat(page.locator(".scrap-button")).hasAccessibleName("스크랩");
        assertThat(page.locator(".post-actions .report-link")).isVisible();
        assertThat(page.locator(".post-actions .reply-link")).isVisible();
        expectNoSidewaysScroll("post buttons");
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
        page.locator(".search-open").click();
        page.locator("#search-query").fill("글");
        page.keyboard().press("Enter");
        var reason = page.locator(".search-refused");
        assertThat(reason).hasText("3글자 이상인 낱말을 하나는 넣어 주세요.");
        assertThat(reason).isInViewport();
        assertThat(page.locator("#search-query")).isInViewport();
        assertThat(page.locator("#search-query")).hasValue("글");
        assertThat(page.locator(".search-open")).isHidden();
        var box = page.locator(".board-search").boundingBox();
        assertThat(reason.boundingBox().y).as("right under the box").isBetween(box.y + box.height - 1, box.y + box.height + 24);
        expectNoSidewaysScroll("refused search " + screen);
        screenshot("refused-search-" + screen);
    }

    @ParameterizedTest
    @CsvSource({"320, 90", "390, 160", "820, 400"})
    void theSearchFieldHasRoom(int width, int room) {
        openPhone(width);
        page.navigate(TALK);
        page.locator(".search-open").click();
        var words = page.locator("#search-query");
        assertThat(words.boundingBox().width).isGreaterThanOrEqualTo(room);
        expectNoSidewaysScroll("search opened " + width);
        words.fill("이야기");
        page.locator(".board-search button[type=submit]").click();
        assertThat(page.locator(".board-list-box > header .search-result")).containsText("12");
        assertThat(horn()).hasCount(0);
    }
}
