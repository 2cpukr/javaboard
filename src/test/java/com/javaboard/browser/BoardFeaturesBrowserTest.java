package com.javaboard.browser;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardCategory;
import com.javaboard.domain.board.BoardGroup;
import com.javaboard.domain.board.BoardSettings;
import com.javaboard.domain.board.BoardVoting;
import com.javaboard.domain.board.DeletedCommentDisplay;
import com.javaboard.domain.member.User;
import com.javaboard.domain.member.UserProfile;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclPolicy;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.repository.board.BoardCategoryRepository;
import com.javaboard.repository.board.BoardGroupRepository;
import com.javaboard.repository.board.BoardRepository;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.service.board.skin.GuestInquiryBoardSkin;
import com.javaboard.support.BrowserTest;
import com.javaboard.support.BrowserTestSupport;
import com.javaboard.support.TestPictures;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.FilePayload;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Board features in headless Chromium: picking a post's category and narrowing the list to one (desktop and phone), "사진 글만", a post's poll (made by its writer, voted by another member), attached files,
 * secret posts (the writer chooses, others are refused), a 1:1 문의 board (only one's own questions, waiting for an
 * answer), a 상담 문의 board's visitor form on a phone (consent text, sent notice) and comments with a photo or a
 * video link (one at a time, chosen with the icon buttons). Usernames start with
 * "browser-feat-".
 */
@BrowserTest
class BoardFeaturesBrowserTest extends BrowserTestSupport {

    private static final String PASSWORD = "Br0wser!feat";

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private BoardGroupRepository groupRepository;

    @Autowired
    private BoardRepository boardRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private com.javaboard.service.giveaway.GiveawayDraw giveawayDraw;

    @Autowired
    private BoardCategoryRepository categories;

    @BeforeAll
    void seed() {
        transactionTemplate.executeWithoutResult(status -> {
            for (var name : new String[]{"writer", "reader", "desk"}) {
                var user = userRepository.save(new User("browser-feat-" + name, passwordEncoder.encode(PASSWORD)));
                entityManager.persist(new UserProfile(user, "기능" + name));
            }
        });
        siteSettings().put("policy.inquiry", "상담에 답하려고 이름과 연락처를 받습니다.");
        var group = groupRepository.save(new BoardGroup("brf_group", "기능 그룹", 0, true));
        for (var code : new String[]{"brf_poll", "brf_files", "brf_secret", "brf_inquiry", "brf_contact", "brf_ladder", "brf_media", "brf_category", "brf_photo"}) {
            boardRepository.save(new Board(group, code,
                    new BoardSettings("기능 " + code.substring(4), null, 15, DeletedCommentDisplay.SHOW_TEXT, 0, true,
                            new BoardVoting(false, false, false), false)));
        }
        jdbcTemplate.update("UPDATE boards SET use_poll = true WHERE code = 'brf_poll'");
        jdbcTemplate.update("UPDATE boards SET use_giveaway = true WHERE code = 'brf_ladder'");
        jdbcTemplate.update("UPDATE boards SET comment_photos = true, comment_videos = true WHERE code = 'brf_media'");
        jdbcTemplate.update("UPDATE users SET created_at = ? WHERE username LIKE 'browser-feat-%'",
                java.sql.Timestamp.from(java.time.Instant.now().minus(java.time.Duration.ofDays(3))));
        jdbcTemplate.update("UPDATE boards SET use_attachment = true, attachment_extensions = 'txt,png' WHERE code = 'brf_files'");
        jdbcTemplate.update("UPDATE boards SET secret_mode = 'OPTIONAL' WHERE code = 'brf_secret'");
        jdbcTemplate.update("UPDATE boards SET skin = 'inquiry', secret_mode = 'ALWAYS', list_scope = 'OWN' "
                + "WHERE code = 'brf_inquiry'");
        jdbcTemplate.update("UPDATE boards SET skin = ?, secret_mode = 'ALWAYS', list_scope = 'OWN' WHERE code = 'brf_contact'",
                GuestInquiryBoardSkin.ID);
        jdbcTemplate.update("UPDATE boards SET category_mode = 'REQUIRED' WHERE code = 'brf_category'");
        jdbcTemplate.update("UPDATE boards SET photo_filter = true WHERE code = 'brf_photo'");
        var categoryBoard = boardRepository.findByCode("brf_category").orElseThrow().getId();
        for (var name : new String[]{"서버", "네트워크", "스토리지·NAS", "운영체제", "가상화", "부품·견적"}) {
            categories.save(new BoardCategory(categoryBoard, name, 0));
        }
        for (var permission : new AclPermission[]{AclPermission.LIST, AclPermission.READ, AclPermission.DOWNLOAD}) {
            aclPolicyRepository.save(AclPolicy.allow("BOARD_GROUP", String.valueOf(group.getId()), permission,
                    AclSubjectType.LEVEL, "1"));
        }
        for (var permission : new AclPermission[]{AclPermission.WRITE, AclPermission.REPLY, AclPermission.COMMENT}) {
            aclPolicyRepository.save(AclPolicy.allow("BOARD_GROUP", String.valueOf(group.getId()), permission,
                    AclSubjectType.LEVEL, "2"));
        }
        var contact = boardRepository.findByCode("brf_contact").orElseThrow();
        aclPolicyRepository.save(AclPolicy.allow("BOARD", String.valueOf(contact.getId()), AclPermission.WRITE,
                AclSubjectType.LEVEL, "1"));
        var desk = String.valueOf(userRepository.findByUsername("browser-feat-desk").orElseThrow().getId());
        for (var permission : new AclPermission[]{AclPermission.LIST, AclPermission.READ, AclPermission.MANAGE}) {
            aclPolicyRepository.save(AclPolicy.allow("BOARD", String.valueOf(contact.getId()), permission,
                    AclSubjectType.USER, desk));
        }
        aclPolicyRepository.save(AclPolicy.allow("BOARD_GROUP", String.valueOf(group.getId()), AclPermission.MANAGE,
                AclSubjectType.USER, desk));
    }

    /** A fresh desktop browser, signed in as the member (or a visitor when null). */
    private void open(String username, boolean phone) {
        if (context != null) {
            context.close();
        }
        openPage(phone
                ? new Browser.NewContextOptions().setViewportSize(360, 740).setIsMobile(true).setHasTouch(true)
                : new Browser.NewContextOptions().setViewportSize(1280, 800));
        if (username != null) {
            signInAs(username, PASSWORD);
        }
    }

