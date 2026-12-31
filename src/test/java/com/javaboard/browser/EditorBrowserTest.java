package com.javaboard.browser;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardAttachments;
import com.javaboard.domain.board.BoardEditor;
import com.javaboard.domain.board.BoardGroup;
import com.javaboard.domain.board.BoardSettings;
import com.javaboard.domain.board.BoardVoting;
import com.javaboard.domain.board.ContentFormat;
import com.javaboard.domain.board.DeletedCommentDisplay;
import com.javaboard.domain.member.User;
import com.javaboard.domain.member.UserProfile;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclPolicy;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.repository.board.BoardGroupRepository;
import com.javaboard.repository.board.BoardRepository;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.service.board.MinimumLengths;
import com.javaboard.support.BrowserTest;
import com.javaboard.support.BrowserTestSupport;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Locator;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.support.TransactionTemplate;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

/**
 * The web editor (site-ui/editor.js, Tiptap) in headless Chromium on a phone and a desktop: the toolbar shows the
 * allowed features and stays in sight over a long text, text typed with bold, a heading and a colour, a picture uploaded from the image button and shown
 * in the editor, a table with a row added from its tools, the post saved and shown as the server's HTML. No script errors or CSP violations, nothing scrolls
 * sideways. Screenshots go to build/browser-screenshots.
 */
@BrowserTest
class EditorBrowserTest extends BrowserTestSupport {

    private static final String PASSWORD = "Br0wser!editor";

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

    @BeforeAll
    void seed() {
        transactionTemplate.executeWithoutResult(status -> {
            for (var screen : new String[]{"mobile", "desktop", "extras", "answer"}) {
                var user = userRepository.save(new User("browser-editor-" + screen, passwordEncoder.encode(PASSWORD)));
                entityManager.persist(new UserProfile(user, "편집기" + screen));
            }
        });
        var group = groupRepository.save(new BoardGroup("bre_group", "편집기 그룹", 0, true));
        for (var code : new String[]{"bre_mobile", "bre_desktop"}) {
            boardRepository.save(new Board(group, code, new BoardSettings("편집기 " + code.substring(4), null, 15,
                    DeletedCommentDisplay.SHOW_TEXT, 0, true, BoardVoting.OFF, false, false, BoardAttachments.OFF,
                    new BoardEditor(ContentFormat.RICH, 5120))));
        }
        boardRepository.save(new Board(group, "bre_text", new BoardSettings("텍스트", null, 15,
                DeletedCommentDisplay.SHOW_TEXT, 0, true)));
        for (var permission : new AclPermission[]{AclPermission.LIST, AclPermission.READ}) {
            aclPolicyRepository.save(AclPolicy.allow("BOARD_GROUP", String.valueOf(group.getId()), permission,
                    AclSubjectType.LEVEL, "1"));
        }
        for (var permission : new AclPermission[]{AclPermission.WRITE, AclPermission.REPLY}) {
            aclPolicyRepository.save(AclPolicy.allow("BOARD_GROUP", String.valueOf(group.getId()), permission,
                    AclSubjectType.LEVEL, "2"));
        }
    }

    private static Path picture() throws Exception {
        var image = new BufferedImage(40, 20, BufferedImage.TYPE_INT_RGB);
        var graphics = image.createGraphics();
        graphics.setColor(Color.ORANGE);
        graphics.fillRect(0, 0, 40, 20);
        graphics.dispose();
        var file = Files.createTempFile("editor-picture", ".png");
        ImageIO.write(image, "png", file.toFile());
        return file;
    }

    @ParameterizedTest
    @ValueSource(strings = {"mobile", "desktop"})
    void theToolsStayInSightOverALongText(String screen) {
        openPage(screen.equals("mobile")
                ? new Browser.NewContextOptions().setViewportSize(360, 740).setIsMobile(true).setHasTouch(true)
                : new Browser.NewContextOptions().setViewportSize(1280, 800));
        page.navigate("/login");
        page.locator("#username").fill("browser-editor-" + screen);
        page.locator("#password").fill(PASSWORD);
        page.locator("#content button[type=submit]").click();
        page.waitForURL(url -> url.endsWith(":" + port + "/"));
        page.navigate("/boards/bre_" + screen + "/write");
        var editor = page.locator(".rich-editor.rich-ready");
        editor.locator(".ProseMirror").click();
        for (int line = 0; line < 45; line++) {
            page.keyboard().insertText("긴 글의 한 줄");
            page.keyboard().press("Enter");
        }
        var bold = editor.locator("button[aria-label='굵게']");
        assertThat(bold).isInViewport();
        var tools = editor.locator(".rich-tools").boundingBox();
        org.assertj.core.api.Assertions.assertThat(tools.y).as("at the top of the window").isBetween(-1.0, 1.0);
        org.assertj.core.api.Assertions.assertThat(tools.height).as("one row on a phone, two on a desktop")
                .isLessThan(screen.equals("mobile") ? 60 : 100);
        screenshot(screen + "-editor-long");

        // The cursor going up stays below the tools.
        EditorBrowserTestSupport.tool(page, "표 넣기").click();
        assertThat(editor.locator(".rich-table-tools[aria-label=표]")).isInViewport();
        for (int line = 0; line < 40; line++) {
            page.keyboard().press("ArrowUp");
        }
        var cursor = ((Number) page.evaluate("() => { const at = getSelection().anchorNode;"
                + " return (at.nodeType === 1 ? at : at.parentElement).getBoundingClientRect().top; }")).doubleValue();
        var shown = editor.locator(".rich-tools").boundingBox();
        org.assertj.core.api.Assertions.assertThat(cursor).as("the cursor's line is below the tools")
                .isGreaterThanOrEqualTo(shown.y + shown.height - 1);
        expectNoSidewaysScroll(screen + "-editor-long");
    }

