package com.javaboard.browser;

import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.ArticleComment;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardGroup;
import com.javaboard.domain.board.BoardSettings;
import com.javaboard.domain.board.DeletedCommentDisplay;
import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclPolicy;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.support.BrowserTest;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.support.BrowserTestSupport;
import com.javaboard.support.TestSettings;
import com.microsoft.playwright.assertions.LocatorAssertions;
import com.javaboard.support.TestPictures;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Route;
import com.microsoft.playwright.assertions.LocatorAssertions.IsInViewportOptions;
import com.microsoft.playwright.options.FilePayload;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Pattern;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * Writing comments in headless Chromium, on a phone and a desktop: a refused secret comment stays secret, a comment come
 * to is shown with the one it answers, a large or copied photo is sent with its progress and stays when it is refused,
 * signing in comes back to the text box, text being written is asked about before it is lost, and deleting keeps the
 * reader's place. Usernames start with "browser-comment-".
 */
@BrowserTest
class CommentWritingBrowserTest extends BrowserTestSupport {

    private static final String WRITER = "browser-comment-writer";
    private static final String PASSWORD = "Br0wser!comment";
    private static final String BOARD = "bcw_talk";
    /** The largest photo of the board, small enough that a test's picture is over it. */
    private static final int MAX_BYTES = 1500 * 1024;
    private static final IsInViewportOptions WHOLE = new IsInViewportOptions().setRatio(1);

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private SiteSettingRepository siteSettingRepository;

    @Autowired
    private SettingCache settingCache;

    private Board board;
    private User writer;
    private User other;

    /** A post with comments: its address and their ids, oldest first. */
    private record Post(String path, List<Long> comments) {
    }

    @BeforeAll
    void seed() {
        writer = members().member(WRITER, PASSWORD, "댓글쓰는이");
        other = members().member("browser-comment-other", null, "먼저쓴이");
        transactionTemplate.executeWithoutResult(status -> {
            var group = new BoardGroup("bcw_group", "댓글 쓰기 그룹", 0, true);
            entityManager.persist(group);
            for (var rule : Map.of(AclPermission.LIST, "1", AclPermission.READ, "1", AclPermission.WRITE, "2",
                    AclPermission.COMMENT, "2").entrySet()) {
                entityManager.persist(AclPolicy.allow("BOARD_GROUP", String.valueOf(group.getId()), rule.getKey(),
                        AclSubjectType.LEVEL, rule.getValue()));
            }
            board = new Board(group, BOARD, new BoardSettings("댓글 쓰기", null, 15, DeletedCommentDisplay.SHOW_TEXT, 0, true));
            entityManager.persist(board);
        });
        jdbcTemplate.update("UPDATE boards SET comment_photos = true, comment_videos = true, secret_mode = 'OPTIONAL', "
                + "attachment_max_kb = ?, use_scrap = true WHERE code = ?", MAX_BYTES / 1024, BOARD);
    }

    /** A post with this many comments; the ones at {@code mine} are the writer's. */
    private Post post(String title, int count, Integer... mine) {
        return postBy(other, title, count, mine);
    }

    private Post postBy(User author, String title, int count, Integer... mine) {
        return transactionTemplate.execute(status -> {
            var article = Article.post(entityManager.getReference(Board.class, board.getId()), author, title, "본문입니다.", false);
            entityManager.persist(article);
            article.startThread();
            var ids = new ArrayList<Long>();
            for (int i = 0; i < count; i++) {
                var comment = ArticleComment.on(article, List.of(mine).contains(i) ? writer : other, (i + 1) + "번째 댓글입니다.");
                entityManager.persist(comment);
                ids.add(comment.getId());
            }
            return new Post("/boards/" + BOARD + "/" + article.getId(), ids);
        });
    }

    private long reply(long comment, User author, String text) {
        return transactionTemplate.execute(status -> {
            var reply = ArticleComment.replyTo(entityManager.find(ArticleComment.class, comment), author, text);
            entityManager.persist(reply);
            return reply.getId();
        });
    }

    private void open(String screen) {
        openPage(screen.equals("mobile")
                ? new Browser.NewContextOptions().setViewportSize(390, 780).setIsMobile(true).setHasTouch(true)
                : new Browser.NewContextOptions().setViewportSize(1280, 680));
    }

    private void openAsWriter(String screen) {
        open(screen);
        signInAs(WRITER, PASSWORD);
    }

    private Locator comment(long id) {
        return page.locator("#comment-" + id);
    }

    private Locator newComment() {
        return page.locator("#comment-form textarea");
    }

    private Locator send() {
        return page.locator("#comment-form button[type=submit]");
    }

    private static double top(Locator element) {
        return element.boundingBox().y;
    }

    /** Puts a tall picture into the comment, {@code leaving} for the top of the page just before, and waits until all is still. */
    private void latePicture(long comment, boolean leaving) {
        comment(comment).locator(".comment-content").first().evaluate("""
                (text, leaving) => new Promise(still => {
                    if (leaving) {
                        scrollTo(0, 0);
                    }
                    const picture = new Image(60, 500);
                    picture.onload = () => requestAnimationFrame(() => requestAnimationFrame(still));
                    picture.src = "data:image/gif;base64,R0lGODlhAQABAAAAACwAAAAAAQABAAA=";
                    text.after(picture);
                })""", leaving);
    }

    /**
     * Who may not write yet is told before writing: the comment box is closed and opens by itself when they
     * may, 답글 of a comment and the list's 글쓰기 say so beside the button.
     */
    @ParameterizedTest
    @ValueSource(strings = {"mobile", "desktop"})
    void aMemberWhoMustWaitIsToldBeforeWriting(String screen) {
        var post = post("기다렸다 쓰는 댓글 " + screen, 1);
        openAsWriter(screen);
        page.navigate(post.path());
        newComment().fill("제한에 걸리기 전의 댓글");
        send().click();
        assertThat(comment(post.comments().getFirst() + 1)).containsText("제한에 걸리기 전의 댓글");

        var limits = new TestSettings(siteSettingRepository, settingCache);
        try {
            limits.set("posting.comment_limits", "15초 1");
            limits.set("posting.article_wait", "1일");
            page.navigate(post.path());
            var wait = page.locator("#comment-write .write-wait");
            assertThat(wait).containsText(Pattern.compile("15초에 1개까지 쓸 수 있습니다\\. \\d+초 뒤에 다시 쓸 수 있습니다\\."));
            assertThat(newComment()).isHidden();
            var toast = page.locator(".site-toast");
            comment(post.comments().getFirst()).locator("button[data-reply-to]").click();
            assertThat(toast).containsText("15초에 1개까지");
            assertThat(page.locator(".comment .comment-form textarea:visible")).hasCount(0);
            if (screen.equals("mobile")) {
                // 댓글 쓰기 over the comments says so too, where it is pressed.
                page.reload();
                page.locator(".to-comment-box").click();
                assertThat(toast).containsText("15초에 1개까지");
            }

            assertThat(newComment()).isVisible(new LocatorAssertions.IsVisibleOptions().setTimeout(20_000));
            assertThat(wait).hasCount(0);
            newComment().fill("기다렸다가 쓴 댓글");
            send().click();
            assertThat(page.locator("#comments")).containsText("기다렸다가 쓴 댓글");

            page.navigate("/boards/" + BOARD);
            page.locator("a[data-write-link]:visible").click();
            assertThat(toast).containsText("가입 후 1일이 지나야 글을 쓸 수 있습니다.");
            assertThat(page.url()).endsWith("/boards/" + BOARD);
        } finally {
            limits.restore();
        }
    }