    @Test
    void aWriterPicksACategoryAndTheChipsNarrowTheList() {
        open("browser-feat-writer", false);
        for (var post : new String[][]{{"서버", "랙 서버 소음"}, {"네트워크", "스위치 추천"}}) {
            page.navigate("/boards/brf_category/write");
            page.locator("#title").fill(post[1]);
            page.locator("#article-body").fill(post[1] + " 본문");
            page.locator("main form[method=post] button[type=submit]").click();
            assertThat(page.locator("#extra-category-error")).containsText("카테고리를 고르세요.");
            assertThat(page.locator("#title")).hasValue(post[1]);
            screenshot("category-write");
            page.locator("#extra-category").selectOption(post[0]);
            page.locator("main form[method=post] button[type=submit]").click();
            page.waitForURL(url -> url.matches(".*/boards/brf_category/\\d+"));
            screenshot("category-view");
        }
        for (var phone : new boolean[]{false, true}) {
            open(null, phone);
            page.navigate("/boards/brf_category");
            assertThat(page.locator(".post-category")).hasText(new String[]{"네트워크", "서버"});
            expectNoSidewaysScroll("category list");
            screenshot(phone ? "category-list-mobile" : "category-list");
            page.locator(".board-categories a:has-text('서버')").click();
            page.waitForURL("**/boards/brf_category?category=*");
            assertThat(page.locator(".board-categories [aria-current=page]")).hasText("서버");
            assertThat(page.locator(".post-category")).hasText(new String[]{"서버"});
            // The post has its own address; 목록 on it goes back to the category.
            page.locator("a:has-text('랙 서버 소음')").first().click();
            page.waitForURL("**/boards/brf_category/*");
            page.locator("a.list-button:visible").first().click();
            page.waitForURL("**/boards/brf_category?category=*");
            page.locator(".board-categories a:text-is('전체')").click();
            assertThat(page.locator(".post-category")).hasCount(2);
        }
    }

    @Test
    void thePhotoButtonNarrowsTheListAndPressedAgainShowsAll() {
        open("browser-feat-writer", false);
        write("brf_photo", "조립 사진 글", false);
        write("brf_photo", "글자뿐인 글", false);
        jdbcTemplate.update("UPDATE articles SET has_photo = TRUE WHERE title = '조립 사진 글'");
        for (var phone : new boolean[]{false, true}) {
            open(null, phone);
            page.navigate("/boards/brf_photo");
            if (phone) { // Folded away with the search until it is on.
                assertThat(page.locator(".photo-filter:visible")).hasCount(0);
                page.locator(".top-search").click();
            }
            var button = page.locator(".photo-filter:visible");
            assertThat(button).hasAccessibleName("사진 글만");
            assertThat(page.locator(".board-total")).hasText("전체 글 2");
            expectNoSidewaysScroll("photo filter");
            screenshot(phone ? "photo-filter-off-mobile" : "photo-filter-off");
            button.click();
            page.waitForURL("**/boards/brf_photo?photos=true");
            assertThat(button).hasAttribute("aria-current", "true");
            assertThat(page.locator(".board-total")).hasText("전체 글 1");
            screenshot(phone ? "photo-filter-on-mobile" : "photo-filter-on");
            // 목록 on a post goes back to it, on a phone at that post.
            page.locator("a:has-text('조립 사진 글')").first().click();
            page.waitForURL("**/boards/brf_photo/*");
            page.locator("a.list-button:visible").first().click();
            page.waitForURL("**/boards/brf_photo?photos=true" + (phone ? "#post-*" : ""));
            button.click();
            assertThat(page.locator(".board-total")).hasText("전체 글 2");
        }
    }

    /** Writes a post on the board and returns its address. */
    private String write(String board, String title, boolean secret) {
        page.navigate("/boards/" + board + "/write");
        page.locator("#title").fill(title);
        page.locator("#article-body").fill(title + " 본문");
        if (secret) {
            page.locator(".secret-choice input[type=checkbox]").check();
        }
        page.locator("main form[method=post] button[type=submit]").click();
        page.waitForURL("**/boards/" + board + "/*");
        return page.url().substring(page.url().indexOf("/boards/"));
    }

    private void chooseTab(String method) {
        page.locator("dialog.form-window[open] .giveaway-tabs label",
                new Page.LocatorOptions().setHasText(method)).click();
    }

    /** The ladder's form in a window over the post form: only its own boxes, and a word when there are too many results. */
    private void fillLadder() {
        var window = page.locator("dialog.form-window[open]");
        assertThat(window.locator("#form-window-title")).hasText("추첨 넣기");
        assertThat(window.locator("[name=method]:checked")).hasValue("LADDER");
        assertThat(window.locator("[name=winners]")).hasValue("5");
        assertThat(window.locator(".for-giveaway:visible")).hasCount(0);
        assertThat(window.locator(".ladder-says")).isHidden();
        window.locator("[name=winners]").fill("2");
        window.locator("[name=ladderResults]").fill("커피\n치킨\n피자");
        assertThat(window.locator(".ladder-says")).hasText("결과가 3개로 인원 2명보다 많습니다.");
        window.locator("[name=winners]").fill("5");
        window.locator("[name=ladderResults]").fill("커피\n치킨");
        assertThat(window.locator(".ladder-says")).isHidden();
        // The conditions start filled; the members here have written nothing.
        assertThat(window.getByLabel("가입한 지 며칠 이상")).hasValue("7");
        assertThat(window.getByLabel("포인트 얼마 이상")).hasValue("1");
        window.getByLabel("게시글 몇 개 이상").fill("");
        window.getByLabel("댓글 몇 개 이상").fill("");
        window.getByLabel("가입한 지 며칠 이상").fill("1");
    }