    @ParameterizedTest
    @ValueSource(strings = {"mobile", "desktop"})
    void aMemberWritesWithTheEditor(String screen) throws Exception {
        openPage(screen.equals("mobile")
                ? new Browser.NewContextOptions().setViewportSize(360, 740).setIsMobile(true).setHasTouch(true)
                : new Browser.NewContextOptions().setViewportSize(1280, 800));
        page.navigate("/login");
        page.locator("#username").fill("browser-editor-" + screen);
        page.locator("#password").fill(PASSWORD);
        page.locator("#content button[type=submit]").click();
        page.waitForURL(url -> url.endsWith(":" + port + "/"));

        page.navigate("/boards/bre_" + screen + "/write");
        var editor = page.locator(".rich-editor.rich-ready");
        assertThat(editor).isVisible();
        assertThat(page.locator("#article-body")).isHidden();
        assertThat(editor.locator(".rich-toolbar button[aria-label='굵게']")).isVisible();
        // Marks instead of words, so more tools fit on a phone's row; each keeps its name for the pointer and a reader.
        for (var tool : java.util.List.of("큰 제목", "번호 목록", "가운데 정렬", "링크", "표 넣기", "이미지 넣기 (PNG, JPEG, GIF, WebP)")) {
            var button = editor.locator(".rich-tools button[aria-label='" + tool + "'][title='" + tool + "']");
            EditorBrowserTestSupport.tool(page, tool);
            assertThat(button.locator("svg path").first()).isVisible();
            assertThat(button).hasText("");
        }
        for (var video : java.util.List.of("유튜브 동영상 넣기", "틱톡 동영상 넣기")) {
            assertThat(EditorBrowserTestSupport.tool(page, video).locator("svg path")).isVisible();
        }

        page.keyboard().press("Escape");

        page.locator("#title").fill("편집기로 쓴 글");
        var surface = editor.locator(".ProseMirror");
        surface.click();
        EditorBrowserTestSupport.tool(page, "큰 제목").click();
        page.keyboard().type("큰 제목");
        page.keyboard().press("Enter");
        // A colour switched on for the next text and off again, then bold on and off while typing.
        var color = editor.locator("select.rich-color");
        EditorBrowserTestSupport.tool(page, "글자색");
        color.selectOption("red");
        assertThat(surface).isFocused();
        page.keyboard().type("빨간 글");
        EditorBrowserTestSupport.tool(page, "글자색");
        color.selectOption("none");
        assertThat(surface).isFocused();
        page.keyboard().press("Enter");
        var bold = editor.locator("button[aria-label='굵게']");
        bold.click();
        assertThat(bold).hasAttribute("aria-pressed", "true");
        assertThat(surface).isFocused();
        page.keyboard().type("굵은 글");
        bold.click();
        assertThat(bold).hasAttribute("aria-pressed", "false");
        assertThat(surface).isFocused();
        page.keyboard().type(" 보통 글");
        page.keyboard().press("Enter");

        // The count in the editor's corner is the text people see (as the server counts it), not the formatting.
        var counted = page.locator(".char-count[data-char-count-for=article-body]");
        assertThat(counted).isVisible();
        assertThat(counted.locator(".char-count-value")).hasText("19");
        org.assertj.core.api.Assertions.assertThat(page.locator("#article-body").inputValue())
                .isEqualTo("큰 제목\n빨간 글\n굵은 글 보통 글");

        editor.locator("input[type=file]").setInputFiles(picture());
        assertThat(surface.locator("img.rich-image")).hasCount(1);
        page.waitForFunction("() => document.querySelector('.ProseMirror img.rich-image').naturalWidth > 0");

        turnThePicture(surface, screen);

        // A table: its tools show only while the cursor is in it.
        var tableTools = editor.locator(".rich-table-tools[aria-label=표]");
        assertThat(tableTools).isHidden();
        EditorBrowserTestSupport.tool(page, "표 넣기").click();
        assertThat(tableTools).isVisible();
        page.keyboard().type("부품");
        page.keyboard().press("Tab");
        page.keyboard().type("가격");
        tableTools.locator("button[aria-label='아래에 줄 넣기']").click();
        assertThat(surface.locator("table tr")).hasCount(4);
        screenshot(screen + "-editor-write");
        expectNoSidewaysScroll(screen + "-editor-write");

        if (screen.equals("desktop")) {
            // Sent after the sign-in ran out: back on the form after signing in, the editor holds the same document.
            context.clearCookies();
            page.locator("main form[method=post] button[type=submit]").last().click();
            page.waitForURL("**/login?expired");
            page.locator("#username").fill("browser-editor-" + screen);
            page.locator("#password").fill(PASSWORD);
            page.locator("#content button[type=submit]").click();
            page.waitForURL(url -> url.endsWith(":" + port + "/"));
            page.locator(".post-unsent a").click();
            page.waitForURL("**/boards/bre_" + screen + "/write");
            assertThat(page.locator(".post-restored")).isVisible();
            assertThat(page.locator("#title")).hasValue("편집기로 쓴 글");
            assertThat(surface.locator("h2")).hasText("큰 제목");
            assertThat(surface.locator("img.rich-image")).hasCount(1);
        }
        page.locator("main form[method=post] button[type=submit]").last().click();
        page.waitForURL("**/boards/bre_" + screen + "/*");
        var content = page.locator(".rich-content").first();
        assertThat(content.locator("h2")).hasText("큰 제목");
        assertThat(content.locator("strong")).hasText("굵은 글");
        assertThat(content.locator("span.text-color-red")).hasText("빨간 글");
        assertThat(content.locator("p", new com.microsoft.playwright.Locator.LocatorOptions().setHasText("보통 글")))
                .hasText("굵은 글 보통 글");
        assertThat(content.locator("img")).hasCount(1);
        assertThat(content.locator(".rich-table table tr")).hasCount(4);
        assertThat(content.locator(".rich-table th").first()).hasText("부품");
        page.waitForFunction("() => document.querySelector('.rich-content img').naturalWidth > 0");
        screenshot(screen + "-editor-view");
        expectNoSidewaysScroll(screen + "-editor-view");
    }