    /** 댓글 닫기: too few comments of others is told on the spot, enough asks first; the box gives way to who closed them. */
    @ParameterizedTest
    @ValueSource(strings = {"mobile", "desktop"})
    void theAuthorClosesTheCommentsOfThePost(String screen) {
        jdbcTemplate.update("UPDATE boards SET author_closes_comments = TRUE, close_comments_from = 3 WHERE code = ?", BOARD);
        try {
            var post = postBy(writer, "댓글 닫기 " + screen, 4, 1, 3);
            openAsWriter(screen);
            page.navigate(post.path());
            openMore();
            var button = page.locator(".comments-close-button");
            button.click();
            assertThat(page.locator(".site-toast")).hasText("다른 회원의 댓글이 3개 이상일 때 닫을 수 있습니다. 지금은 2개입니다.");
            screenshot("comments-close-too-few-" + screen);

            reply(post.comments().getFirst(), other, "세 번째 댓글");
            page.navigate(post.path());
            openMore();
            button.click();
            page.locator("dialog[open] button:has-text('확인')").click();
            var notice = page.locator(".comments-closed");
            assertThat(notice).hasText("글쓴이가 댓글을 닫았습니다.");
            assertThat(newComment()).hasCount(0);
            assertThat(page.locator("button[data-reply-to]")).hasCount(0);
            expectNoSidewaysScroll("comments-closed-" + screen);
            screenshot("comments-closed-" + screen);

            openMore();
            assertThat(button).hasText("댓글 열기");
            button.click();
            assertThat(notice).hasCount(0);
            assertThat(newComment()).isVisible();
        } finally {
            jdbcTemplate.update("UPDATE boards SET author_closes_comments = FALSE, close_comments_from = 10 WHERE code = ?", BOARD);
        }
    }

    /** The day and the time stay in one piece: beside the name, or under it on a phone; on a wide screen the post's link button stays at the right. */
    @ParameterizedTest
    @ValueSource(strings = {"mobile", "desktop"})
    void timesWithTheirDayFitTheNameLine(String screen) {
        var post = post("연월일 시각", 1);
        jdbcTemplate.update("UPDATE articles SET created_at = DATEADD('HOUR', -2, created_at) WHERE id = ?",
                Long.valueOf(post.path().substring(post.path().lastIndexOf('/') + 1)));
        jdbcTemplate.update("UPDATE article_comments SET created_at = DATEADD('HOUR', -2, created_at) WHERE id = ?", post.comments().getFirst());
        openAsWriter(screen);
        page.navigate(post.path());

        var time = comment(post.comments().getFirst()).locator(".comment-time");
        assertThat(time).hasText(Pattern.compile("^\\d{4}-\\d{2}-\\d{2}( \\d{2}:\\d{2})?$"));
        assertThat(time.boundingBox().height).as("one line").isLessThan(30);
        assertThat(top(time.locator("xpath=..").getByText("수정됨"))).as("the marks go with the time").isCloseTo(top(time), within(6.0));
        // At the right, before the buttons of the comment; under the name where they leave no room (user decision 2026-12-27).
        var place = time.boundingBox();
        var buttons = comment(post.comments().getFirst()).locator(".comment-actions").boundingBox();
        var name = comment(post.comments().getFirst()).locator(".comment-author").boundingBox();
        if ("desktop".equals(screen)) {
            assertThat(buttons.x - (place.x + place.width)).as("beside the buttons").isBetween(0.0, 12.0);
        } else {
            assertThat(place.x + place.width).as("before the buttons").isLessThanOrEqualTo(buttons.x);
        }
        assertThat(place.x >= name.x + name.width || place.y >= name.y + name.height - 4).as("clear of the name").isTrue();
        // Who wrote it is as small and light as when, in the post and in its comments (user decision 2026-12-31).
        for (var author : List.of(page.locator("article > header .article-author"), comment(post.comments().getFirst()).locator(".comment-author"))) {
            assertThat(author).hasCSS("font-size", "12px");
            assertThat(author).hasCSS("font-weight", "400");
        }
        // Everything on such a line looks the same (user decision 2026-12-31).
        for (var line : List.of(page.locator("header:has(#article-title) dl > div:visible"),
                comment(post.comments().getFirst()).locator(".comment-author, .comment-time"))) {
            var looks = (List<?>) line.evaluateAll("""
                    all => all.map(one => { const css = getComputedStyle(one); return [css.fontSize, css.fontWeight, css.color].join(' '); })""");
            assertThat(looks).hasSizeGreaterThanOrEqualTo(2).allMatch(looks.getFirst()::equals);
        }
        if ("desktop".equals(screen)) { // A phone has it behind "…".
            var share = page.locator("header .post-share").boundingBox();
            var facts = page.locator("header:has(#article-title) dl").boundingBox();
            assertThat(share.x).isGreaterThanOrEqualTo(facts.x + facts.width);
            assertThat(share.y).isLessThan(facts.y + facts.height);
        }
        assertThat((Integer) page.evaluate("document.documentElement.scrollWidth - document.documentElement.clientWidth"))
                .as("nothing runs off the side").isLessThanOrEqualTo(0);
    }

    /** On a phone the time is as high as the "N" after the name, without one too; a wide screen's stays level with the buttons (user decision 2026-12-29). */
    @ParameterizedTest
    @ValueSource(strings = {"mobile", "desktop"})
    void timesAreAsHighAsTheNewMarkOnAPhone(String screen) {
        var post = post("날짜 높이", 2);
        jdbcTemplate.update("UPDATE article_comments SET created_at = DATEADD('DAY', -3, created_at) WHERE id = ?", post.comments().getLast());
        open(screen);
        page.navigate(post.path());

        var fresh = comment(post.comments().getFirst());
        var old = comment(post.comments().getLast());
        assertThat(old.locator(".fresh-mark")).hasCount(0);
        double raised = middle(fresh.locator(".comment-author")) - middle(fresh.locator(".comment-time"));
        assertThat(middle(old.locator(".comment-author")) - middle(old.locator(".comment-time"))).as("all alike").isCloseTo(raised, within(0.5));
        if ("mobile".equals(screen)) {
            assertThat(middle(fresh.locator(".comment-time"))).isCloseTo(middle(fresh.locator(".fresh-mark")), within(1.0));
            // Under a name that leaves it no room, it is clear of the name.
            fresh.locator(".comment-author").evaluate("name => name.style.width = '300px'");
            var name = fresh.locator(".comment-author").boundingBox();
            assertThat(top(fresh.locator(".comment-time"))).isGreaterThanOrEqualTo(name.y + name.height - 1);
        } else {
            assertThat(raised).isCloseTo(0, within(2.0));
        }
    }