    @Test
    void aWriterMakesALadderAndEveryoneSeesItDrawn() {
        String post = null;
        for (var phone : new boolean[]{true, false}) {
            var name = phone ? "ladder-%s-phone" : "ladder-%s";
            open("browser-feat-writer", phone);
            page.navigate("/boards/brf_ladder/write");
            page.locator("main #title").fill("커피 사다리");
            page.locator("#article-body").fill("같이 타요.");
            expectNoSidewaysScroll("ladder-buttons");
            screenshot(name.formatted("buttons"));
            page.locator(".post-part-add:has-text('추첨')").click();
            chooseTab("사다리");
            fillLadder();
            expectNoSidewaysScroll("ladder-window");
            screenshot(name.formatted("window"));
            var window = page.locator("dialog.form-window[open]");
            // Looked at first, as the post will show it: nothing to press in it, and back at what was written.
            window.locator("button:text-is('미리보기')").click();
            assertThat(window.locator("h2").first()).hasText("미리보기");
            assertThat(window.locator(".giveaway .ladder-prize")).hasText(new String[]{"커피", "치킨", "꽝", "꽝", "꽝"});
            assertThat(window.locator(".giveaway button:enabled, .giveaway input:enabled")).hasCount(0);
            assertThat(window.locator("[name=winners]")).isHidden();
            expectNoSidewaysScroll("ladder-preview");
            assertThat(page.evaluate("""
                    () => { const box = document.querySelector("dialog[open] .ladder-scroll"); return box.scrollWidth - box.clientWidth; }"""))
                    .as("five lanes stand in the box").isEqualTo(0);
            screenshot(name.formatted("preview"));
            window.locator("button:text-is('돌아가기')").click();
            assertThat(window.locator("[name=winners]")).hasValue("5");
            window.locator("[name=winners]").fill("1");
            window.locator("button:text-is('미리보기')").click();
            assertThat(window.locator("#winners-error")).hasText("사다리 인원은 2~10명으로 입력하세요.");
            assertThat(window.locator(".form-window-problem")).isHidden();
            assertThat(window.locator("[name=winners]")).hasAttribute("aria-invalid", "true");
            assertThat(window.locator("[name=winners]")).isFocused();
            window.locator("[name=winners]").fill("5");
            assertThat(window.locator("#winners-error")).hasCount(0);
            window.locator("button:text-is('미리보기')").click();
            // The window's own button: once the preview is there, the post's 신청 stands in it too.
            window.locator("[data-window-foot] button[type=submit]").click();
            assertThat(window).hasCount(0);
            assertThat(page.locator(".post-part-title")).hasText("추첨: 사다리(커피, 치킨, 꽝 3개)");
            assertThat(page.locator(".post-part-about")).containsText("5명");
            assertThat(page.locator(".post-part-add:visible")).hasCount(0);
            assertThat(page.locator("main #title")).hasValue("커피 사다리");
            expectNoSidewaysScroll("ladder-line");
            screenshot(name.formatted("with-post"));
            // Taken out, a giveaway may go in instead: the same window, at another tab.
            page.locator(".post-part-remove").click();
            page.locator(".post-part-add:has-text('추첨')").click();
            chooseTab("선착순");
            assertThat(window.locator("[name=method]:checked")).hasValue("FIRST_COME");
            assertThat(window.locator("[name=ladderResults]")).isHidden();
            // First come and random start with their own numbers, until one is changed.
            assertThat(window.locator("[name=winners]")).hasValue("2");
            assertThat(window.locator("[name=costPoints]")).hasValue("10");
            chooseTab("랜덤");
            assertThat(window.locator("[name=winners]")).hasValue("1");
            assertThat(window.locator("[name=costPoints]")).hasValue("0");
            chooseTab("선착순");
            assertThat(window.locator("[name=winners]")).hasValue("2");
            assertThat(window.locator("[name=costPoints]")).hasValue("10");
            // What every method has stays from tab to tab, and each kind keeps its own number.
            assertThat(window.getByLabel("가입한 지 며칠 이상")).hasValue("1");
            window.locator("[name=winners]").fill("3");
            expectNoSidewaysScroll("giveaway-window");
            screenshot(name.formatted("first-come"));
            // Tab passes over a question mark; F1 in the box opens it, and only the chosen method's words are read with the box.
            var people = window.locator("[name=winners]");
            people.focus();
            assertThat(people).hasAccessibleDescription(java.util.regex.Pattern.compile("^먼저 신청한 사람이 받습니다.*마감합니다\\.$"));
            page.keyboard().press("F1");
            assertThat(window.locator("#first-note")).isVisible();
            page.keyboard().press("Tab");
            assertThat(window.locator("#first-note")).isHidden();
            assertThat(window.locator(".press-note-ask:focus")).hasCount(0);
            // An explanation is behind its question mark, and what the others pay is said of a random one only.
            window.locator(".giveaway-row:has([name=costPoints]) .press-note-ask:visible").click();
            assertThat(window.locator(".press-note:visible")).containsText("신청하는 순간 빠지는");
            assertThat(window.locator(".press-note:visible")).isInViewport(new com.microsoft.playwright.assertions.LocatorAssertions.IsInViewportOptions().setRatio(1));
            screenshot(name.formatted("note"));
            page.keyboard().press("Escape");
            if (window.count() == 0) {
                page.locator(".post-part-add:has-text('추첨')").click();
            }
            chooseTab("랜덤");
            assertThat(window.locator("[name=winners]")).hasValue("3");
            window.locator("button:text-is('미리보기')").click();
            assertThat(window.locator(".giveaway-title")).hasText("추첨 랜덤 3명");
            screenshot(name.formatted("preview-random"));
            window.locator("button:text-is('돌아가기')").click();
            // First come: numbered places as wide as a poll at most, whatever the window is.
            chooseTab("선착순");
            window.locator("button:text-is('미리보기')").click();
            assertThat(window.locator(".giveaway-places .ladder-seat")).hasCount(3);
            org.assertj.core.api.Assertions.assertThat(window.locator(".giveaway").boundingBox().width).isLessThanOrEqualTo(26 * 16 + 1);
            assertThat(window.locator(".giveaway")).hasCSS("border-top-width", "0px");
            screenshot(name.formatted("preview-first-come"));
            window.locator("button:text-is('돌아가기')").click();
            chooseTab("사다리");
            assertThat(window.locator("[name=winners]")).hasValue("5");
            screenshot(name.formatted("tabs"));
            page.keyboard().press("Escape");
            page.locator(".post-part-add:has-text('추첨')").click();
            assertThat(window.locator("[name=ladderResults]")).hasValue("커피\n치킨");
            window.locator("button[type=submit]").click();
            page.locator("main form[method=post] button[type=submit]").click();
            page.waitForURL(url -> url.matches(".*/boards/brf_ladder/\\d+$"));
            post = page.url().substring(page.url().indexOf("/boards/"));
            screenshot(name.formatted("post"));

            page.locator(".giveaway-edit").click();
            assertThat(window.locator("#form-window-title")).hasText("추첨 수정");
            assertThat(window.locator("[name=ladderResults]")).hasValue("커피\n치킨");
            window.locator("[name=winners]").fill("3");
            window.locator("[name=ladderResults]").fill("커피");
            screenshot(name.formatted("edit"));
            window.locator("button[type=submit]").click();
            assertThat(page.locator(".ladder-prize")).hasText(new String[]{"커피", "꽝", "꽝"});
        }

        open("browser-feat-reader", true);
        page.navigate(post);
        assertThat(page.locator(".giveaway-apply")).isDisabled();
        page.locator(".ladder-seat").nth(1).click();
        assertThat(page.locator(".giveaway-apply")).hasText("2번으로 신청");
        page.locator(".ladder-note button").click();
        assertThat(page.locator("#ladder-about")).isVisible();
        expectNoSidewaysScroll("ladder-choose-phone");
        screenshot("ladder-choose-phone");
        page.locator(".giveaway-apply").click();
        page.waitForURL("**" + post + "**");
        assertThat(page.locator(".ladder-seat.is-mine")).containsText("2");
        screenshot("ladder-mine-phone");
        // The period ends with one of three lanes taken: the next draw runs the ladder with whoever joined.
        jdbcTemplate.update("UPDATE giveaways SET ends_at = ? WHERE method = 'LADDER'",
                java.sql.Timestamp.from(java.time.Instant.now().minusSeconds(1)));
        giveawayDraw.drawDue();
        page.navigate(post);
        assertThat(page.locator(".ladder-lines svg")).isVisible();
        assertThat(page.locator(".ladder-mine")).containsText("내 결과: ");
        // A phone whose animations are off shows the way down all the same.
        page.emulateMedia(new com.microsoft.playwright.Page.EmulateMediaOptions()
                .setReducedMotion(com.microsoft.playwright.options.ReducedMotion.REDUCE));
        page.reload();
        page.locator(".ladder-entry").click();
        assertThat(page.evaluate("() => document.querySelector('[data-way]').getAnimations().length")).isEqualTo(1);
        page.waitForTimeout(2000);
        expectNoSidewaysScroll("ladder-mobile");
        screenshot("ladder-mobile");

        // Called off, the post still says what it was.
        jdbcTemplate.update("UPDATE giveaways SET status = 'CANCELED', ladder_rungs = NULL WHERE method = 'LADDER'");
        page.navigate(post);
        assertThat(page.locator("#giveaway .canceled-stamp")).isVisible();
        assertThat(page.locator("#giveaway button:visible, #giveaway a:visible")).hasCount(0);
        screenshot("ladder-canceled");
        jdbcTemplate.update("UPDATE giveaways SET method = 'RANDOM' WHERE method = 'LADDER'");
        page.navigate(post);
        screenshot("draw-canceled-phone");
        open("browser-feat-reader", false);
        page.navigate(post);
        screenshot("draw-canceled");
    }

