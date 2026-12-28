package com.javaboard.browser;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardAttachments;
import com.javaboard.domain.board.BoardEditor;
import com.javaboard.domain.board.BoardGroup;
import com.javaboard.domain.board.BoardSettings;
import com.javaboard.domain.board.BoardVoting;
import com.javaboard.domain.board.ContentFormat;
import com.javaboard.domain.board.DeletedCommentDisplay;
import com.javaboard.domain.board.ImagePosition;
import com.javaboard.domain.board.PostNoticePosition;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclPolicy;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.repository.board.BoardGroupRepository;
import com.javaboard.repository.board.BoardRepository;
import com.javaboard.support.BrowserTestSupport;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.TimeoutError;
import org.springframework.beans.factory.annotation.Autowired;

import java.awt.Color;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * What the browser tests of writing in the web editor share: a board for members, its form open on a phone or a desktop,
 * and what stands in the text, line by line.
 */
abstract class EditorBrowserTestSupport extends BrowserTestSupport {

    static final String PASSWORD = "Br0wser!writing";

    @Autowired
    private BoardGroupRepository groupRepository;

    @Autowired
    private BoardRepository boardRepository;

    /**
     * @param imageKb how large a picture of the web editor may be; {@code null} for a board with a text box
     * @param originalView whether a post's pictures open their originals; they are shown in small there
     */
    void board(String code, Integer imageKb, boolean originalView) {
        board(code, imageKb, new BoardAttachments(false, 1, 1000, "", false, ImagePosition.TOP, originalView ? 100 : 800, originalView),
                null);
    }

    /** @param notice what the board says beside its posts and over the form they are written in, or {@code null} */
    void board(String code, Integer imageKb, BoardAttachments attachments, String notice) {
        var group = groupRepository.save(new BoardGroup(code + "_group", code, 0, true));
        var made = new Board(group, code, new BoardSettings("글쓰기 " + code, null, 15, DeletedCommentDisplay.SHOW_TEXT, 0, true,
                BoardVoting.OFF, false, false, attachments,
                imageKb == null ? BoardEditor.TEXT : new BoardEditor(ContentFormat.RICH, imageKb)));
        if (notice != null) {
            made.useWriteTexts(null, false, notice, PostNoticePosition.TOP);
        }
        var board = boardRepository.save(made);
        for (var permission : List.of(AclPermission.LIST, AclPermission.READ, AclPermission.DOWNLOAD, AclPermission.WRITE)) {
            aclPolicyRepository.save(AclPolicy.allow("BOARD", String.valueOf(board.getId()), permission, AclSubjectType.LEVEL, "2"));
        }
    }

    /** A page on a phone ("mobile") or a desktop, the member signed in. */
    void open(String screen, String username) {
        openPage(screen.equals("mobile")
                ? new Browser.NewContextOptions().setViewportSize(360, 740).setIsMobile(true).setHasTouch(true)
                : new Browser.NewContextOptions().setViewportSize(1280, 800));
        signInAs(username, PASSWORD);
    }

    /** Opens the board's form and puts the title in; the cursor stands in the empty text. */
    void startPost(String board, String title) {
        page.navigate("/boards/" + board + "/write");
        page.locator("#title").fill(title);
        text().click();
    }

    Locator text() {
        return page.locator(".rich-editor.rich-ready .ProseMirror");
    }

    /** A tool of the toolbar by its name; on a phone the ones behind "더보기" come out first. */
    static Locator tool(Page page, String name) {
        var tool = page.locator(".rich-tools [aria-label='" + name + "']");
        if (Boolean.TRUE.equals(tool.evaluate("(tool) => Boolean(tool.closest('.rich-more[hidden]'))"))) {
            page.locator(".rich-tools button[aria-label='더보기']").click();
        }
        return tool;
    }

    Locator photo(int number) {
        return text().locator("img.rich-image").nth(number);
    }

    Locator notice() {
        return page.locator(".rich-notice");
    }

    Locator submit() {
        return page.locator("main form[method=post] button[type=submit]").last();
    }

    /** Sends the form and waits for the post; its text. */
    Locator sent(String board) {
        submit().click();
        return post(board);
    }

    /** The text of the post that opens. */
    Locator post(String board) {
        page.waitForURL(Pattern.compile("/boards/" + board + "/\\d+$"));
        return page.locator(".rich-content").first();
    }

    /** Pictures of these widths; the widths tell them apart ({@link #expectLines}). */
    static Path[] pictures(int... widths) throws Exception {
        var files = new Path[widths.length];
        for (int i = 0; i < widths.length; i++) {
            files[i] = CollectionBrowserTestSupport.picture(widths[i], 20, Color.ORANGE, Color.WHITE);
        }
        return files;
    }

    void choose(Path... files) {
        page.locator(".rich-editor input[type=file]").setInputFiles(files);
    }

    /** Waits until the text, or the post's, holds these lines: its words, "" for a blank line, "사진 40" for one 40 pixels wide. */
    void expectLines(Locator text, String... lines) {
        try {
            page.waitForCondition(() -> lines(text).equals(Arrays.asList(lines)), new Page.WaitForConditionOptions().setTimeout(5000));
        } catch (TimeoutError e) {
            assertThat(lines(text)).containsExactly(lines);
        }
    }

    @SuppressWarnings("unchecked")
    private static List<String> lines(Locator text) {
        return (List<String>) text.evaluate("""
                text => [...text.children].filter(line => !line.matches('.rich-arriving, .rich-above')).map(line => {
                    const photo = line.matches('img') ? line : line.querySelector('img:not([class^=ProseMirror])');
                    return photo ? '사진 ' + photo.naturalWidth : line.innerText.trim();
                })""");
    }
}