    /**
     * 사진 돌리기, shown only while the picture is selected: the 40x20 picture stands after one turn, lies again after
     * two, and turns made before are not uploaded again. Leaves the picture lying and the cursor in the line after it.
     */
    private void turnThePicture(Locator surface, String screen) {
        var photoTools = page.locator(".rich-table-tools[aria-label='사진']");
        var right = photoTools.locator("button[aria-label='사진을 오른쪽으로 90도 돌리기']");
        var left = photoTools.locator("button[aria-label='사진을 왼쪽으로 90도 돌리기']");
        var uploads = new AtomicInteger();
        page.onRequest(request -> {
            if ("POST".equals(request.method()) && request.url().endsWith("/images")) {
                uploads.incrementAndGet();
            }
        });
        var image = surface.locator("img.rich-image");
        image.click();
        assertThat(photoTools).isVisible();
        right.click();
        waitForPicture(20, 40);
        assertThat(photoTools).isVisible();
        screenshot(screen + "-editor-photo-turned");
        expectNoSidewaysScroll(screen + "-editor-photo-turned");
        right.click();
        waitForPicture(40, 20);
        left.click();
        waitForPicture(20, 40);
        left.click();
        waitForPicture(40, 20);
        org.assertj.core.api.Assertions.assertThat(uploads).as("a quarter and a half turn").hasValue(2);
        assertThat(image).hasCount(1);
        page.keyboard().press("ArrowRight");
        page.keyboard().press("Enter");
    }

    private void waitForPicture(int width, int height) {
        page.waitForFunction("([width, height]) => { const image = document.querySelector('.ProseMirror img.rich-image');"
                + " return image.naturalWidth === width && image.naturalHeight === height; }", List.of(width, height));
    }