    private static double middle(Locator element) {
        var box = element.boundingBox();
        return box.y + box.height / 2;
    }

    @ParameterizedTest
    @ValueSource(strings = {"mobile", "desktop"})
    void aRefusedSecretCommentStaysSecret(String screen) {
        openAsWriter(screen);
        page.navigate(post("비밀 댓글 " + screen, 1).path());
        var secret = page.locator("#comment-form input[name=secret]");
        var note = page.locator("#comment-form .comment-secret-note");
        var choice = page.locator("#comment-form .comment-secret-choice");
        assertThat(note).isHidden();
        newComment().focus(); // Until then a phone's box is one line.
        // As small and faint as 비밀글 of the writing screen.
        assertThat(choice).hasCSS("font-size", "12px");
        assertThat(choice).containsText("비밀글");
        // Over the right end of the box and its button, below the last comment (user decision 2026-12-27).
        var form = page.locator("#comment-form").boundingBox();
        var tick = secret.boundingBox();
        var tickBefore = tick.x;
        assertThat(tick.y + tick.height).as("over the box").isLessThan(page.locator("#comment-form .comment-box").boundingBox().y);
        assertThat(form.x + form.width - tick.x).as("at the right end").isLessThan(70);
        assertThat(top(secret)).isGreaterThan(top(page.locator(".comment-list")) + page.locator(".comment-list").boundingBox().height);
        assertThat(secret).hasCSS("border-top-color", style(choice, "color"));
        secret.check();
        assertThat(note).isVisible();
        assertThat(note).hasText("나와 관리자만 봅니다");
        assertThat(secret.boundingBox().x).as("the tick stays where it is").isCloseTo(tickBefore, within(1.0));
        newComment().fill("가".repeat(2_001));
        send().click();
        assertThat(page.locator("#comment-form-content-error")).containsText("2,000자");
        assertThat(secret).isChecked();
        assertThat(note).isVisible();
        screenshot("comment-secret-refused-" + screen);

        newComment().fill("전화번호를 지워 주세요.");
        send().click();
        page.waitForURL("**?c=*");
        var last = page.locator(".comment").last();
        assertThat(last.locator(".secret-mark")).isVisible();
        // The lock and the word of the tick that made it secret share the one faint tone.
        assertThat(last.locator(".secret-mark")).hasCSS("color", style(page.locator("#comment-form .faint-choice"), "color"));
        assertThat(secret).not().isChecked();
    }

    /** Where the board lets a post's author read secret comments, the forms say who reads one, and an answer to a secret one starts secret. */
    @ParameterizedTest
    @ValueSource(strings = {"mobile", "desktop"})
    void aSharedSecretCommentIsAnsweredInSecret(String screen) {
        jdbcTemplate.update("UPDATE boards SET secret_comments_shared = true WHERE code = ?", BOARD);
        try {
            var post = postBy(writer, "흥정 " + screen, 2);
            jdbcTemplate.update("UPDATE article_comments SET is_secret = true, secret_writer_id = ? WHERE id = ?",
                    writer.getId(), post.comments().get(0));
            openAsWriter(screen);
            page.navigate(post.path());
            assertThat(page.locator("#comment-" + post.comments().get(0))).containsText("1번째 댓글입니다.");
            for (int i = 0; i < 2; i++) {
                var comment = page.locator(".comment").nth(i);
                comment.locator(".comment-reply-button").click();
                var form = comment.locator("form:has(input[name=parentId])");
                var secret = form.locator("input[name=secret]");
                if (i == 0) {
                    assertThat(secret).isChecked();
                } else {
                    assertThat(secret).not().isChecked();
                    secret.check();
                }
                assertThat(form.locator(".comment-secret-note")).hasText("나와 먼저쓴이님, 관리자만 봅니다");
                assertThat(form.locator(".comment-secret-note")).isVisible();
                screenshot("comment-secret-shared-" + i + "-" + screen);
                comment.locator(".comment-reply-button").click();
            }
            assertThat((Integer) page.evaluate("document.documentElement.scrollWidth - document.documentElement.clientWidth"))
                    .as("nothing runs off the side").isLessThanOrEqualTo(0);

            page.locator(".comment").first().locator(".comment-reply-button").click();
            var form = page.locator(".comment").first().locator("form:has(input[name=parentId])");
            form.locator("textarea").fill("십일만원에 드릴게요.");
            form.locator("button[type=submit]").click();
            page.waitForURL("**?c=*");
            var answer = page.locator(".comment", new Page.LocatorOptions().setHasText("십일만원에 드릴게요."));
            assertThat(answer.locator(".secret-mark")).isVisible();
        } finally {
            jdbcTemplate.update("UPDATE boards SET secret_comments_shared = false WHERE code = ?", BOARD);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"mobile", "desktop"})
    void aCommentComeToIsShownWithTheOneItAnswers(String screen) {
        var post = post("답글 보기 " + screen, 40, 20);
        long answered = post.comments().get(20);
        long reply = reply(answered, other, "저도 그렇게 했습니다.");
        openAsWriter(screen);
        page.navigate(post.path() + "?c=" + reply);
        assertThat(comment(reply)).hasClass(Pattern.compile("\\bis-arrived\\b"));
        assertThat(comment(reply)).hasCSS("animation-name", "arrived");
        assertThat(page.locator(".is-arrived")).hasCount(1);
        assertThat(comment(answered)).isInViewport(WHOLE);
        assertThat(comment(reply)).isInViewport(WHOLE);
        double height = page.viewportSize().height;
        var box = comment(reply).boundingBox();
        assertThat(box.y + box.height / 2).as("in the middle of the screen").isCloseTo(height / 2, within(2.0));

        // A picture above it that comes late does not push it out of sight. Nor does it bring back a reader who has left by
        // the browser's own button to the top (no touch or key the page knows of), a while ago or at that moment.
        latePicture(answered, false);
        assertThat(comment(reply)).isInViewport(WHOLE);
        page.evaluate("() => new Promise(seen => { addEventListener('scroll', seen, { once: true }); scrollTo(0, 0); })");
        latePicture(answered, false);
        assertThat((Integer) page.evaluate("() => window.scrollY")).isZero();
        page.navigate(post.path() + "?c=" + answered);
        assertThat(comment(answered)).isInViewport(WHOLE);
        latePicture(answered - 1, true);
        assertThat((Integer) page.evaluate("() => window.scrollY")).isZero();

        // Answers in between: it is as low as its own comment needs.
        for (int i = 0; i < 4; i++) {
            reply(answered, other, "이어지는 답글 " + i);
        }
        long last = reply(answered, other, "마지막 답글입니다.");
        page.navigate(post.path() + "?c=" + last);
        assertThat(comment(answered)).isInViewport(WHOLE);
        assertThat(comment(last)).isInViewport(WHOLE);
        // Replies have no background of their own, so the tint tells the one come to.
        assertThat(comment(reply)).hasCSS("background-color", "rgba(0, 0, 0, 0)");
        // Not before: a picture of the whole page leaves a phone's page, with its bar at the foot, scrolled to the end.
        screenshot("comment-arrived-" + screen);

        // A comment just written or changed is come to the same way; loading again stays where the reader is.
        openMore(comment(answered));
        comment(answered).locator(".comment-edit-button").click();
        comment(answered).locator("textarea").first().fill("고친 댓글입니다.");
        comment(answered).locator("form[id^='edit-form-'] button[type=submit]").click();
        assertThat(comment(answered).locator(".comment-content")).hasText("고친 댓글입니다.");
        assertThat(comment(answered)).hasClass(Pattern.compile("\\bis-arrived\\b"));
        page.evaluate("() => window.scrollTo(0, 0)");
        page.waitForFunction("() => window.scrollY === 0");
        page.reload();
        assertThat(page.locator(".is-arrived")).hasCount(0);
        assertThat((Boolean) page.evaluate("() => window.scrollY < 50")).isTrue();
    }