    @Test
    void aCommentTakesAPhotoOrAVideoLink() throws Exception {
        open("browser-feat-writer", false);
        page.context().route("https://www.youtube-nocookie.com/**", route -> route.fulfill(
                new com.microsoft.playwright.Route.FulfillOptions().setStatus(200).setContentType("text/html").setBody("")));
        write("brf_media", "댓글 사진 글", false);
        var form = page.locator("#comment-form");
        form.locator("textarea").fill("랙 사진입니다");
        form.locator(".comment-media-file").setInputFiles(new FilePayload("rack.png", "image/png", TestPictures.png(40, 30)));
        assertThat(form.locator(".comment-media-name")).hasText("사진 1장");
        assertThat(form.locator(".comment-media-video")).isDisabled();
        screenshot("comment-photo-chosen");
        form.locator("button[type=submit]").click();
        page.waitForURL("**?c=*");
        assertThat(page.locator(".comment-photo img")).isVisible();

        form = page.locator("#comment-form");
        form.locator("textarea").fill("영상 참고하세요");
        form.locator(".comment-media-video").click();
        form.locator("input[name=videoUrl]").fill("https://youtu.be/dQw4w9WgXcQ");
        form.locator(".comment-media-add").click();
        assertThat(form.locator(".comment-media-name")).hasText("▶ 유튜브 동영상");
        assertThat(form.locator(".comment-media-photo")).isDisabled();
        form.locator(".comment-media-clear").click();
        assertThat(form.locator(".comment-media-photo")).isEnabled();
        form.locator(".comment-media-video").click();
        form.locator("input[name=videoUrl]").fill("https://youtu.be/dQw4w9WgXcQ");
        form.locator(".comment-media-add").click();
        form.locator("button[type=submit]").click();
        page.waitForURL("**?c=*");
        assertThat(page.locator(".comment-video iframe")).hasAttribute("src", "https://www.youtube-nocookie.com/embed/dQw4w9WgXcQ");
        assertThat(page.locator(".comment-video-link")).hasText("유튜브에서 보기 ↗");
        screenshot("comment-media");

        // The buttons of a reply form work too, though the form is made only when "답글" is pressed.
        var comment = page.locator(".comment").first();
        comment.locator(".comment-reply-button").click();
        form = comment.locator("form[id^='reply-form-']");
        form.locator("textarea").fill("답글 사진");
        form.locator(".comment-media-file").setInputFiles(new FilePayload("reply.png", "image/png", TestPictures.png(40, 30)));
        assertThat(form.locator(".comment-media-name")).hasText("사진 1장");
        form.locator("button[type=submit]").click();
        assertThat(page.locator(".comment-reply .comment-photo img")).isVisible();
    }

    /**
     * In a window over the post form: closed and opened again it keeps what was written, and a refusal shows in it. Taken,
     * the poll is a line under the title, which changes it and takes it out, and goes with the post.
     */
    private String aPollGoesWithThePost() {
        page.navigate("/boards/brf_poll/write");
        page.locator("main #title").fill("점심 메뉴 투표");
        page.locator("#article-body").fill("골라 주세요.");
        var window = page.locator("dialog.form-window");
        var add = page.locator(".post-part-add");
        assertThat(page.locator(".post-part")).isHidden();
        add.click();
        assertThat(window.locator("#form-window-title")).hasText("투표 넣기");
        assertThat(window.locator(".when-length[aria-pressed=true]")).hasText("1주일");
        assertThat(window.locator(".when-says")).containsText("지금부터 ");
        window.getByLabel("투표 제목").fill("오늘 점심은?");
        assertThat(page.locator("main #title")).hasValue("점심 메뉴 투표");
        page.keyboard().press("Escape");
        assertThat(window).isHidden();
        assertThat(page.locator(".post-part")).isHidden();
        add.click();
        assertThat(window.getByLabel("투표 제목")).hasValue("오늘 점심은?");

        expectStatus(409);
        window.locator("button[type=submit]").click();
        assertThat(window.locator("#options-error")).hasText("투표 항목은 2~10개를 입력하세요.");
        assertThat(window.locator(".form-window-problem")).isHidden();
        assertThat(window.locator("input[name=options][aria-invalid=true]")).not().hasCount(0);

        var options = window.locator("input[name=options]:visible");
        assertThat(options).hasCount(3);
        window.locator(".poll-option-add").click();
        assertThat(options).hasCount(4);
        options.nth(0).fill("김밥");
        options.nth(1).fill("라면");

        // A day before the start is not sent.
        window.getByLabel("나중에 시작").check();
        var starts = window.getByLabel("시작 날짜").inputValue();
        window.getByLabel("끝 날짜").fill(starts);
        window.getByLabel("끝 시").selectOption("08");
        assertThat(window.locator(".when-says")).hasText("끝나는 때가 시작하는 때보다 뒤여야 합니다.");
        window.locator("button[type=submit]").click();
        assertThat(window.getByLabel("끝 날짜")).isFocused();
        window.locator(".when-length:has-text('3일')").click();
        assertThat(window.locator("[name=endsAt]")).hasValue(java.time.LocalDate.parse(starts).plusDays(3) + "T09:00");
        window.getByLabel("지금 바로").check();
        assertThat(window.locator("[name=startsAt]")).hasValue("");
        screenshot("poll-new");
        window.locator("button[type=submit]").click();
        assertThat(window).isHidden();
        assertThat(page.locator(".post-part-title")).hasText("오늘 점심은?");
        assertThat(page.locator(".post-part-about")).containsText("항목 2개, ");
        assertThat(add).isHidden();
        screenshot("poll-with-post");

        page.locator(".post-part-remove").click();
        assertThat(page.locator(".post-part")).isHidden();
        assertThat(add).isFocused();
        add.click();
        window.locator("button[type=submit]").click();
        page.locator(".post-part-change").click();
        window.locator(".poll-option-add").click();
        window.locator("input[name=options]").nth(2).fill("우동");
        window.locator("button[type=submit]").click();
        assertThat(page.locator(".post-part-about")).containsText("항목 3개, ");
        page.locator("main form[method=post] button[type=submit]").click();
        page.waitForURL(url -> url.matches(".*/boards/brf_poll/\\d+$"));
        assertThat(page.locator("#poll-title")).containsText("오늘 점심은?");
        assertThat(page.locator(".poll-vote label")).hasCount(3);
        return page.url().substring(page.url().indexOf("/boards/"));
    }