    /** 원글 내용 가져오기 on the reply form (site-ui/quote-button.js): in, off until the writer takes it out, and in again, in the editor and a text box. */
    @ParameterizedTest
    @ValueSource(strings = {"mobile", "desktop"})
    void aReplyQuotesThePostItAnswers(String screen) {
        openPage(screen.equals("mobile")
                ? new Browser.NewContextOptions().setViewportSize(360, 740).setIsMobile(true).setHasTouch(true)
                : new Browser.NewContextOptions().setViewportSize(1280, 800));
        page.navigate("/login");
        page.locator("#username").fill("browser-editor-answer");
        page.locator("#password").fill(PASSWORD);
        page.locator("#content button[type=submit]").click();
        page.waitForURL(url -> url.endsWith(":" + port + "/"));
        var submit = page.locator("main form[method=post] button[type=submit]").last();

        page.navigate("/boards/bre_" + screen + "/write");
        page.locator("#title").fill("램 네 장");
        var surface = page.locator(".rich-editor.rich-ready .ProseMirror");
        surface.click();
        page.keyboard().type("네 장이면 안 켜집니다.");
        page.keyboard().press("Enter");
        page.keyboard().type("두 장은 됩니다.");
        submit.click();
        page.waitForURL(java.util.regex.Pattern.compile("/boards/bre_" + screen + "/\\d+$"));
        page.navigate(page.url() + "/reply");

        // As on a new post's form, nothing stands over the title: "Re: " says that it is a reply.
        assertThat(page.locator("h1#form-title")).hasText("답글 쓰기");
        org.assertj.core.api.Assertions.assertThat(page.locator("h1#form-title").boundingBox().width).isLessThanOrEqualTo(1);
        assertThat(page.locator("#title")).hasValue("Re: 램 네 장");
        var button = page.locator("#article-quote");
        var quote = surface.locator("blockquote");
        assertThat(button).hasText("원글 내용 가져오기");
        assertThat(button).isEnabled();
        assertThat(quote).hasCount(0);
        // It takes no line of its own: in the corner of the text's part, across from the count.
        var corner = button.boundingBox();
        var part = page.locator(".text-box").boundingBox();
        org.assertj.core.api.Assertions.assertThat(corner.y + corner.height).isCloseTo(part.y + part.height, org.assertj.core.data.Offset.offset(1.0));
        org.assertj.core.api.Assertions.assertThat(corner.x + corner.width).isLessThan(page.locator(".char-count[data-char-count-for=article-body]").boundingBox().x);
        surface.click();
        page.keyboard().type("바이오스를");
        button.click();
        assertThat(button).isDisabled();
        assertThat(button).hasText("원글 내용 가져오기");
        assertThat(quote.locator("p")).hasText(new java.util.regex.Pattern[]{
                java.util.regex.Pattern.compile("^네 장이면 안 켜집니다\\.$"),
                java.util.regex.Pattern.compile("^두 장은 됩니다\\.$")});
        page.keyboard().type(" 올리세요.");
        assertThat(surface.locator("p").first()).hasText("바이오스를 올리세요.");
        screenshot(screen + "-reply-quote");
        expectNoSidewaysScroll(screen + "-reply-quote");
        page.keyboard().press("Control+a");
        page.keyboard().press("Backspace");
        assertThat(quote).hasCount(0);
        assertThat(button).isEnabled();
        page.keyboard().type("바이오스를 올리세요.");
        button.click();
        assertThat(quote).hasCount(1);
        submit.click();
        page.waitForURL(java.util.regex.Pattern.compile("/boards/bre_" + screen + "/\\d+$"));
        assertThat(page.locator(".rich-content blockquote").first()).containsText("두 장은 됩니다.");

        page.navigate("/boards/bre_text/write");
        page.locator("#title").fill("텍스트 글");
        page.locator("#article-body").fill("텍스트 원글");
        submit.click();
        page.waitForURL(java.util.regex.Pattern.compile("/boards/bre_text/\\d+$"));
        page.navigate(page.url() + "/reply");
        var body = page.locator("#article-body");
        body.fill("내 답글");
        button.click();
        assertThat(button).isDisabled();
        assertThat(body).hasValue("내 답글\n\n----- 원글 -----\n텍스트 원글");
        screenshot(screen + "-reply-quote-text");
        body.fill("내 답글");
        assertThat(button).isEnabled();
    }

    /** Tab from the title goes to the text, past the tools; Shift+Tab from the text reaches them, for the keyboard alone. */
    @Test
    void tabGoesFromTheTitleToTheText() {
        openPage(new Browser.NewContextOptions().setViewportSize(1280, 800));
        page.navigate("/login");
        page.locator("#username").fill("browser-editor-extras");
        page.locator("#password").fill(PASSWORD);
        page.locator("#content button[type=submit]").click();
        page.waitForURL(url -> url.endsWith(":" + port + "/"));

        // The board's name stands over the form as over the list (which has the row of boards above it as well).
        page.navigate("/boards/bre_desktop");
        var onList = page.locator("#board-title").boundingBox();
        var listBox = page.locator(".board-list-paper").boundingBox();
        page.navigate("/boards/bre_desktop/write");
        var onForm = page.locator(".board-name-link").boundingBox();
        org.assertj.core.api.Assertions.assertThat(onForm.x).isCloseTo(onList.x, org.assertj.core.api.Assertions.within(1.0));
        org.assertj.core.api.Assertions.assertThat(page.locator("main > section").boundingBox().y - onForm.y)
                .isCloseTo(listBox.y - onList.y, org.assertj.core.api.Assertions.within(1.0));
        var editor = page.locator(".rich-editor.rich-ready");
        var surface = editor.locator(".ProseMirror");
        assertThat(surface).isVisible();
        // No "글쓰기" over the form; the heading is there for screen readers only.
        assertThat(page.locator("h1#form-title")).hasText("글쓰기");
        org.assertj.core.api.Assertions.assertThat(page.locator("h1#form-title").boundingBox().width).isLessThanOrEqualTo(1);
        page.locator("#title").click();
        page.keyboard().type("탭으로 옮기기");
        page.keyboard().press("Tab");
        page.keyboard().type("바로 본문");
        assertThat(surface).isFocused();
        assertThat(surface).hasText("바로 본문");

        page.keyboard().press("Shift+Tab");
        assertThat(editor.locator(".rich-toolbar :focus")).hasCount(1);
        page.keyboard().press("Shift+Tab");
        assertThat(editor.locator(".rich-toolbar :focus")).hasCount(1);
        page.keyboard().press("Tab");
        assertThat(editor.locator(".rich-toolbar :focus")).hasCount(1);

        // The colours still open with a mouse from the title.
        page.locator("#title").click();
        editor.locator("select.rich-color").focus();
        assertThat(editor.locator("select.rich-color")).isFocused();
    }