    /** The post and its comments are one box with one line between them, clear on both sides (user decision 2026-12-27). */
    @ParameterizedTest
    @ValueSource(strings = {"mobile", "desktop"})
    void theCommentsAreTheLastPartOfThePostsBox(String screen) {
        openAsWriter(screen);
        page.navigate(post("한 상자 " + screen, 2).path());
        assertThat(page.locator("#content > article > #comments")).hasCount(1);
        var comments = page.locator("#comments");
        assertThat(comments).hasCSS("border-top-width", "desktop".equals(screen) ? "1px" : "0px");
        assertThat((String) comments.evaluate("part => getComputedStyle(part, '::before').borderTopWidth")).as("a phone's is as wide as the text")
                .isEqualTo("desktop".equals(screen) ? "0px" : "1px");
        assertThat(comments).hasCSS("box-shadow", "none");
        var line = top(comments);
        var buttons = page.locator("desktop".equals(screen) ? ".post-actions" : ".post-end").boundingBox();
        assertThat(line - (buttons.y + buttons.height)).as("room over the line")
                // A phone's icons have 10px of their own around them.
                .isGreaterThanOrEqualTo("desktop".equals(screen) ? 14 : 0);
        assertThat(Double.parseDouble(style(page.locator("#comments-title"), "padding-top").replace("px", "")))
                .as("room under the line").isGreaterThanOrEqualTo("desktop".equals(screen) ? 18 : 12);
        // The title stays in the background, the word and the number in the one faint tone, as 비밀글 is; on a phone it is one
        // of the page's names (user decision 2026-12-28).
        for (var part : List.of("#comments-title", "#comments-title .comment-count")) {
            if (!"desktop".equals(screen)) {
                assertThat(page.locator(part)).hasCSS("font-weight", "700");
                continue;
            }
            assertThat(page.locator(part)).hasCSS("font-weight", "400");
            assertThat(style(page.locator(part), "color")).as(part).isEqualTo(style(page.locator("#comment-form .faint-choice"), "color"));
        }
        screenshot("comments-one-box-" + screen);
    }

    /** What a reply says, and the box to answer it, start where its author's name does, not under the arrow (user decision 2026-12-27). */
    @ParameterizedTest
    @ValueSource(strings = {"mobile", "desktop"})
    void aReplysTextStartsWhereItsAuthorsNameDoes(String screen) {
        var post = post("답글 줄 맞춤 " + screen, 1);
        long reply = reply(post.comments().getFirst(), other, "@먼저쓴이 이름과 같은 자리에서 시작합니다.");
        openAsWriter(screen);
        page.navigate(post.path());
        var line = comment(reply);
        // The name with the level before it, where the theme shows one.
        double name = line.locator(".level-mark:visible, .comment-author").first().boundingBox().x;
        assertThat(line.locator(".comment-content").boundingBox().x).isCloseTo(name, within(1.0));
        // Clear of the name above it (user decision 2026-12-31).
        var author = line.locator(".comment-author").boundingBox();
        assertThat(line.locator(".comment-content").boundingBox().y - author.y - author.height).isCloseTo(6, within(1.5));
        if (screen.equals("mobile")) {
            assertThat(line.locator(".reply-arrow")).isHidden(); // Further in is enough on a phone.
            assertThat(name).isGreaterThan(comment(post.comments().getFirst()).locator(".comment-content").boundingBox().x + 10);
            return;
        }
        assertThat(line.locator(".reply-arrow")).hasCSS("width", "22px");
        assertThat(style(line.locator(".reply-arrow"), "stroke")).as("as pale as the edge of a box")
                .isEqualTo(style(page.locator("#comment-form .comment-box"), "border-top-color"));
        assertThat(line.locator(".reply-arrow").boundingBox().x).isLessThan(name - 10)
                // Its drawing starts 3.7px inside its box.
                .isGreaterThan(comment(post.comments().getFirst()).locator(".comment-content").boundingBox().x - 3);
        line.locator(".comment-reply-button").click();
        assertThat(line.locator(".comment-form .comment-box").boundingBox().x).isCloseTo(name, within(1.0));
        screenshot("comment-reply-line-" + screen);
    }