    /** A post refused with its poll comes back with it, and its window with what the poll holds. */
    @Test
    void aPollStaysWithAPostThatIsRefused() {
        open("browser-feat-writer", false);
        page.navigate("/boards/brf_poll/write");
        page.locator("main #title").fill("가".repeat(201));
        page.locator("#article-body").fill("골라 주세요.");
        page.locator(".post-part-add").click();
        var window = page.locator("dialog.form-window");
        window.getByLabel("투표 제목").fill("남아 있는 투표");
        var options = window.locator("input[name=options]");
        options.nth(0).fill("하나");
        options.nth(1).fill("둘, 셋");
        window.getByLabel("여러 개 선택").check();
        window.getByLabel("최대 선택 개수").fill("2");
        window.locator(".when-length:has-text('하루')").click();
        var ends = window.locator("[name=endsAt]").inputValue();
        window.locator("button[type=submit]").click();
        assertThat(window).isHidden();
        page.locator("main form[method=post] button[type=submit]").click();
        assertThat(page.locator("#title-error")).hasText("제목은 200자 이하로 입력하세요.");
        assertThat(page.locator(".post-part-title")).hasText("남아 있는 투표");
        assertThat(window).hasCount(0);

        page.locator(".post-part-title").click();
        assertThat(window.getByLabel("투표 제목")).hasValue("남아 있는 투표");
        assertThat(options.nth(1)).hasValue("둘, 셋");
        assertThat(window.getByLabel("여러 개 선택")).isChecked();
        assertThat(window.getByLabel("최대 선택 개수")).hasValue("2");
        assertThat(window.locator("[name=endsAt]")).hasValue(ends);
        assertThat(window.locator(".when-says")).not().hasClass("is-wrong");
        window.locator(".form-window-close").click();

        // The form does not come (signed out by now): the page stays as it is.
        page.navigate("/boards/brf_poll/write");
        page.route("**/write/poll", route -> route.fulfill(new com.microsoft.playwright.Route.FulfillOptions()
                .setContentType("text/html").setBody("<p>로그인</p>")));
        page.locator(".post-part-add").click();
        assertThat(page.locator(".site-toast")).containsText("창을 열지 못했습니다.");
    }

    /** Sent after the sign-in ran out, the post comes back to its form with its poll (site-ui/post-keep.js). */
    @Test
    void aPollComesBackWithAPostThatDidNotGoUp() {
        open("browser-feat-writer", false);
        page.navigate("/boards/brf_poll/write");
        page.locator("main #title").fill("다시 온 글");
        page.locator("#article-body").fill("골라 주세요.");
        page.locator(".post-part-add").click();
        var window = page.locator("dialog.form-window");
        window.getByLabel("투표 제목").fill("같이 온 투표");
        window.locator("input[name=options]").nth(0).fill("하나");
        window.locator("input[name=options]").nth(1).fill("둘");
        window.locator("button[type=submit]").click();
        assertThat(window).isHidden();
        context.clearCookies();
        page.locator("main form[method=post] button[type=submit]").click();
        page.waitForURL("**/login?expired");
        signInAs("browser-feat-writer", PASSWORD);
        page.navigate("/boards/brf_poll/write");
        assertThat(page.locator(".post-restored")).isVisible();
        assertThat(page.locator(".post-part-title")).hasText("같이 온 투표");
        page.locator("main form[method=post] button[type=submit]").click();
        page.waitForURL(url -> url.matches(".*/boards/brf_poll/\\d+$"));
        assertThat(page.locator("#poll-title")).containsText("같이 온 투표");
    }

    @Test
    void thePollWindowFitsAPhoneAndChangesThePoll() {
        open("browser-feat-writer", true);
        page.navigate("/boards/brf_poll/write");
        page.locator("main #title").fill("휴대폰 투표");
        page.locator("#article-body").fill("골라 주세요.");
        expectNoSidewaysScroll("poll-button-phone");
        screenshot("poll-button-phone");
        var window = page.locator("dialog.form-window");
        page.locator(".post-part-add").click();
        window.getByLabel("투표 제목").fill("어디서 볼까요? 제목이 길어도 한 줄로 보이고 버튼을 밀어내지 않습니다");
        window.locator("input[name=options]").nth(0).fill("서울");
        window.locator("input[name=options]").nth(1).fill("부산");
        var day = window.getByLabel("끝 날짜").boundingBox();
        assertThat(window.getByLabel("끝 분").boundingBox().y).as("the three boxes on one line").isEqualTo(day.y);
        expectNoSidewaysScroll("poll-window-phone");
        screenshot("poll-window-phone");
        window.locator("button[type=submit]").click();
        assertThat(page.locator(".post-part-about")).hasText("항목 2개", new com.microsoft.playwright.assertions.LocatorAssertions.HasTextOptions().setUseInnerText(true));
        assertThat(page.locator(".post-part").boundingBox().height).as("one line").isLessThan(60);
        expectNoSidewaysScroll("poll-with-post-phone");
        screenshot("poll-with-post-phone");
        page.locator("main form[method=post] button[type=submit]").click();
        page.waitForURL(url -> url.matches(".*/boards/brf_poll/\\d+$"));
        var post = page.url().substring(page.url().indexOf("/boards/"));

        page.locator(".poll-edit").click();
        assertThat(window.locator("#title")).hasValue("어디서 볼까요? 제목이 길어도 한 줄로 보이고 버튼을 밀어내지 않습니다");
        window.locator("#title").fill("어디가 좋을까요?");
        window.locator("button[type=submit]").click();
        assertThat(page.locator("#poll-title")).containsText("어디가 좋을까요?");
        thePollWindowPutsNothingOlderBack(post);
    }

    /** Refused once the poll was changed in another tab, the window opens again with what is stored now. */
    private void thePollWindowPutsNothingOlderBack(String post) {
        var window = page.locator("dialog.form-window");
        page.locator(".poll-edit").click();
        window.locator("#title").fill("옛 창의 제목");

        var tab = context.newPage();
        tab.navigate(post + "/poll/edit");
        tab.locator("#title").fill("다른 탭의 제목");
        tab.locator("main form[method=post] button[type=submit]").click();
        assertThat(tab.locator("#poll-title")).containsText("다른 탭의 제목");
        tab.close();

        expectStatus(409);
        window.locator("button[type=submit]").click();
        assertThat(window.locator(".form-window-problem"))
                .hasText("그사이 다른 곳에서 이 투표가 바뀌어 저장하지 않았습니다. 글로 돌아가 다시 열면 지금 값이 보입니다.");
        assertThat(window.locator("#title")).hasValue("옛 창의 제목");
        window.locator(".form-window-close").click();
        page.locator(".poll-edit").click();
        assertThat(window.locator("#title")).hasValue("다른 탭의 제목");
        window.locator("#title").fill("마지막 제목");
        window.locator("button[type=submit]").click();
        assertThat(page.locator("#poll-title")).containsText("마지막 제목");
    }

    @Test
    void aWriterMakesAPollAndAnotherMemberVotes() {
        open("browser-feat-writer", false);
        var post = aPollGoesWithThePost();
        screenshot("poll-made");

        open("browser-feat-reader", false);
        page.navigate(post);
        assertThat(page.locator("#poll-about")).isHidden();
        page.locator(".poll .press-note-ask").click();
        assertThat(page.locator("#poll-about")).containsText("하나만 고를 수 있습니다.");
        page.keyboard().press("Escape");
        assertThat(page.locator("#poll-about")).isHidden();
        page.locator(".poll-vote label", new Page.LocatorOptions().setHasText("라면")).click();
        page.locator(".poll-submit").click();
        assertThat(page.locator(".poll-voters")).hasText("1명 참여");
        assertThat(page.locator(".site-toast")).hasText("투표했습니다.");
        assertThat(page.locator(".poll-message")).isHidden();
        assertThat(page.locator(".poll-option", new Page.LocatorOptions().setHasText("라면")).locator(".poll-mine"))
                .hasText("나의 선택");
        // The title is plain, what stands beside it smaller.
        assertThat(page.locator("#poll-title")).hasCSS("font-weight", "400");
        assertThat(page.locator(".poll-state")).hasCSS("font-size", "12px");
        // Not as wide as the page, so a name and its count stand close.
        assertThat(page.locator(".poll-option").first().boundingBox().width).isLessThan(420);
        screenshot("poll-voted");
    }