    /** Nothing stands between the title and the text until a title too short is left; an empty one says nothing. */
    @Test
    void aTitleTooShortIsToldOnLeavingIt() {
        siteSettings().set(MinimumLengths.Kind.TITLE.key(), "5");
        try {
            openPage(new Browser.NewContextOptions().setViewportSize(1280, 800));
            page.navigate("/login");
            page.locator("#username").fill("browser-editor-extras");
            page.locator("#password").fill(PASSWORD);
            page.locator("#content button[type=submit]").click();
            page.waitForURL(url -> url.endsWith(":" + port + "/"));

            page.navigate("/boards/bre_desktop/write");
            var surface = page.locator(".rich-editor.rich-ready .ProseMirror");
            assertThat(surface).isVisible();
            var title = page.locator("#title");
            var error = page.locator("#title-error");
            assertThat(page.locator("#title-hint")).hasCount(0);
            title.click();
            page.keyboard().press("Tab");
            assertThat(surface).isFocused();
            assertThat(error).hasCount(0);

            title.click();
            page.keyboard().type("가 나 다 라");
            assertThat(error).hasCount(0);
            page.keyboard().press("Tab");
            assertThat(surface).isFocused();
            assertThat(error).hasText("제목은 5자 이상 입력하세요.");
            assertThat(page.locator(".site-toast")).hasText("제목은 5자 이상 입력하세요.");
            screenshot("desktop-title-too-short");
            title.fill("가나다라마");
            assertThat(error).hasCount(0);
        } finally {
            siteSettings().set(MinimumLengths.Kind.TITLE.key(), "0");
        }
    }

    @org.junit.jupiter.api.Test
    void highlightsCheckListsAndFolds() {
        openPage(new Browser.NewContextOptions().setViewportSize(1280, 800));
        page.navigate("/login");
        page.locator("#username").fill("browser-editor-extras");
        page.locator("#password").fill(PASSWORD);
        page.locator("#content button[type=submit]").click();
        page.waitForURL(url -> url.endsWith(":" + port + "/"));

        page.navigate("/boards/bre_desktop/write");
        var editor = page.locator(".rich-editor.rich-ready");
        page.locator("#title").fill("체크 목록과 접기");
        var surface = editor.locator(".ProseMirror");
        surface.click();
        page.keyboard().type("중요한 말");
        page.keyboard().press("Shift+Home");
        editor.locator("button[aria-label='형광펜']").click();
        page.keyboard().press("End");
        page.keyboard().press("Enter");
        editor.locator("button[aria-label='형광펜']").click();

        editor.locator("button[aria-label='체크 목록']").click();
        page.keyboard().type("메모리");
        page.keyboard().press("Enter");
        page.keyboard().type("선 정리");
        page.keyboard().press("Enter");
        page.keyboard().press("Enter");
        surface.locator("ul[data-type=taskList] input[type=checkbox]").first().check();

        editor.locator("button[aria-label='접기 칸 (누르면 펼쳐짐)']").click();
        page.keyboard().type("사양");
        page.keyboard().press("Enter");
        page.keyboard().type("CPU 8코어");
        screenshot("desktop-editor-extras");

        page.locator("main form[method=post] button[type=submit]").last().click();
        page.waitForURL("**/boards/bre_desktop/*");
        var content = page.locator(".rich-content").first();
        assertThat(content.locator("mark")).hasText("중요한 말");
        assertThat(content.locator(".rich-tasks li")).hasCount(2);
        assertThat(content.locator(".rich-tasks li.done")).hasText("완료: 메모리");
        var fold = content.locator("details.rich-details");
        assertThat(fold.locator("summary")).hasText("사양");
        assertThat(fold.locator("p", new com.microsoft.playwright.Locator.LocatorOptions().setHasText("CPU 8코어"))).isHidden();
        fold.locator("summary").click();
        assertThat(fold.locator("p", new com.microsoft.playwright.Locator.LocatorOptions().setHasText("CPU 8코어"))).isVisible();
        screenshot("desktop-editor-extras-view");
    }