    /** Without a comment the box is near to "댓글 0", with 비밀글 in the same line, and on a wide screen the post's buttons stand clear of
        its text (user decision 2026-12-27). */
    @ParameterizedTest
    @ValueSource(strings = {"mobile", "desktop"})
    void theEmptyCommentsTitleIsNearItsBox(String screen) {
        openAsWriter(screen);
        page.navigate(post("첫 댓글 자리 " + screen, 0).path());
        if ("mobile".equals(screen)) { // One line until it is written in, and then as below.
            assertThat(page.locator("#comment-form .comment-box").boundingBox().height).isLessThan(50);
            assertThat(send()).isHidden();
            assertThat(page.locator("#comment-form input[name=secret]")).isHidden();
        }
        newComment().focus();
        var title = page.locator("#comments-title .comment-count").boundingBox();
        var box = page.locator("#comment-form .comment-box").boundingBox();
        assertThat(box.y - (title.y + title.height)).as("title to box").isBetween(6.0, 14.0);
        var tick = page.locator("#comment-form input[name=secret]").boundingBox();
        assertThat(tick.y + tick.height / 2).as("비밀글 in the line of the title").isCloseTo(title.y + title.height / 2, within(3.0));
        // Beside the box the button starts where the tick does; under it (a phone) the tick stays at the right end.
        var button = page.locator("#comment-form button[type=submit]").boundingBox();
        if ("desktop".equals(screen)) {
            assertThat(tick.x).as("비밀글 starts with the button").isCloseTo(button.x, within(1.0));
        } else {
            assertThat(tick.x).isGreaterThan(box.x + box.width / 2);
        }
        page.locator("#comment-form input[name=secret]").check();
        assertThat(page.locator("#comment-form input[name=secret]").boundingBox().x).as("its note does not push it").isCloseTo(tick.x, within(1.0));
        assertThat(style(page.locator(".post-actions"), "padding-top")).isEqualTo("desktop".equals(screen) ? "33.75px" : "0px");
        screenshot("comments-empty-" + screen);
    }

    /** The count is small and faint in the corner of the box, and long text ends over it (user decision 2026-12-27). */
    @ParameterizedTest
    @ValueSource(strings = {"mobile", "desktop"})
    void theCountIsInTheBoxAndNeverOverTheText(String screen) {
        openAsWriter(screen);
        page.navigate(post("글자 수 " + screen, 0).path());
        var count = page.locator("#comment-form .char-count");
        assertThat(count).hasText("0 / 2,000");
        assertThat(count).hasCSS("font-size", "12px");
        for (var text : List.of("짧은 댓글", "긴 댓글의 한 줄입니다.\n".repeat(60))) {
            newComment().fill(text);
            var box = page.locator("#comment-form .comment-box").boundingBox();
            var written = newComment().boundingBox();
            var place = count.boundingBox();
            assertThat(place.y).as("under the text").isGreaterThanOrEqualTo(written.y + written.height - 1);
            assertThat(place.y + place.height).as("in the box").isLessThanOrEqualTo(box.y + box.height);
            assertThat(box.height).as("no taller than most of the screen")
                    .isLessThanOrEqualTo(page.viewportSize().height * 0.6 + 1);
        }
        // Beside the count is the box too.
        page.locator("#article-title").click();
        count.click(new Locator.ClickOptions().setPosition(4, 4));
        assertThat(newComment()).isFocused();
        // Why a comment is refused is told in a small box by the whole box, over the page, and the whole box is tinted.
        newComment().fill("  ");
        send().click();
        var box = page.locator("#comment-form .comment-box");
        var tip = page.locator(".field-tip");
        assertThat(tip).isVisible();
        var foot = box.boundingBox().y + box.boundingBox().height;
        assertThat(tip.boundingBox()).matches(at -> at.y >= foot || at.y + at.height <= box.boundingBox().y, "beside the box, not on it");
        assertThat(style(box, "background-color")).isNotEqualTo(style(page.locator("#content > article"), "background-color"));
        screenshot("comment-count-" + screen);
    }

    /** On a phone the box is many screens below a long line of comments (user decision 2026-12-27). */
    @Test
    void onAPhoneTheTitleOfTheCommentsLeadsToTheTextBox() {
        var path = post("댓글이 많은 글", 30).path();
        openAsWriter("mobile");
        page.navigate(path);
        var link = page.locator(".to-comment-box");
        assertThat(link).hasAccessibleName("댓글 쓰기");
        assertThat(link.boundingBox().height).as("room for a finger").isGreaterThanOrEqualTo(44);
        assertThat(newComment()).not().isInViewport();
        link.click();
        assertThat(newComment()).isFocused();
        assertThat(newComment()).isInViewport(WHOLE);
        assertThat(page).hasURL(Pattern.compile(path + "$"));
        // What was typed there stays, and is not asked about, when it is pressed again.
        newComment().fill("쓰다가 위의 댓글을 다시 봅니다.");
        link.click();
        assertThat(newComment()).hasValue("쓰다가 위의 댓글을 다시 봅니다.");
        assertThat(newComment()).isInViewport(WHOLE);

        // Without comments the box is right there.
        page.navigate(post("댓글이 없는 글", 0).path());
        assertThat(newComment()).isVisible();
        assertThat(link).hasCount(0);

        openAsWriter("desktop");
        page.navigate(path);
        assertThat(page.locator(".to-comment-box")).isHidden();

        // Who may not write is not led there.
        open("mobile");
        page.navigate(path);
        assertThat(page.locator(".comment-sign-in")).isVisible();
        assertThat(page.locator(".to-comment-box")).hasCount(0);
    }

    @ParameterizedTest
    @ValueSource(strings = {"mobile", "desktop"})
    void aLargePhotoIsMadeSmallerAndSentWithItsProgress(String screen) {
        var picture = TestPictures.noise(1200, 900);
        assertThat(picture.length).as("too large as it is").isGreaterThan(MAX_BYTES);
        openAsWriter(screen);
        page.navigate(post("큰 사진 " + screen, 2).path());
        newComment().fill("거실에 이렇게 두었습니다.");
        var file = page.locator("#comment-form .comment-media-file");
        file.setInputFiles(new FilePayload("거실.png", "image/png", picture));
        assertThat(page.locator("#comment-form .comment-media-name")).hasText("사진 1장");
        assertThat(page.locator("#comment-form .comment-media-thumb[src]")).isVisible();
        assertThat((Integer) file.evaluate("input => input.files[0].size")).isBetween(1, MAX_BYTES);

        // The answer is held back, so the comment can be seen on its way. On a phone the photo is below the screen by then.
        var held = new AtomicReference<Route>();
        page.route("**/comments", route -> {
            if (!held.compareAndSet(null, route)) {
                route.resume();
            }
        });
        var chosen = page.locator("#comment-form .comment-media-chosen");
        if (screen.equals("desktop")) {
            chosen.evaluate("photo => photo.scrollIntoView({ block: 'center' })");
        }
        send().click();
        var toast = page.locator(".site-toast");
        assertThat(toast).containsText("사진");
        assertThat(toast.locator("progress.site-toast-bar")).isVisible();
        assertThat(page.locator("#comment-form")).hasAttribute("inert", "");
        assertThat(send()).hasText("올리는 중…");
        assertThat(toast).isInViewport(WHOLE);
        if (screen.equals("desktop")) {
            var photo = chosen.boundingBox();
            assertThat(top(toast)).as("right below the photo").isCloseTo(photo.y + photo.height, within(20.0));
        }
        screenshot("comment-photo-sending-" + screen);
        page.waitForCondition(() -> held.get() != null);
        held.get().resume();
        page.waitForURL("**?c=*");
        assertThat(page.locator(".comment").last().locator(".comment-photo img")).isVisible();
        assertThat(newComment()).hasValue("");
    }