    @Test
    void aMemberVotesOnAPhone() {
        open("browser-feat-writer", false);
        var post = aPollGoesWithThePost();

        open("browser-feat-reader", true);
        page.navigate(post);
        expectNoSidewaysScroll("a poll");
        page.locator(".poll-vote label", new Page.LocatorOptions().setHasText("김밥")).tap();
        page.locator(".poll-submit").tap();
        assertThat(page.locator(".poll-voters")).hasText("1명 참여");
        assertThat(page.locator(".poll-option", new Page.LocatorOptions().setHasText("김밥")).locator(".poll-mine"))
                .hasText("나의 선택");
        expectNoSidewaysScroll("a poll's result");
        screenshot("poll-voted-phone");
    }

    @Test
    void sendingAPostWithAFileShowsTheProgressAtTheAddButtonUntilTheServerAnswers() {
        open("browser-feat-writer", false);
        page.navigate("/boards/brf_files/write");
        page.locator("#article-body").fill("진행 표시를 봅니다.");
        page.locator("#article-files").setInputFiles(new FilePayload("memo.txt", "text/plain",
                "첨부한 메모".getBytes(StandardCharsets.UTF_8)));
        var send = page.locator("main form[method=post] button[type=submit]");

        // Without a title nothing is sent; a title only the server refuses is told on this page. The file stays chosen.
        var posts = new java.util.concurrent.atomic.AtomicInteger();
        page.onRequest(request -> {
            if ("POST".equals(request.method())) {
                posts.incrementAndGet();
            }
        });
        send.click();
        assertThat(page.locator("#title-error")).hasText("제목을 입력하세요.");
        assertThat(page.locator("#title")).isFocused();
        org.assertj.core.api.Assertions.assertThat(posts).hasValue(0);
        page.locator("#title").fill("가".repeat(201));
        send.click();
        assertThat(page.locator("#title-error")).hasText("제목은 200자 이하로 입력하세요.");
        assertThat(page.locator("#title[aria-invalid=true]")).isFocused();
        assertThat(page.locator(".site-toast-bar")).isHidden();
        assertThat(page.locator(".attachment-count")).hasText("1/5");
        assertThat(send).isEnabled();
        org.assertj.core.api.Assertions.assertThat(posts).as("sent once, not again to show the error").hasValue(1);
        screenshot("upload-refused");

        // The answer is held back, so the toast can be seen while the post is on its way.
        var held = new java.util.concurrent.atomic.AtomicReference<com.microsoft.playwright.Route>();
        page.route(url -> true, route -> {
            if ("POST".equals(route.request().method()) && held.compareAndSet(null, route)) {
                return;
            }
            route.resume();
        });
        page.locator("#title").fill("진행 표시 글");
        send.click();
        var toast = page.locator(".site-toast");
        assertThat(toast).isVisible();
        assertThat(toast).containsText("올리는 중");
        assertThat(toast.locator("progress.site-toast-bar")).isVisible();
        assertThat(send).isDisabled();
        assertThat(send).hasText("올리는 중…");
        var add = page.locator(".attachment-add").boundingBox();
        var box = toast.boundingBox();
        org.assertj.core.api.Assertions.assertThat(Math.abs(box.y - (add.y + add.height))).as("the toast sits at the files' button")
                .isLessThan(40);
        screenshot("upload-progress");

        page.waitForCondition(() -> held.get() != null);
        held.get().resume();
        page.waitForURL(url -> url.matches(".*/boards/brf_files/\\d+$"));
        assertThat(page.locator(".attachment-file")).hasCount(1);
    }

    @Test
    void aRefusedCommentSaysWhyUnderItsBoxInSight() {
        open("browser-feat-writer", true);
        page.navigate("/boards/brf_media/write");
        page.locator("#title").fill("댓글이 거절되는 글");
        page.locator("#article-body").fill("긴 본문\n".repeat(60));
        page.locator("main form[method=post] button[type=submit]").click();
        page.waitForURL(url -> url.matches(".*/boards/brf_media/\\d+$"));
        var box = page.locator("#comment-form-content");
        var error = page.locator("#comment-form-content-error");

        // Told before it is sent, then by the server on the page that comes back.
        box.fill("   ");
        page.locator("#comment-form button[type=submit]").click();
        assertThat(error).hasText("댓글 내용을 입력하세요.");
        box.fill("가".repeat(2_001));
        page.locator("#comment-form button[type=submit]").click();
        assertThat(error).containsText("2,000자");
        assertThat(page.locator(".field-tip")).isInViewport();
        assertThat(box).isFocused();
        screenshot("comment-refused");
        expectNoSidewaysScroll("a refused comment");
    }

    @Test
    void theWritingScreenWithFilesFitsTheWidth() {
        open("browser-feat-writer", false);
        for (int width : new int[]{1280, 360}) {
            page.setViewportSize(width, 800);
            page.navigate("/boards/brf_files/write");
            assertThat(page.locator(".attachment-add")).isVisible();
            expectNoSidewaysScroll("writing with files at " + width);
        }
    }

    @Test
    void aFileAttachedToAPostIsListedAndDownloaded() {
        open("browser-feat-writer", false);
        page.navigate("/boards/brf_files/write");
        page.locator("#title").fill("파일 첨부 글");
        page.locator("#article-body").fill("메모를 붙입니다.");
        // Each chosen file gets a row (a picture drawn in the browser for images) and can be taken out again; choosing
        // more adds to the earlier choice.
        page.locator("#article-files").setInputFiles(new FilePayload[]{new FilePayload("memo.txt", "text/plain",
                "첨부한 메모".getBytes(StandardCharsets.UTF_8)), new FilePayload("photo.png", "image/png", TestPictures.png(40, 20))});
        page.locator("#article-files").setInputFiles(new FilePayload("extra.txt", "text/plain",
                "더".getBytes(StandardCharsets.UTF_8)));
        assertThat(page.locator(".attachment-new")).hasCount(3);
        assertThat(page.locator(".attachment-count")).hasText("3/5");
        assertThat(page.locator(".attachment-new img.attachment-thumb")).hasCount(1);
        org.assertj.core.api.Assertions.assertThat(page.locator(".attachment-new img.attachment-thumb").getAttribute("src"))
                .startsWith("data:image/jpeg");
        assertThat(page.locator(".attachment-add")).isVisible();
        screenshot("attachment-chosen");
        page.locator(".attachment-new", new Page.LocatorOptions().setHasText("extra.txt")).locator(".attachment-remove").click();
        page.locator(".attachment-new", new Page.LocatorOptions().setHasText("photo.png")).locator(".attachment-remove").click();
        assertThat(page.locator(".attachment-new")).hasCount(1);
        assertThat(page.locator(".attachment-count")).hasText("1/5");
        page.locator("main form[method=post] button[type=submit]").click();
        page.waitForURL("**/boards/brf_files/*");
        var link = page.locator(".attachment-download");
        assertThat(link).hasText("memo.txt");

        // On edit the kept file's [×] marks it for deletion and pressed again, now "되돌리기", keeps it.
        page.navigate(page.url() + "/edit");
        var kept = page.locator(".attachment-existing");
        assertThat(kept.locator("input[name=removeFiles]")).isHidden();
        kept.locator(".attachment-remove").click();
        assertThat(kept.locator(".attachment-remove")).hasAttribute("title", "되돌리기");
        assertThat(page.locator(".attachment-count")).hasText("0/5");
        kept.locator(".attachment-remove").click();
        assertThat(page.locator(".attachment-count")).hasText("1/5");
        page.goBack();

        open("browser-feat-reader", false);
        page.navigate("/boards/brf_files");
        page.locator("a", new Page.LocatorOptions().setHasText("파일 첨부 글")).first().click();
        var download = page.waitForDownload(() -> page.locator(".attachment-download").click());
        org.assertj.core.api.Assertions.assertThat(download.suggestedFilename()).isEqualTo("memo.txt");
        screenshot("attachment-view");
    }