    /**
     * The app's own page: the app (played here by the page's channel) hands over the tools and a document, gives the
     * pictures the page asks for and gets the finished document back. No upload or sign-in happens in the page.
     */
    @org.junit.jupiter.api.Test
    void theAppOpensTheEditorAlone() {
        openPage(new Browser.NewContextOptions().setViewportSize(390, 700).setIsMobile(true).setHasTouch(true));
        page.addInitScript("window.told = []; window.JavaboardApp = { postMessage: (text) => window.told.push(JSON.parse(text)) };");
        page.navigate("/app/editor");
        page.waitForFunction("() => told.some((message) => message.type === 'ready')");
        assertThat(page.locator(".rich-editor.rich-ready")).hasCount(0);
        page.evaluate("""
                () => javaboardApp.open({ features: ['bold', 'image', 'textColor'], colors: ['red:빨강'],
                    uploadUrl: '/api/v1/boards/free/images', doc: JSON.stringify({ type: 'doc', content: [
                        { type: 'paragraph', content: [{ type: 'text', text: '굵은 글', marks: [{ type: 'bold' }] }] },
                        { type: 'image', attrs: { id: 7, alt: '사진' } }] }) })""");
        var surface = page.locator(".rich-ready .ProseMirror");
        assertThat(surface.locator("strong")).hasText("굵은 글");
        assertThat(page.locator("button[aria-label$='동영상 넣기']")).hasCount(0);

        // The picture of the document comes from the app, and so does a new one.
        page.waitForFunction("() => told.some((message) => message.type === 'needImage' && message.id === 7)");
        // "굵은 글", the picture's own line "[이미지]": counted as the server counts them, and again as the member writes.
        page.waitForFunction("() => told.filter((message) => message.type === 'length').at(-1)?.length === 10");
        var picture = "data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='20' height='10'/%3E";
        page.evaluate("(address) => javaboardApp.showImage(7, address)", picture);
        page.waitForFunction("() => document.querySelector('.ProseMirror img').naturalWidth === 20");
        surface.locator("strong").click();
        page.keyboard().press("End");
        page.keyboard().type("!");
        page.waitForFunction("() => told.filter((message) => message.type === 'length').at(-1).length === 11");
        // An address alone on its line is told as well: the app says when its summary comes.
        page.keyboard().press("Enter");
        page.keyboard().insertText("https://news.example.com/a");
        page.waitForFunction("() => told.filter((message) => message.type === 'length').at(-1).links?.join() === 'https://news.example.com/a'");
        page.keyboard().press("ControlOrMeta+z");
        page.locator("button[aria-label='이미지 넣기']").click();
        page.waitForFunction("() => told.some((message) => message.type === 'pickImages')");
        page.evaluate("(address) => javaboardApp.insertImage(8, 'cat.png', address)", picture);
        assertThat(surface.locator("img")).hasCount(2);
        // This app did not say that it can turn pictures; the page sizes, moves and deletes them by itself.
        surface.locator("img").last().click();
        var photoTools = page.locator(".rich-table-tools[aria-label='사진'] button:visible");
        assertThat(photoTools).hasCount(8);
        assertThat(photoTools.first()).hasAttribute("aria-label", "작게 (글 폭의 40%)");
        assertThat(photoTools.nth(4)).hasAttribute("aria-label", "사진을 위로 옮기기");
        photoTools.first().click();
        screenshot("mobile-app-editor");
        expectNoSidewaysScroll("mobile-app-editor");

        page.evaluate("() => javaboardApp.send()");
        var answer = (java.util.Map<?, ?>) page.evaluate("() => told.find((message) => message.type === 'value')");
        org.assertj.core.api.Assertions.assertThat((String) answer.get("doc")).contains("\"id\":7", "\"id\":8", "\"alt\":\"cat\"")
                .doesNotContain("data:image");
        org.assertj.core.api.Assertions.assertThat((String) answer.get("text")).contains("굵은 글", "[이미지]");
        org.assertj.core.api.Assertions.assertThat((String) answer.get("html"))
                .contains("src=\"/api/v1/boards/free/images/7\"", "rich-size-40").doesNotContain("data:image");
    }