    /** 수정: the photo stands under the box with "✕" and no camera; deleted, the camera comes to choose another (user decision 2026-12-29). */
    @ParameterizedTest
    @ValueSource(strings = {"mobile", "desktop"})
    void aPhotoIsDeletedAndChosenAgainWhileEditing(String screen) {
        openAsWriter(screen);
        page.navigate(post("사진 고치기 " + screen, 1).path());
        newComment().fill("사진을 잘못 넣었습니다.");
        page.locator("#comment-form .comment-media-file").setInputFiles(new FilePayload("앞.png", "image/png", TestPictures.png(600, 400)));
        assertThat(page.locator("#comment-form .comment-media-name")).hasText("사진 1장");
        send().click();
        page.waitForURL("**?c=*");
        var mine = page.locator(".comment").last();
        var before = mine.locator(".comment-photo img").getAttribute("src");

        openMore(mine);
        mine.locator(".comment-edit-button").click();
        var form = mine.locator("form[id^='edit-form-']");
        var camera = form.locator(".comment-media-photo");
        var chosen = form.locator(".comment-media-chosen");
        assertThat(chosen).isVisible();
        assertThat(camera).isHidden();
        assertThat(form.locator(".comment-media-video")).isHidden();
        screenshot("comment-edit-photo-1-" + screen);

        form.locator(".comment-media-clear").click();
        assertThat(chosen).isHidden();
        assertThat(camera).isVisible();
        assertThat(mine.locator(".comment-photo")).hasCSS("opacity", "0.35");
        screenshot("comment-edit-photo-2-" + screen);

        form.locator(".comment-media-file").setInputFiles(new FilePayload("뒤.png", "image/png", TestPictures.png(300, 500)));
        assertThat(form.locator(".comment-media-thumb[src^='data:'], .comment-media-thumb[src^='blob:']")).isVisible();
        assertThat(camera).isHidden();
        screenshot("comment-edit-photo-3-" + screen);
        form.locator("button[type=submit]").click();
        assertThat(mine.locator(".comment-photo img")).not().hasAttribute("src", before);
        assertThat(mine.locator(".comment-photo")).hasCSS("opacity", "1");

        openMore(mine);
        mine.locator(".comment-edit-button").click();
        form.locator(".comment-media-clear").click();
        form.locator("button[type=submit]").click();
        assertThat(mine.locator(".comment-photo")).hasCount(0);
        assertThat(mine).containsText("사진을 잘못 넣었습니다.");
    }

    /** 수정: a video link goes in, stands there with "✕", and is taken off again (user decision 2026-12-29). */
    @ParameterizedTest
    @ValueSource(strings = {"mobile", "desktop"})
    void aVideoLinkIsPutInAndDeletedWhileEditing(String screen) {
        openAsWriter(screen);
        page.navigate(post("링크 고치기 " + screen, 1).path());
        newComment().fill("링크를 빠뜨렸습니다.");
        send().click();
        page.waitForURL("**?c=*");
        var mine = page.locator(".comment").last();
        var form = mine.locator("form[id^='edit-form-']");
        var buttons = form.locator(".comment-media-buttons");
        openMore(mine);
        mine.locator(".comment-edit-button").click();
        assertThat(form.locator(".comment-media-photo")).isVisible();
        form.locator(".comment-media-video").click();
        form.locator(".comment-media-url input").fill("https://www.youtube.com/shorts/dQw4w9WgXcQ");
        form.locator(".comment-media-add").click();
        assertThat(form.locator(".comment-media-name")).hasText("▶ 유튜브 쇼츠");
        assertThat(buttons).isHidden();
        form.locator("button[type=submit]").click();
        assertThat(mine.locator(".comment-video")).hasCount(1);

        openMore(mine);
        mine.locator(".comment-edit-button").click();
        assertThat(form.locator(".comment-media-name")).hasText("▶ 유튜브 쇼츠");
        assertThat(buttons).isHidden();
        screenshot("comment-edit-video-1-" + screen);
        form.locator(".comment-media-clear").click();
        assertThat(buttons).isVisible();
        assertThat(mine.locator(".comment-video")).hasCSS("opacity", "0.35");
        screenshot("comment-edit-video-2-" + screen);
        form.locator("button[type=submit]").click();
        assertThat(mine.locator(".comment-video")).hasCount(0);
        assertThat(mine).containsText("링크를 빠뜨렸습니다.");
    }

    @Test
    void aShrunkPhotoOpensInAWindowOverThePost() {
        openAsWriter("desktop");
        jdbcTemplate.update("UPDATE boards SET attachment_image_width = 2000 WHERE code = ?", BOARD);
        var path = post("사진 크게 보기", 1).path();
        for (var picture : List.of(TestPictures.png(1600, 1000), TestPictures.png(60, 40))) {
            page.navigate(path);
            newComment().fill("화면을 찍었습니다.");
            page.locator("#comment-form .comment-media-file").setInputFiles(new FilePayload("화면.png", "image/png", picture));
            assertThat(page.locator("#comment-form .comment-media-name")).hasText("사진 1장");
            send().click();
            page.waitForURL("**?c=*");
        }
        var window = page.locator("dialog.photo-window");
        var photos = page.locator(".comment-photo");
        // A wide screen shows the board-width copy up to the site's size, a phone the small one.
        var shown = photos.first().locator("img");
        shown.scrollIntoViewIfNeeded();
        page.waitForFunction("() => document.querySelector('.comment-photo img').naturalWidth === 1600");
        assertThat(shown.boundingBox().width).isEqualTo(480);
        assertThat(shown.boundingBox().height).isEqualTo(300);
        // Shown whole: nothing to open.
        assertThat(photos.last()).not().hasAttribute("href", Pattern.compile(".*"));
        photos.last().click();
        assertThat(window).hasCount(0);

        photos.first().click();
        assertThat(window.locator("h2")).hasText("댓글 사진");
        var size = window.locator(".photo-window-size");
        assertThat(size).hasText("원본 크기");
        screenshot("comment-photo-window");
        assertThat(window.boundingBox().height).as("the whole photo on the screen").isLessThanOrEqualTo(680);
        size.click();
        assertThat(size).hasText("화면에 맞추기");
        assertThat(window.locator("img").boundingBox().width).isEqualTo(1600);
        page.mouse().click(5, 340);
        assertThat(window).isHidden();
        assertThat(page.context().pages()).as("no new tab").hasSize(1);

        page.setViewportSize(390, 800);
        page.navigate(path);
        photos.first().scrollIntoViewIfNeeded();
        page.waitForFunction("() => document.querySelector('.comment-photo img').naturalWidth === 400");
        assertThat(shown.boundingBox().height).isLessThanOrEqualTo(320);
        expectNoSidewaysScroll("comment-photo-phone");
    }