    /** A name with no place to break it fits the width too. */
    @Test
    void aFileWithALongNameIsDownloadedOnAPhone() {
        var name = "server_rack_measurements_final_".repeat(3) + "v2.txt";
        open("browser-feat-writer", true);
        page.navigate("/boards/brf_files/write");
        page.locator("#title").fill("긴 이름 첨부 글");
        page.locator("#article-body").fill("휴대폰에서 받습니다.");
        page.locator("#article-files").setInputFiles(new FilePayload(name, "text/plain", "치수".getBytes(StandardCharsets.UTF_8)));
        assertThat(page.locator(".attachment-new")).hasCount(1);
        expectNoSidewaysScroll("a chosen file with a long name");
        page.locator("main form[method=post] button[type=submit]").click();
        page.waitForURL(url -> url.matches(".*/boards/brf_files/\\d+$"));
        var post = page.url().substring(page.url().indexOf("/boards/"));

        open("browser-feat-reader", true);
        page.navigate(post);
        expectNoSidewaysScroll("a file with a long name");
        screenshot("attachment-view-phone");
        var download = page.waitForDownload(() -> page.locator(".attachment-download").tap());
        org.assertj.core.api.Assertions.assertThat(download.suggestedFilename()).isEqualTo(name);
    }

    /** ↻ on a chosen photo: a quarter each time, back to the chosen file after four; other files have no such button. */
    @Test
    void aChosenPhotoIsTurnedBeforeItIsSent() {
        open("browser-feat-writer", true);
        page.navigate("/boards/brf_files/write");
        page.locator("#title").fill("돌린 사진 글");
        page.locator("#article-body").fill("사진을 돌려 올립니다.");
        page.locator("#article-files").setInputFiles(new FilePayload[]{new FilePayload("memo.txt", "text/plain",
                "메모".getBytes(StandardCharsets.UTF_8)), new FilePayload("photo.png", "image/png", TestPictures.png(40, 20))});
        var turn = page.locator(".attachment-turn");
        assertThat(turn).hasCount(1);
        for (var size : new String[]{"20x40", "40x20", "20x40", "40x20", "20x40"}) {
            turn.click();
            page.waitForFunction("""
                    async (size) => {
                        const photo = document.querySelector("#article-files").files[1];
                        const picture = await createImageBitmap(photo);
                        return photo.name === "photo.png" && `${picture.width}x${picture.height}` === size;
                    }""", size);
            assertThat(turn).isEnabled();
        }
        assertThat(page.locator(".attachment-count")).hasText("2/5");
        screenshot("attachment-turned");
        expectNoSidewaysScroll("a turned photo");
        page.locator("main form[method=post] button[type=submit]").click();
        page.waitForURL(url -> url.matches(".*/boards/brf_files/\\d+$"));
        page.waitForFunction("() => [...document.querySelectorAll('main img')]"
                + ".some(image => image.naturalWidth === 20 && image.naturalHeight === 40)");
    }

    @Test
    void aSecretPostIsShownToItsWriterAndRefusedToOthers() {
        open("browser-feat-writer", false);
        var post = write("brf_secret", "나만 보는 글", true);
        assertThat(page.locator(".article-content")).containsText("나만 보는 글 본문");

        open("browser-feat-reader", false);
        page.navigate("/boards/brf_secret");
        var row = page.locator("a", new Page.LocatorOptions().setHasText("나만 보는 글")).first();
        assertThat(row).isVisible();
        assertThat(page.locator(".secret-mark").first()).isVisible();
        // Pressed in the list, it says why and the list stays; its writer goes on to the post.
        row.click();
        assertThat(page.locator(".site-toast")).hasText("비밀글입니다. 글쓴이와 관리자만 볼 수 있습니다.");
        assertThat(page).hasURL(Pattern.compile("/boards/brf_secret$"));
        org.assertj.core.api.Assertions.assertThat(page.locator(".site-toast").boundingBox().x)
                .isGreaterThanOrEqualTo(row.boundingBox().x - 1);
        open("browser-feat-writer", false);
        page.navigate("/boards/brf_secret");
        page.locator("a", new Page.LocatorOptions().setHasText("나만 보는 글")).first().click();
        assertThat(page.locator(".article-content")).containsText("나만 보는 글 본문");

        open("browser-feat-reader", false);
        expectStatus(403);
        var refused = page.navigate(post);
        org.assertj.core.api.Assertions.assertThat(refused.status()).isEqualTo(403);
        assertThat(page.locator("main")).containsText("비밀글입니다. 글쓴이와 관리자만 볼 수 있습니다.");
        org.assertj.core.api.Assertions.assertThat(page.content()).doesNotContain("나만 보는 글 본문");
        screenshot("secret-refused");
    }

    /** The managers' line under a post: 비밀글로 shuts it to other members at once, 비밀글 해제 opens it again. */
    @Test
    void aManagerMakesAPostSecretAndOpensItAgainOnAPhone() {
        open("browser-feat-writer", true);
        var post = write("brf_secret", "관리자가 잠글 글", false);
        for (boolean secret : new boolean[]{true, false}) {
            open("browser-feat-desk", true);
            page.navigate(post);
            var button = page.locator(".post-admin .secret-button");
            assertThat(button).hasText(secret ? "비밀글로" : "비밀글 해제");
            button.click();
            assertThat(button).hasText(secret ? "비밀글 해제" : "비밀글로");
            assertThat(page.locator("h1 .secret-mark, .article-title .secret-mark")).hasCount(secret ? 1 : 0);
            expectNoSidewaysScroll("a post's managers' line");
            screenshot(secret ? "secret-locked-phone" : "secret-opened-phone");

            open("browser-feat-reader", true);
            if (secret) {
                expectStatus(403);
            }
            assertThat(page.navigate(post).status()).isEqualTo(secret ? 403 : 200);
            assertThat(page.locator("main")).containsText(secret ? "비밀글입니다. 글쓴이와 관리자만 볼 수 있습니다." : "관리자가 잠글 글 본문");
            expectNoSidewaysScroll("a post as another member meets it");
            screenshot(secret ? "secret-refused-phone" : "secret-open-to-all-phone");
        }
    }