    /** An app that turns pictures gets the 사진 돌리기 buttons: it is asked, and hands over the turned picture's number. */
    @Test
    void theAppTurnsAPicture() {
        openPage(new Browser.NewContextOptions().setViewportSize(390, 700).setIsMobile(true).setHasTouch(true));
        page.addInitScript("window.told = []; window.JavaboardApp = { postMessage: (text) => window.told.push(JSON.parse(text)) };");
        page.navigate("/app/editor");
        page.waitForFunction("() => told.some((message) => message.type === 'ready')");
        page.evaluate("""
                () => {
                    javaboardApp.open({ features: ['image'], colors: [], turnsImages: true,
                        uploadUrl: '/api/v1/boards/free/images', doc: JSON.stringify({ type: 'doc', content: [
                            { type: 'image', attrs: { id: 7, alt: '사진' } }, { type: 'paragraph' }] }) });
                    javaboardApp.showImage(7, "data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='40' height='20'/%3E");
                }""");
        page.waitForFunction("() => document.querySelector('.ProseMirror img').naturalWidth === 40");
        page.locator(".ProseMirror img").click();
        page.locator("button[aria-label='사진을 왼쪽으로 90도 돌리기']").click();
        page.waitForFunction("() => told.some((message) => message.type === 'turnImage' && message.id === 7 && message.quarters === 3)");
        page.evaluate("() => javaboardApp.replaceImage(7, 8, \"data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='20' height='40'/%3E\")");
        page.waitForFunction("() => document.querySelector('.ProseMirror img').naturalHeight === 40");
        page.evaluate("() => javaboardApp.send()");
        var answer = (java.util.Map<?, ?>) page.evaluate("() => told.find((message) => message.type === 'value')");
        org.assertj.core.api.Assertions.assertThat((String) answer.get("doc")).contains("\"id\":8", "\"alt\":\"사진\"")
                .doesNotContain("\"id\":7");
    }

    /** A video from a phone's TikTok share: the short address becomes the video, in the site's editor and in the app's. */
    @ParameterizedTest
    @ValueSource(strings = {"mobile", "desktop"})
    void aMemberPutsInATiktokVideo(String screen) {
        openPage(screen.equals("mobile")
                ? new Browser.NewContextOptions().setViewportSize(360, 740).setIsMobile(true).setHasTouch(true)
                : new Browser.NewContextOptions().setViewportSize(1280, 800));
        context.route("https://www.tiktok.com/**", route -> route.fulfill(
                new com.microsoft.playwright.Route.FulfillOptions().setStatus(200).setContentType("text/html").setBody("")));
        context.route("**/editor/video?url=*", route -> route.fulfill(new com.microsoft.playwright.Route.FulfillOptions()
                .setStatus(route.request().url().contains("ZSgood11") ? 200 : 400).setContentType("application/json")
                .setBody(route.request().url().contains("ZSgood11") ? "{\"id\":\"7234567890123456789\"}" : "{\"detail\":\"찾지 못했습니다.\"}")));
        page.navigate("/login");
        page.locator("#username").fill("browser-editor-" + screen);
        page.locator("#password").fill(PASSWORD);
        page.locator("#content button[type=submit]").click();
        page.waitForURL(url -> url.endsWith(":" + port + "/"));
        page.navigate("/boards/bre_" + screen + "/write");
        var editor = page.locator(".rich-editor.rich-ready");
        page.locator("#title").fill("틱톡 영상");
        editor.locator(".ProseMirror").click();
        page.keyboard().type("재미있는 영상");
        page.keyboard().press("Enter");

        var frame = editor.locator(".editor-tiktok iframe");
        putInVideo(editor, "https://vt.tiktok.com/ZSgone11/");
        assertThat(editor.locator(".rich-ask-problem")).hasText("찾지 못했습니다.");
        assertThat(frame).hasCount(0);
        putInVideo(editor, "이 영상 봐 https://vt.tiktok.com/ZSgood11/");
        assertThat(frame).hasAttribute("src", "https://www.tiktok.com/player/v1/7234567890123456789?loop=1");
        assertThat(editor.locator(".rich-ask")).hasCount(0);
        expectNoSidewaysScroll(screen + "-editor-tiktok");

        page.locator("main form[method=post] button[type=submit]").last().click();
        page.waitForURL(java.util.regex.Pattern.compile("/boards/bre_" + screen + "/\\d+$"));
        var shown = page.locator(".rich-content .editor-tiktok iframe");
        assertThat(shown).hasAttribute("src", "https://www.tiktok.com/player/v1/7234567890123456789?loop=1");
        var box = shown.boundingBox();
        org.assertj.core.api.Assertions.assertThat(box.height).as("a tall video").isGreaterThan(box.width * 1.7);
        expectNoSidewaysScroll(screen + "-view-tiktok");
        screenshot(screen + "-view-tiktok");
    }