    @Test
    void aCopiedPictureIsTakenAndStaysWhenTheCommentIsRefused() {
        openAsWriter("desktop");
        page.navigate(post("붙여넣기", 1).path());
        var name = page.locator("#comment-form .comment-media-name");
        Clipboard.paste(newComment(), TestPictures.png(60, 40));
        assertThat(name).hasText("사진 1장");
        Clipboard.paste(newComment(), TestPictures.png(60, 40));
        assertThat(page.locator(".site-toast")).hasText("댓글 하나에 사진 1장 또는 링크 1개만 넣을 수 있습니다.");

        // Refused: why under the box, the text and the photo still there, on the same page.
        var address = page.url();
        newComment().fill("가".repeat(2_001));
        send().click();
        assertThat(page.locator("#comment-form-content-error")).containsText("2,000자");
        assertThat(newComment()).isFocused();
        assertThat(name).hasText("사진 1장");
        assertThat(send()).isEnabled();
        assertThat(page).hasURL(address);

        // No connection: said by the button, and the same again once it is back.
        newComment().fill("캡처한 화면입니다.");
        page.route("**/comments", Route::abort);
        expectBrokenRequest();
        send().click();
        assertThat(page.locator(".site-toast")).hasText("댓글을 올리지 못했습니다. 연결을 확인하고 다시 시도하세요.");
        assertThat(name).hasText("사진 1장");
        assertThat(newComment()).hasValue("캡처한 화면입니다.");
        page.unroute("**/comments");
        send().click();
        page.waitForURL("**?c=*");
        assertThat(page.locator(".comment").last().locator(".comment-photo img")).isVisible();
    }

    @Test
    void aPhotoThatCannotBeSentIsRefusedBeforeItIsSent() {
        openAsWriter("desktop");
        page.navigate(post("못 올리는 사진", 1).path());
        var file = page.locator("#comment-form .comment-media-file");
        // A moving picture would stand still when made smaller.
        var moving = new byte[MAX_BYTES + 1];
        System.arraycopy("GIF89a".getBytes(), 0, moving, 0, 6);
        file.setInputFiles(new FilePayload("움직임.gif", "image/gif", moving));
        assertThat(page.locator(".site-toast")).containsText("까지 올릴 수 있습니다.");
        assertThat(page.locator("#comment-form .comment-media-chosen")).isHidden();
        file.setInputFiles(new FilePayload("문서.pdf", "application/pdf", "%PDF".getBytes()));
        assertThat(page.locator(".site-toast")).hasText("이미지 파일(PNG, JPEG, GIF, WebP)만 올릴 수 있습니다.");
        assertThat((Integer) file.evaluate("input => input.files.length")).isZero();
    }

    /** The sign-in ran out while writing: the answer is a page (the sign-in screen), not a word under the box. */
    @Test
    void aPhotoSentAfterTheSignInRanOutOpensTheSignInScreen() {
        openAsWriter("desktop");
        page.navigate(post("로그인이 풀린 사진", 1).path());
        newComment().fill("로그인이 풀린 뒤 보냅니다.");
        Clipboard.paste(newComment(), TestPictures.png(60, 40));
        assertThat(page.locator("#comment-form .comment-media-name")).hasText("사진 1장");
        page.context().clearCookies();
        expectStatus(403);
        send().click();
        page.waitForURL("**/login?expired");
    }

    @ParameterizedTest
    @ValueSource(strings = {"mobile", "desktop"})
    void signingInFromTheCommentLineComesBackToTheBox(String screen) {
        var post = post("로그인하고 댓글 " + screen, 60);
        open(screen);
        page.navigate(post.path() + "?cpage=2");
        page.locator(".comment-sign-in a").click();
        page.locator("#username").fill(WRITER);
        page.locator("#password").fill(PASSWORD);
        page.locator("#content button[type=submit]").click();
        page.waitForURL("**" + post.path() + "?cpage=2");
        assertThat(newComment()).isInViewport();
        if (screen.equals("desktop")) {
            assertThat(newComment()).isFocused();
        } else {
            // The keyboard would cover the page.
            assertThat(newComment()).not().isFocused();
        }
        screenshot("comment-signed-in-" + screen);
    }

    @ParameterizedTest
    @ValueSource(strings = {"mobile", "desktop"})
    void textBeingWrittenIsAskedAboutBeforeItIsLost(String screen) {
        var post = post("쓰던 댓글 " + screen, 60, 3);
        openAsWriter(screen);
        page.navigate(post.path());
        var asked = page.locator(".ask-box");
        var next = page.locator(".comment-pages a").first();
        newComment().fill("디스크는 몇 년마다 바꾸시나요?");
        for (var way : List.of(next, page.locator("a.list-button:visible").first())) {
            way.click();
            assertThat(asked).containsText("쓰던 댓글을 지우고 나갈까요?");
            page.locator(".ask-box-no").click();
            assertThat(asked).hasCount(0);
            assertThat(newComment()).hasValue("디스크는 몇 년마다 바꾸시나요?");
        }
        if (screen.equals("desktop")) {
            assertThat(newComment()).isFocused();
        }

        // What stays on the page asks nothing.
        page.locator(":is(.scrap-button, .scrap-top):visible").click();
        assertThat(page.locator(".site-toast")).containsText("스크랩");
        assertThat(asked).hasCount(0);

        // Another comment sent first, and a comment deleted: each says what goes with it.
        var first = comment(post.comments().getFirst());
        first.locator(".comment-reply-button").click();
        first.locator("form[id^='reply-form-'] textarea").fill("먼저 보내는 답글입니다.");
        first.locator("form[id^='reply-form-'] button[type=submit]").click();
        assertThat(asked).containsText("쓰던 다른 댓글이 지워집니다. 계속할까요?");
        screenshot("comment-unsent-" + screen);
        page.locator(".ask-box-no").click();
        openMore(comment(post.comments().get(3)));
        comment(post.comments().get(3)).locator(".comment-delete-button").click();
        assertThat(asked).containsText("되돌릴 수 없습니다. 쓰던 댓글도 지워집니다.");
        page.locator(".ask-box-no").click();

        next.click();
        agree();
        page.waitForURL("**cpage=2*");

        // Nothing written, or only opened: nothing asked, nor about a comment that is sent.
        page.navigate(post.path());
        openMore(comment(post.comments().get(3)));
        comment(post.comments().get(3)).locator(".comment-edit-button").click();
        first.locator(".comment-reply-button").click();
        next.click();
        page.waitForURL("**cpage=2*");
        page.navigate(post.path());
        newComment().fill("바로 보내는 댓글입니다.");
        send().click();
        page.waitForURL("**?c=*");
        page.locator("a.list-button:visible").first().click();
        page.waitForURL(url -> url.contains("/boards/" + BOARD) && !url.contains(post.path()));
    }