    /** 비밀글 is on the title's line, after it at the card's right end, and Enter goes from the title to the text. It is
     *  small and faint until ticked, as few posts are secret (user request 2026-12-27), and still easy to press. */
    @Test
    void theSecretChoiceSharesTheTitlesLine() {
        open("browser-feat-writer", false);
        for (int width : new int[]{360, 1280}) {
            page.setViewportSize(width, 900);
            page.navigate("/boards/brf_secret/write");
            var choice = page.locator(".secret-choice").boundingBox();
            var box = page.locator(".secret-choice input[type=checkbox]").boundingBox();
            var title = page.locator("#title").boundingBox();
            var card = page.locator("main section").boundingBox();
            org.assertj.core.api.Assertions.assertThat(choice.x).as("after the title at %d", width)
                    .isGreaterThanOrEqualTo(title.x + title.width);
            org.assertj.core.api.Assertions.assertThat(box.y + box.height / 2).as("level with the title at %d", width)
                    .isCloseTo(title.y + title.height / 2, org.assertj.core.data.Offset.offset(3.0));
            org.assertj.core.api.Assertions.assertThat(choice.x + choice.width).as("at the right end at %d", width)
                    .isCloseTo(card.x + card.width - (width < 640 ? 16 : 20), org.assertj.core.data.Offset.offset(2.0));
            org.assertj.core.api.Assertions.assertThat(choice.height).as("room for a finger at %d", width)
                    .isGreaterThanOrEqualTo(37);
        }
        page.locator("#title").press("Enter");
        assertThat(page.locator("#article-body")).isFocused();
        screenshot("secret-choice");

        var choice = page.locator(".secret-choice");
        var tick = choice.locator("input[type=checkbox]");
        var faint = style(choice, "color");
        assertThat(choice).hasCSS("font-size", "12px");
        assertThat(tick).hasCSS("border-top-color", faint);
        tick.check();
        page.mouse().move(0, 0);
        assertThat(choice).not().hasCSS("color", faint);
        assertThat(tick).not().hasCSS("border-top-color", faint);
        screenshot("secret-choice-ticked");
    }

    /** The page of a deleted post, on a phone and a desktop: its picture, and the way on to the board's list. */
    @Test
    void aDeletedPostsAddressSaysSoAndLeadsToTheList() {
        for (boolean phone : new boolean[]{true, false}) {
            open("browser-feat-writer", phone);
            var post = write("brf_media", "지울 글", false);
            openMore();
            page.locator(".delete-button").click();
            agree();
            page.waitForURL("**/boards/brf_media?deleted");
            expectStatus(404);
            org.assertj.core.api.Assertions.assertThat(page.navigate(post).status()).isEqualTo(404);
            assertThat(page.locator("main h1")).hasText("없는 글입니다");
            assertThat(page.getByRole(com.microsoft.playwright.options.AriaRole.IMG,
                    new Page.GetByRoleOptions().setName("404 오류"))).isVisible();
            screenshot("deleted-post-" + (phone ? "phone" : "desktop"));
            expectNoSidewaysScroll("a deleted post's page");
            page.locator("main a").getByText("목록으로").click();
            page.waitForURL("**/boards/brf_media");
        }
    }

    @Test
    void aOneToOneQuestionWaitsForAnAnswerAndOnlyItsAskerSeesIt() {
        open("browser-feat-writer", false);
        write("brf_inquiry", "배송 문의", false);
        page.navigate("/boards/brf_inquiry");
        assertThat(page.locator(".answer-waiting").first()).isVisible();
        assertThat(page.locator("a", new Page.LocatorOptions().setHasText("배송 문의")).first()).isVisible();
        screenshot("inquiry-list");

        open("browser-feat-reader", false);
        page.navigate("/boards/brf_inquiry");
        assertThat(page.locator("a", new Page.LocatorOptions().setHasText("배송 문의"))).hasCount(0);
    }

    @Test
    void aOneToOneQuestionIsAskedAndAnsweredOnAPhone() {
        open("browser-feat-writer", true);
        var question = write("brf_inquiry", "휴대폰 문의", false);
        expectNoSidewaysScroll("a question");

        open("browser-feat-desk", true);
        page.navigate(question);
        page.locator("#comment-form textarea").fill("내일 도착합니다.");
        page.locator("#comment-form button[type=submit]").click();
        page.waitForURL("**?c=*");

        open("browser-feat-writer", true);
        page.navigate("/boards/brf_inquiry");
        var row = page.locator(".article-row", new Page.LocatorOptions().setHasText("휴대폰 문의"));
        assertThat(row.locator(".answer-done")).hasText("답변 완료");
        expectNoSidewaysScroll("the questions");
        screenshot("inquiry-answered-phone");
        row.locator("a").first().click();
        assertThat(page.locator(".comment")).containsText("내일 도착합니다.");
        expectNoSidewaysScroll("an answered question");
        screenshot("inquiry-answer-phone");
    }

    @Test
    void aVisitorAsksThroughTheContactFormOnAPhone() {
        open(null, true);
        page.navigate("/boards/brf_contact/contact");
        page.locator("a[data-policy-dialog]").first().click();
        var consent = page.locator("dialog.policy-dialog[open]");
        assertThat(consent).containsText("상담에 답하려고 이름과 연락처를 받습니다.");
        consent.locator("button[data-close]").last().click();
        assertThat(consent).hasCount(0);
        expectNoSidewaysScroll("contact-mobile");

        page.locator("#title").fill("상담 받고 싶어요");
        page.getByLabel("이름").fill("김방문");
        page.getByLabel("연락처").fill("010-1234-5678");
        page.locator("#password").fill("visit-pw-1");
        page.locator("#article-body").fill("견적 상담 부탁드립니다.");
        page.locator("#agreeInquiry").check();
        screenshot("contact-mobile");
        page.locator("main form[method=post] button[type=submit]").click();
        assertThat(page.locator(".inquiry-sent")).containsText("문의가 접수되었습니다.");
        expectNoSidewaysScroll("contact-sent-mobile");
        // It went up: neither the receipt nor the next page says that something is still to be sent.
        assertThat(page.locator(".post-unsent")).hasCount(0);
        page.navigate("/boards/brf_poll");
        assertThat(page.locator(".post-unsent")).hasCount(0);
    }

    @Test
    void aManagerShowsAnInquirysContactInPlace() {
        open(null, false);
        page.navigate("/boards/brf_contact/contact");
        page.locator("#title").fill("연락 부탁드려요");
        page.getByLabel("이름").fill("박상담");
        page.getByLabel("연락처").fill("010-8765-4321");
        page.locator("#password").fill("visit-pw-2");
        page.locator("#article-body").fill("전화 주세요.");
        page.locator("#agreeInquiry").check();
        page.locator("main form[method=post] button[type=submit]").click();
        assertThat(page.locator(".inquiry-sent")).isVisible();

        open("browser-feat-desk", false);
        page.navigate("/boards/brf_contact");
        page.locator("#content a", new Page.LocatorOptions().setHasText("연락 부탁드려요")).first().click();
        assertThat(page.locator(".skin-values")).containsText("010-****-4321");
        screenshot("inquiry-masked");
        page.getByText("개인정보 보기").click();
        assertThat(page.locator(".skin-values")).containsText("010-8765-4321");
        assertThat(page.locator(".skin-values")).containsText("박상담");
        assertThat(page.locator(".article-author")).containsText("박상담 (비회원)");
        assertThat(page.getByText("개인정보 보기")).hasCount(0);
        screenshot("inquiry-shown");
    }
}