    /** Types the address into the box under the button, which is in sight, and sends it with Enter. */
    private void putInVideo(Locator editor, String address) {
        var button = editor.locator("button[aria-label='틱톡 동영상 넣기']");
        if (editor.locator(".rich-ask").count() == 0) {
            EditorBrowserTestSupport.tool(page, "틱톡 동영상 넣기").click();
        }
        // On a phone the button went back behind "더보기", so the box hangs there.
        if (!button.isVisible()) {
            button = editor.locator(".rich-toolbar button[aria-label='더보기']");
        }
        var ask = editor.locator(".rich-ask");
        assertThat(ask).isInViewport(new com.microsoft.playwright.assertions.LocatorAssertions.IsInViewportOptions().setRatio(1));
        var at = button.boundingBox();
        var box = ask.boundingBox();
        org.assertj.core.api.Assertions.assertThat(box.y - at.y - at.height).as("right under the button").isBetween(0.0, 12.0);
        org.assertj.core.api.Assertions.assertThat(at.x + at.width / 2).as("beside the button").isBetween(box.x, box.x + box.width);
        ask.locator("input").fill(address);
        ask.locator("input").press("Enter");
    }

    /** The link box: a wrong address is said in it, Enter does not send the post, Escape and a press outside close it. */
    @Test
    void aLinkIsPutInFromTheBoxUnderItsButton() {
        openPage(new Browser.NewContextOptions().setViewportSize(1280, 800));
        page.navigate("/app/editor");
        page.waitForFunction("() => window.javaboardApp");
        page.evaluate("() => javaboardApp.open({ features: ['link'], colors: [], uploadUrl: '', doc: '' })");
        var surface = page.locator(".ProseMirror");
        surface.click();
        page.keyboard().type("자바보드");
        page.keyboard().press("ControlOrMeta+a");
        var button = page.locator("button[aria-label='링크']");
        var ask = page.locator(".rich-ask");
        button.click();
        assertThat(ask.locator("input")).isFocused();
        ask.locator("input").fill("javascript:alert(1)");
        ask.locator("input").press("Enter");
        assertThat(ask.locator(".rich-ask-problem")).containsText("https://");
        ask.locator("input").fill("https://example.com/a");
        ask.locator("input").press("Enter");
        assertThat(ask).hasCount(0);
        assertThat(surface.locator("a[href='https://example.com/a']")).hasText("자바보드");

        button.click();
        assertThat(ask.locator("input")).hasValue("https://example.com/a");
        page.keyboard().press("Escape");
        assertThat(ask).hasCount(0);
        assertThat(surface).isFocused();
        button.click();
        surface.click(new Locator.ClickOptions().setPosition(400, 300));
        assertThat(ask).hasCount(0);
        surface.locator("a").evaluate("(link) => getSelection().selectAllChildren(link)");
        button.click();
        ask.locator(".rich-ask-remove").click();
        assertThat(surface.locator("a")).hasCount(0);
        assertThat(surface).hasText("자바보드");
    }

    /** The app asks the server itself (its token never enters the page); an app from before that is told to update. */
    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void theAppReadsATiktokShortAddress(boolean readsVideos) {
        openPage(new Browser.NewContextOptions().setViewportSize(390, 700).setIsMobile(true).setHasTouch(true));
        context.route("https://www.tiktok.com/**", route -> route.fulfill(
                new com.microsoft.playwright.Route.FulfillOptions().setStatus(200).setContentType("text/html").setBody("")));
        page.addInitScript("window.told = []; window.JavaboardApp = { postMessage: (text) => window.told.push(JSON.parse(text)) };");
        page.navigate("/app/editor");
        page.waitForFunction("() => told.some((message) => message.type === 'ready')");
        page.evaluate("(readsVideos) => javaboardApp.open({ features: ['tiktok'], colors: [], uploadUrl: '', doc: '', readsVideos })", readsVideos);
        var address = "https://vt.tiktok.com/ZSgood11/";
        EditorBrowserTestSupport.tool(page, "틱톡 동영상 넣기").click();
        page.locator(".rich-ask input").fill(address);
        page.locator(".rich-ask-put").click();
        if (!readsVideos) {
            assertThat(page.locator(".rich-ask-problem")).containsText("앱을 새 버전으로");
            return;
        }
        page.waitForFunction("(address) => told.some((message) => message.type === 'readVideo' && message.address === address)", address);
        page.evaluate("() => javaboardApp.insertVideo('7234567890123456789')");
        assertThat(page.locator(".editor-tiktok iframe")).hasCount(1);
        page.evaluate("() => javaboardApp.send()");
        var answer = (java.util.Map<?, ?>) page.evaluate("() => told.find((message) => message.type === 'value')");
        org.assertj.core.api.Assertions.assertThat((String) answer.get("doc")).contains("\"videoId\":\"7234567890123456789\"");
        org.assertj.core.api.Assertions.assertThat((String) answer.get("text")).isEqualTo("[동영상]");
        org.assertj.core.api.Assertions.assertThat((String) answer.get("html")).contains("https://www.tiktok.com/player/v1/7234567890123456789?loop=1");
    }
}
