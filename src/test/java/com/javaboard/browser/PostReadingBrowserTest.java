package com.javaboard.browser;

import com.javaboard.domain.attachment.ArticleAttachment;
import com.javaboard.domain.attachment.StoredFile;
import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.ArticleComment;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardAttachments;
import com.javaboard.domain.board.BoardEditor;
import com.javaboard.domain.board.BoardGroup;
import com.javaboard.domain.board.BoardSettings;
import com.javaboard.domain.board.BoardVoting;
import com.javaboard.domain.board.ContentFormat;
import com.javaboard.domain.board.DeletedCommentDisplay;
import com.javaboard.domain.board.ImagePosition;
import com.javaboard.domain.common.ImageType;
import com.javaboard.domain.common.Sha256;
import com.javaboard.domain.editor.EditorImage;
import com.javaboard.domain.link.LinkDetail;
import com.javaboard.domain.link.LinkSummary;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclPolicy;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.dto.board.LinkBox;
import com.javaboard.service.linksummary.LinkSummarySettings;
import com.javaboard.support.BrowserTest;
import com.javaboard.support.BrowserTestSupport;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Route;
import com.microsoft.playwright.options.WaitUntilState;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * Reading one post in headless Chromium: words stay whole at the ends of the lines (title, text, comments and the narrow
 * columns of a phone's table), the letters of a code block are as large as those of code within a line, the columns of a
 * program's output stand in line, a heading stands nearer to the text it opens, and on a wide screen all of a standing
 * picture is seen at once.
 */
@BrowserTest
class PostReadingBrowserTest extends BrowserTestSupport {

    private static final String BOARD = "/boards/brp_board";
    /** Longer than a line: this one is cut, so that it does not widen the page. */
    private static final String ENDLESS = "가나다라마바사".repeat(12);
    private static final String FOREIGN = "https://news.brp.example.com/new-card-draws-less-power-than-anyone-thought";
    private static final String SKIPPED = "https://news.reading.example.com/politics/1";
    private static final String ON_X = "https://x.com/hong/status/2006412345678901234";
    private static final String ON_THREADS = "https://www.threads.com/@hong.gildong/post/DAbc12xyz_9";
    private static final String OUTPUT = """
            ID# ATTRIBUTE_NAME          FLAG     VALUE WORST THRESH TYPE      UPDATED  WHEN_FAILED RAW_VALUE
              1 Raw_Read_Error_Rate     0x000f   083   064   044    Pre-fail  Always       -       193582341
            197 Current_Pending_Sector  0x0012   100   100   000    Old_age   Always       -       000000008""";

    /** A picture's width and height in pixels. */
    private record Size(double width, double height) {
    }

    private static final Size STANDING = new Size(800, 1067);
    private static final Size LYING = new Size(800, 600);
    private static final Size LONG_CAPTURE = new Size(700, 3500);

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private EntityManager entityManager;

    /** The pictures by their addresses. */
    private final Map<String, Size> pictures = new HashMap<>();
    private long textPost;
    private long outputPost;
    private long tablePost;
    private long picturePost;
    private long linkPost;
    private long authorsPost;

    @BeforeAll
    void seed() {
        var writer = members().member("browser-post-writer", null, "사용기글쓴이");
        transactionTemplate.executeWithoutResult(status -> {
            var group = new BoardGroup("brp_group", "글 읽기 그룹", 0, true);
            entityManager.persist(group);
            for (var permission : List.of(AclPermission.LIST, AclPermission.READ, AclPermission.DOWNLOAD)) {
                entityManager.persist(AclPolicy.allow("BOARD_GROUP", String.valueOf(group.getId()), permission,
                        AclSubjectType.LEVEL, "1"));
            }
            var board = new Board(group, "brp_board", new BoardSettings("글 읽기", null, 15,
                    DeletedCommentDisplay.SHOW_TEXT, 0, true, BoardVoting.OFF, false, false,
                    new BoardAttachments(true, 5, 5120, "", false, ImagePosition.TOP, 800, true),
                    new BoardEditor(ContentFormat.RICH)));
            entityManager.persist(board);

            var text = Article.post(board, writer, "십 년 동안 켜 둔 서버 두 대를 한 대로 합치면서 배운 이야기",
                    "회사에서 십 년 넘게 쓰던 서버를 이번에 은퇴시키고 새로 들인 과정을 정리해 봅니다. ".repeat(6) + ENDLESS, false);
            textPost = save(text);
            entityManager.persist(ArticleComment.on(text, writer, "창고에 있는 것도 켜 보세요. 의외로 멀쩡하게 돌아갈 때가 많습니다. ".repeat(3)));
            entityManager.persist(ArticleComment.on(text, writer, ENDLESS));

            var output = Article.post(board, writer, "디스크 로그 좀 봐 주세요", "이렇게 나옵니다.\n\n" + OUTPUT + "\n\n바꿔야 할까요?", false);
            outputPost = save(output);
            entityManager.persist(ArticleComment.on(output, writer, "제 것도 이렇습니다.\n" + OUTPUT));

            var table = Article.post(board, writer, "저장소를 바꾸고 재 본 결과", "본문", false);
            write(table, node("paragraph", "", "{\"type\":\"text\",\"text\":\"zpool\",\"marks\":[{\"type\":\"code\"}]}"),
                    node("codeBlock", "", text("zpool status")), node("heading", "\"level\":2", text("구성")),
                    node("paragraph", "", text("바꾸기 전과 바꾼 뒤입니다.")), node("table", "",
                            row("tableHeader", "항목", "이전", "이후", "비고"),
                            row("tableCell", "디스크", "4TB HDD 네 개", "2TB NVMe 네 개", "전원이 갑자기 꺼져도 쓰던 자료를 지키는 제품은 아닙니다"),
                            row("tableCell", "네트워크", "1G", "10G", "스위치와 케이블까지 한꺼번에 바꿨습니다")));
            tablePost = save(table);

            var linked = Article.post(board, writer, "해외 기사 하나", "이것 보세요\n" + FOREIGN, false);
            linkPost = save(linked);
            var summary = new LinkSummary(Sha256.hex(FOREIGN));
            summary.tried(Instant.now(), Instant.now(), true, "Hardware News", "새 카드 3월 공개", "전력을 줄인 카드가 나옴");
            entityManager.persist(summary);
            var detail = new LinkDetail(Sha256.hex(FOREIGN));
            detail.tried(Instant.now(), List.of("새 카드는 3월에 나온다.", "전력은 600W로 <b>줄었다</b>. " + "공기로 식히는 서버에도 들어간다. ".repeat(4)));
            entityManager.persist(detail);

            var authors = Article.post(board, writer, "누구 글인지", "관련 글 모았습니다.\n" + ON_X + "\n" + ON_THREADS + "\n" + SKIPPED + "\n다들 어떻게 보시나요?", false);
            authorsPost = save(authors);
            entityManager.persist(ArticleComment.on(authors, writer, "여기도 보세요\n" + ON_THREADS + "?" + "igshid=abcdefghij&".repeat(12)));
            var skipped = new LinkSummary(Sha256.hex(SKIPPED));
            skipped.tried(Instant.now(), Instant.now(), false, "가나신문", "국회 본회의, 새해 예산안 처리", null);
            entityManager.persist(skipped);
            for (var author : List.of(List.of(ON_X, "X, 홍길동"), List.of(ON_THREADS, "스레드, @hong.gildong"))) {
                var post = new LinkSummary(Sha256.hex(author.getFirst()));
                post.tried(Instant.now(), null, false, author.getLast(), null, null);
                entityManager.persist(post);
            }

            var pictured = Article.post(board, writer, "선반을 새로 짰습니다", "사진", false);
            picturePost = save(pictured);
            write(pictured, Stream.of(STANDING, LYING, LONG_CAPTURE).map(size -> {
                var picture = new EditorImage(board.getId(), writer.getId(), file(size))
                        .copyTo(board.getId(), picturePost, file(size));
                entityManager.persist(picture);
                pictures.put(BOARD + "/images/" + picture.getId(), size);
                return node("image", "\"id\":" + picture.getId());
            }).toArray(String[]::new));
            var attached = new ArticleAttachment(board.getId(), picturePost, 0, file(STANDING));
            entityManager.persist(attached);
            pictures.put(BOARD + "/" + picturePost + "/files/" + attached.getId() + "/image", STANDING);
        });
        jdbcTemplate.update("UPDATE articles SET comment_count = 2 WHERE id = ?", textPost);
        jdbcTemplate.update("UPDATE articles SET comment_count = 1 WHERE id = ?", outputPost);
    }

    private long save(Article article) {
        entityManager.persist(article);
        article.startThread();
        return article.getId();
    }

    /** Written with the web editor: these nodes are its document. */
    private static void write(Article article, String... nodes) {
        article.useFormat(ContentFormat.RICH, node("doc", "", nodes));
    }

    private static String node(String type, String attributes, String... content) {
        return "{\"type\":\"" + type + "\",\"attrs\":{" + attributes + "},\"content\":[" + String.join(",", content) + "]}";
    }

    private static String text(String text) {
        return "{\"type\":\"text\",\"text\":\"" + text + "\"}";
    }

    private static String row(String cell, String... texts) {
        return node("tableRow", "", Stream.of(texts).map(text -> node(cell, "", node("paragraph", "", text(text))))
                .toArray(String[]::new));
    }

    private static StoredFile file(Size size) {
        return new StoredFile("brp-" + UUID.randomUUID(), "사진.png", 1_000, ImageType.PNG, (int) size.width(),
                (int) size.height(), null);
    }

    private void open(int width, int height) {
        openPage(new Browser.NewContextOptions().setViewportSize(width, height).setIsMobile(width < 1024));
    }

    @ParameterizedTest
    @ValueSource(ints = {360, 1280})
    @SuppressWarnings("unchecked")
    void wordsStayWholeAtTheEndsOfTheLines(int width) {
        open(width, 800);
        for (long post : List.of(textPost, tablePost)) {
            page.navigate(BOARD + "/" + post);
            screenshot("post-reading-" + (post == textPost ? "text-" : "table-") + width);
            var cut = (List<String>) page.evaluate("""
                    () => {
                        const cut = [];
                        for (const box of document.querySelectorAll("#article-title, .article-content, .comment-content")) {
                            const texts = document.createTreeWalker(box, NodeFilter.SHOW_TEXT);
                            while (texts.nextNode()) {
                                for (const {0: word, index} of texts.currentNode.data.matchAll(/\\S+/g)) {
                                    const range = document.createRange();
                                    range.setStart(texts.currentNode, index);
                                    range.setEnd(texts.currentNode, index + word.length);
                                    if (new Set([...range.getClientRects()].map(part => part.top)).size > 1) {
                                        cut.push(word);
                                    }
                                }
                            }
                        }
                        return cut;
                    }""");
            assertThat(cut).isSubsetOf(ENDLESS);
            expectNoSidewaysScroll("a post's text, " + width);
        }
    }

    /** Titles, text, dates and buttons alike (site.css, --jb-text-size); only the marks beside a name or a title, "더보기" of the
     *  home page's boxes (user decision 2026-12-26), the authors and dates in those boxes, the count beside a board's name
     *  and, on a wide screen, the numbers, dates and views of its list, and the login page's words around its
     *  boxes (2026-12-27) and the words in the small squares of a comment's buttons and, on a phone, a post's (2026-12-31) and the small words of the sign-up's agreements are smaller, and the sign-up's title,
     *  like the SNS sign-up's, is larger (2027-01-01). */
    @ParameterizedTest
    @ValueSource(ints = {360, 1280})
    void everyTextIsOneSize(int width) {
        open(width, 800);
        for (var path : List.of("/", BOARD, BOARD + "/" + textPost, BOARD + "/" + outputPost, BOARD + "/" + tablePost, "/login",
                "/register")) {
            page.navigate(path);
            assertThat((List<?>) page.evaluate("""
                    () => {
                        const others = [];
                        const texts = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT);
                        while (texts.nextNode()) {
                            const text = texts.currentNode.data.trim(), at = texts.currentNode.parentElement;
                            if (!text || !at.getClientRects().length || at.closest(
                                    "script, .sr-only, .level-mark, .comment-mark, .fresh-mark, .since-mark, .board-mark, .row-date, .row-author, .row-facts, .sign-in-boxes, .faint-choice, .login-links, .article-row > a > .text-mark, .quick-icon, #site-header, #phone-bar, #content a[aria-label$=더보기]")) continue;
                            const size = getComputedStyle(at).fontSize;
                            if (at.closest(".social-join-title")) {
                                if (size !== "18px") others.push(size + " " + text);
                                continue;
                            }
                            if (size !== (at.closest(".board-total") && innerWidth >= 1024
                                    || at.closest("article > header dl, .comment-author, .comment-time, .comment-edited")
                                    || at.closest(".policy-consent :is(.text-mark, label > .text-xs, .policy-note, [data-policy-dialog])")
                                    || at.closest(".word-box.is-low")
                                    || innerWidth < 640 && at.closest(".word-box") ? "12px" : "14px")) others.push(size + " " + text);
                        }
                        return others;
                    }""")).as(path + ", " + width).isEmpty();
        }
        for (var path : List.of(BOARD, BOARD + "/" + tablePost, "/register", "/login")) {
            page.navigate(path);
            assertThat((List<?>) page.evaluate("""
                    () => [...document.querySelectorAll("input, textarea, select")].filter(field => field.getClientRects().length)
                            .filter(field => getComputedStyle(field).fontSize !== "14px").map(field => field.name)""")).as("fields of " + path).isEmpty();
        }
        assertThat((String) page.evaluate("""
                () => [...document.styleSheets].flatMap(sheet => [...sheet.cssRules]).filter(rule => rule instanceof CSSSupportsRule
                        && rule.conditionText.includes("-webkit-touch-callout")).map(rule => rule.cssText).join()"""))
                .as("an iPhone zooms in on fields under 16px").contains("--jb-field-size: 16px");
        page.evaluate("document.documentElement.style.setProperty('--jb-button-size', '17px')");
        assertThat(page.locator("#sign-in button[type=submit]").evaluate("button => getComputedStyle(button).fontSize"))
                .as("one place sets the buttons' size").isEqualTo("17px");
    }

    /** "AI 요약" of a link opens its summary; for a page in English more follows, asked for until it comes and then only folded. */
    @ParameterizedTest
    @ValueSource(ints = {360, 1280})
    void aForeignLinkOpensForMoreInKorean(int width) {
        siteSettings().put(LinkSummarySettings.ENABLED_KEY, true);
        siteSettings().put(LinkSummarySettings.DETAIL_KEY, true);
        try {
            open(width, 800);
            var held = new ArrayList<Route>();
            page.route("**/link-detail?*", held::add);
            page.navigate(BOARD + "/" + linkPost);
            var button = page.locator(".link-box-ai");
            var summary = page.locator(".link-box-text");
            var detail = page.locator(".link-box-detail");
            assertThat(button).hasText("AI 요약");
            assertThat(summary).isHidden();
            var source = page.locator(".link-box-head > span").first().boundingBox();
            assertThat(button.boundingBox().x).as("right after the source").isCloseTo(source.x + source.width, within(1.5));
            assertThat(button.boundingBox().height).as("room for a finger").isGreaterThanOrEqualTo(28);
            button.click();
            assertThat(summary).isVisible();
            assertThat(detail).hasText("원문을 읽고 정리하는 중...");
            button.click();
            assertThat(summary).isHidden();
            expectBrokenRequest();
            held.getFirst().abort();
            assertThat(detail).hasCount(0);
            button.click();
            page.waitForCondition(() -> held.size() == 2);
            held.getLast().resume();
            assertThat(detail.locator("li")).hasCount(2);
            assertThat(detail).containsText("<b>줄었다</b>");
            assertThat(button).hasAttribute("aria-expanded", "true");
            expectNoSidewaysScroll("a link's detail, " + width);
            screenshot("link-detail-" + width);
            button.click();
            assertThat(detail).isHidden();
            button.click();
            assertThat(detail).isVisible();
            assertThat(held).as("asked once").hasSize(2);

            // What the author, being an administrator too, may press stands on the same line.
            var html = new LinkBox("https://news.example.com/a", "네이버 뉴스, 매일경제", "메모리 값 올라", "4분기 D램 값 12% 상승", false, null).html(new LinkBox.Removal(true, true));
            page.locator(".link-box").evaluate("(box, html) => { box.outerHTML = html; }", html);
            var everywhere = page.locator(".link-box-off");
            assertThat(everywhere).isHidden();
            button.evaluate("button => { button.setAttribute('aria-expanded', 'true'); }");
            assertThat(everywhere).isVisible();
            var line = button.boundingBox().y + button.boundingBox().height / 2;
            for (var one : List.of(page.locator(".link-box-remove"), everywhere)) {
                assertThat(one.boundingBox().y + one.boundingBox().height / 2).as("on the source's line; the last one may take the next on a phone")
                        .isBetween(line - 3, line + (width < 640 && one == everywhere ? 30 : 3));
            }
            expectNoSidewaysScroll("a link's buttons, " + width);
        } finally {
            siteSettings().put(LinkSummarySettings.ENABLED_KEY, false);
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {360, 1280})
    void aLinkWithoutASummaryHasNothingToOpen(int width) {
        siteSettings().put(LinkSummarySettings.ENABLED_KEY, true);
        try {
            open(width, 800);
            page.navigate(BOARD + "/" + authorsPost);
            assertThat(page.locator(".link-box-about")).hasText(new String[]{"X, 홍길동", "스레드, @hong.gildong", "가나신문국회 본회의, 새해 예산안 처리"});
            assertThat(page.locator(".link-box-title")).hasCount(1);
            assertThat(page.locator(".link-box-ai, .link-box-text")).hasCount(0);
            var inComment = page.locator(".comment-content a, [id^=comment-] a.short-address").first();
            assertThat(inComment.boundingBox().height).as("a long address in a comment is one line, cut short").isLessThan(30);
            assertThat(inComment.boundingBox().width).as("shorter on a phone, so that a sentence goes on beside it").isBetween(width < 640 ? 200.0 : 300.0, width < 640 ? 224.0 : 384.0);
            expectNoSidewaysScroll("whose posts, " + width);
            screenshot("link-authors-" + width);
        } finally {
            siteSettings().put(LinkSummarySettings.ENABLED_KEY, false);
        }
    }

    /** The rows are equally long, so their last letters stand one under the other. On a phone the box scrolls, not the page. */
    @ParameterizedTest
    @ValueSource(ints = {360, 1280})
    void aProgramsOutputKeepsItsColumns(int width) {
        open(width, 800);
        page.navigate(BOARD + "/" + outputPost);
        screenshot("post-reading-output-" + width);
        for (var box : List.of(page.locator(".article-content pre"), page.locator(".comment-content pre"))) {
            assertThat((Double) box.evaluate("""
                    box => {
                        const text = box.firstChild, ends = [];
                        for (let end = text.data.indexOf("\\n"); ends.length < 3; end = text.data.indexOf("\\n", end + 1)) {
                            const last = end < 0 ? text.data.length : end;
                            const range = document.createRange();
                            range.setStart(text, last - 1);
                            range.setEnd(text, last);
                            ends.push(range.getBoundingClientRect().right);
                        }
                        return Math.max(...ends) - Math.min(...ends) + 0.0001;
                    }""")).isLessThan(1);
            if (width == 360) {
                assertThat((Boolean) box.evaluate("box => box.scrollWidth > box.clientWidth")).as("the box scrolls").isTrue();
            }
        }
        expectNoSidewaysScroll("a program's output, " + width);
    }

    @Test
    void codeIsAsLargeInABlockAndAHeadingStandsByItsText() {
        open(1280, 800);
        page.navigate(BOARD + "/" + tablePost);
        var letters = "code => getComputedStyle(code).fontSize";
        assertThat(page.locator(".rich-content pre code").evaluate(letters))
                .isEqualTo(page.locator(".rich-content p code").evaluate(letters));
        var before = page.locator(".rich-content pre").boundingBox();
        var heading = page.locator(".rich-content h2").boundingBox();
        var after = page.locator(".rich-content h2 + p").boundingBox();
        assertThat(heading.y - before.y - before.height).as("the gap above the heading")
                .isGreaterThan(2 * (after.y - heading.y - heading.height));
    }

    /** And the page keeps the right room for the pictures before they arrive. */
    @Test
    void aStandingPictureIsSeenWholeOnAWideScreen() {
        open(1280, 800);
        var waiting = new ArrayList<Route>();
        page.route(this::isPicture, waiting::add);
        page.navigate(BOARD + "/" + picturePost, new Page.NavigateOptions().setWaitUntil(WaitUntilState.DOMCONTENTLOADED));
        var before = shown();
        page.unroute(this::isPicture);
        page.route(this::isPicture, this::send);
        waiting.forEach(this::send);
        page.waitForFunction("() => document.querySelector('.article-content img').naturalWidth > 0");
        var after = shown();
        screenshot("post-reading-pictures");
        assertThat(after).as("nothing moves when a picture arrives").isEqualTo(before);

        double line = textWidth();
        assertThat(after.subList(0, 2)).as("attached, and in the text").allSatisfy(standing -> {
            assertThat(standing.height()).isCloseTo(0.88 * 800, within(1.0));
            assertThat(standing.width() / standing.height()).isCloseTo(STANDING.width() / STANDING.height(), within(0.01));
        });
        assertThat(after.get(2).width()).as("a lying one keeps its width").isCloseTo(line, within(1.0));
        assertThat(after.get(3)).as("a long capture is read from top to bottom, at its own size").isEqualTo(LONG_CAPTURE);
        assertThat(page.locator(".rich-original").evaluateAll("""
                links => links.map(link => link.offsetWidth - link.firstElementChild.offsetWidth)
                """)).as("a click beside a picture opens nothing").isEqualTo(List.of(0, 0));
    }

    @Test
    void picturesAreAsWideAsThePhonesText() {
        open(360, 740);
        page.route(this::isPicture, this::send);
        page.navigate(BOARD + "/" + picturePost);
        double line = textWidth();
        assertThat(shown()).allSatisfy(picture -> assertThat(picture.width()).isCloseTo(line, within(1.0)));
        expectNoSidewaysScroll("pictures on a phone");
    }

    /** The long capture is 700 wide: whole on a wide screen, shrunk on a phone. */
    @Test
    void onlyAPictureShownSmallerThanItIsOpensInAWindow() {
        open(1280, 800);
        page.route(this::isPicture, this::send);
        page.navigate(BOARD + "/" + picturePost);
        var window = page.locator("dialog.photo-window");
        assertThat(pictures().nth(2)).not().hasAttribute("role", "button");
        pictures().nth(2).click(new Locator.ClickOptions().setPosition(100, 100));
        assertThat(window).hasCount(0);
        // The attached one is shrunk to the screen's height; the keyboard opens it too.
        var attached = page.locator(".attachment-image img");
        assertThat(attached).hasAttribute("role", "button");
        attached.press("Enter");
        assertThat(window).isVisible();
        page.keyboard().press("Escape");
        assertThat(window).isHidden();
        assertThat(attached).isFocused();

        open(360, 740);
        page.route(this::isPicture, this::send);
        page.navigate(BOARD + "/" + picturePost);
        assertThat(pictures().nth(2)).hasAttribute("role", "button");
        pictures().nth(2).click(new Locator.ClickOptions().setPosition(100, 100));
        assertThat(page.locator("dialog.photo-window img")).isVisible();
        expectNoSidewaysScroll("a picture in a window on a phone");
    }

    private Locator pictures() {
        return page.locator(".article-content img");
    }

    private double textWidth() {
        return ((Number) page.locator(".article-content").evaluate("""
                text => text.clientWidth - parseFloat(getComputedStyle(text).paddingLeft) - parseFloat(getComputedStyle(text).paddingRight)
                """)).doubleValue();
    }

    /** The sizes the pictures have on the page: the attached one above the text, then those in it. */
    private List<Size> shown() {
        return page.locator(".attachment-image img, .article-content img").all().stream().map(picture -> {
            var box = picture.boundingBox();
            return new Size(box.width, box.height);
        }).collect(Collectors.toList());
    }

    private boolean isPicture(String url) {
        return pictureAt(url).isPresent();
    }

    private Optional<Size> pictureAt(String url) {
        return pictures.entrySet().stream().filter(picture -> url.replaceAll("\\?.*", "").endsWith(picture.getKey()))
                .map(Map.Entry::getValue).findFirst();
    }

    /** Answers with an empty picture of the right shape (the test's pictures have no files). */
    private void send(Route route) {
        var size = pictureAt(route.request().url()).orElseThrow();
        var out = new ByteArrayOutputStream();
        try {
            ImageIO.write(new BufferedImage((int) size.width(), (int) size.height(), BufferedImage.TYPE_BYTE_GRAY), "png", out);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        route.fulfill(new Route.FulfillOptions().setContentType("image/png").setBodyBytes(out.toByteArray()));
    }
}