    /** However many comments were written, changed, made secret or deleted on a post, "뒤로" is the list with one press. */
    @ParameterizedTest
    @ValueSource(strings = {"mobile", "desktop"})
    void afterCommentsBackIsTheListWithOnePress(String screen) {
        var post = post("댓글 뒤에 뒤로 " + screen, 2);
        openAsWriter(screen);
        page.navigate("/boards/" + BOARD);
        page.locator("a[href='" + post.path() + "']").first().click();
        page.waitForURL("**" + post.path());
        var mine = page.locator(".comment.is-arrived");
        for (var text : List.of("첫 댓글을 씁니다.", "이어서 하나 더 씁니다.")) {
            newComment().fill(text);
            send().click();
            assertThat(mine.locator(".comment-content")).hasText(text);
            assertThat(newComment()).hasValue("");
        }
        openMore(mine);
        mine.locator(".comment-edit-button").click();
        mine.locator("form[id^='edit-form-'] textarea").fill("고쳐 쓴 댓글입니다.");
        mine.locator("form[id^='edit-form-'] button[type=submit]").click();
        assertThat(mine.locator(".comment-content")).hasText("고쳐 쓴 댓글입니다.");
        openMore(mine);
        mine.locator(".comment-secret-button").click();
        assertThat(mine.locator(".secret-mark")).isVisible();
        openMore(mine);
        mine.locator(".comment-delete-button").click();
        agree();
        assertThat(page.locator(".comment")).hasCount(3);
        page.goBack();
        page.waitForURL("**/boards/" + BOARD);
    }

    /** A new comment, a reply and a change alike: refused or without a connection the page stays, the text in its place. */
    @Test
    void aCommentKeepsItsTextUntilItIsSaved() {
        var post = post("거절되는 댓글", 2, 1);
        openAsWriter("desktop");
        page.navigate(post.path());
        var first = comment(post.comments().getFirst());
        var own = comment(post.comments().getLast());
        first.locator(".comment-reply-button").click();
        own.locator(".comment-edit-button").click();
        var forms = List.of(page.locator("#comment-form"), first.locator("form[id^='reply-form-']"), own.locator("form[id^='edit-form-']"));
        for (var form : forms) {
            var text = form.locator("textarea");
            text.fill("가".repeat(2_001));
            form.locator("button[type=submit]").click();
            assertThat(form.locator(".form-error, [role=alert]").first()).containsText("2,000자");
            assertThat(text).isFocused();

            text.fill("끊긴 뒤에도 남는 글입니다.");
            page.route("**/comments**", Route::abort);
            expectBrokenRequest();
            form.locator("button[type=submit]").click();
            assertThat(page.locator(".site-toast")).hasText("댓글을 올리지 못했습니다. 연결을 확인하고 다시 시도하세요.");
            assertThat(form).not().hasAttribute("inert", "");
            assertThat(text).hasValue("끊긴 뒤에도 남는 글입니다.");
            page.unroute("**/comments**");
            assertThat(page).hasURL(Pattern.compile(post.path() + "$"));
            text.fill(text.evaluate("box => box.defaultValue").toString());
        }
        newComment().fill("다시 이어진 뒤 보냅니다.");
        send().click();
        page.waitForURL("**?c=*");
        assertThat(page.locator(".comment.is-arrived .comment-content")).hasText("다시 이어진 뒤 보냅니다.");
    }

    /** The browser asks about its own buttons, not about a page opened anew after a sign-out or 삭제 of the post. */
    @Test
    void theBrowserAsksForItsOwnButtonsOnly() {
        openAsWriter("desktop");
        var asked = new ArrayList<String>();
        page.onDialog(dialog -> asked.add(dialog.type()));
        page.navigate(post("브라우저가 묻는 댓글", 1).path());
        newComment().fill("쓰다가 새로 고칩니다.");
        page.reload();
        assertThat(asked).containsExactly("beforeunload");

        newComment().fill("쓰다가 다른 탭에서 로그아웃합니다.");
        page.context().clearCookies(new BrowserContext.ClearCookiesOptions().setName("XSRF-TOKEN"));
        assertThat(hidesWhenShownAgain(page)).isTrue();
        assertThat(page.locator("html")).not().hasAttribute("hidden", "");
        assertThat(asked).hasSize(1);

        // 삭제 of the post has asked itself.
        page.navigate(postBy(writer, "댓글을 쓰다가 지울 글", 0).path());
        newComment().fill("쓰다가 글을 지웁니다.");
        page.locator(".delete-button").click();
        assertThat(page.locator(".ask-box")).containsText("되돌릴 수 없습니다. 쓰던 댓글도 지워집니다.");
        agree();
        page.waitForURL("**?deleted");
        assertThat(asked).hasSize(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"mobile", "desktop"})
    void deletingACommentKeepsTheReadersPlace(String screen) {
        var post = post("댓글 지우기 " + screen, 51 + 20, 60, 65, 70);
        openAsWriter(screen);
        page.navigate(post.path() + "?cpage=2");
        var gone = comment(post.comments().get(60));
        var next = comment(post.comments().get(61));
        openMore(gone);
        gone.locator(".comment-delete-button").scrollIntoViewIfNeeded();
        double place = top(gone);
        gone.locator(".comment-delete-button").click();
        agree();
        assertThat(gone).hasCount(0);
        assertThat(page).hasURL(Pattern.compile(post.path() + "\\?cpage=2$"));
        assertThat(next).isInViewport();
        assertThat(top(next)).as("the next one is where it was").isCloseTo(place, within(2.0));
        page.keyboard().press("Tab");
        assertThat(next.locator(":focus")).hasCount(1);

        // One with a reply stays as deleted, at its place.
        var answered = comment(post.comments().get(65));
        reply(post.comments().get(65), other, "남는 답글입니다.");
        page.reload();
        openMore(answered);
        answered.locator(".comment-delete-button").scrollIntoViewIfNeeded();
        place = top(answered);
        answered.locator(".comment-delete-button").click();
        agree();
        assertThat(answered.locator(".comment-deleted")).isVisible();
        assertThat(top(answered)).isCloseTo(place, within(2.0));

        // The last one of the page: the one before it is still in sight.
        var last = comment(post.comments().get(70));
        openMore(last);
        last.locator(".comment-delete-button").click();
        agree();
        assertThat(last).hasCount(0);
        assertThat(comment(post.comments().get(69))).isInViewport();
        screenshot("comment-deleted-" + screen);
    }
}
