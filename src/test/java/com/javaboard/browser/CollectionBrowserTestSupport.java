package com.javaboard.browser;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardAttachments;
import com.javaboard.domain.board.BoardEditor;
import com.javaboard.domain.board.BoardGroup;
import com.javaboard.domain.board.BoardSettings;
import com.javaboard.domain.board.BoardVoting;
import com.javaboard.domain.board.DeletedCommentDisplay;
import com.javaboard.domain.board.ImagePosition;
import com.javaboard.domain.board.NewMark;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclPolicy;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.repository.board.BoardGroupRepository;
import com.javaboard.repository.board.BoardRepository;
import com.javaboard.support.BrowserTestSupport;
import com.microsoft.playwright.Locator;
import org.assertj.core.api.Assertions;
import org.springframework.beans.factory.annotation.Autowired;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import javax.imageio.ImageIO;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

/** What the browser tests of 모음 share: two boards whose posts may be collected, and writing one with a picture. */
abstract class CollectionBrowserTestSupport extends BrowserTestSupport {

    private static final String BODY = "창고에 두었던 24U 랙을 거실 옆 작은 방으로 옮겼습니다. 소음과 열이 걱정이라 팬 속도와 배선부터 다시 잡았고, 그 과정을 사진과 함께 남깁니다.";

    @Autowired
    private BoardGroupRepository groupRepository;

    @Autowired
    private BoardRepository boardRepository;

    /** The boards {@code <prefix>_open} (everyone reads) and {@code <prefix>_members} (members read). */
    void boards(String prefix, String groupName) {
        var group = groupRepository.save(new BoardGroup(prefix + "_group", groupName, -100, true));
        for (var code : new String[]{prefix + "_open", prefix + "_members"}) {
            var open = code.endsWith("open");
            var board = boardRepository.save(new Board(group, code, new BoardSettings(open ? "구축기" : "회원 갤러리", null, 15,
                    DeletedCommentDisplay.SHOW_TEXT, 0, true, BoardVoting.OFF, false, false,
                    new BoardAttachments(true, 2, 1000, "", true, ImagePosition.TOP, 800, false), BoardEditor.TEXT,
                    NewMark.DEFAULT, "basic", "basic")));
            for (var permission : new AclPermission[]{AclPermission.LIST, AclPermission.READ}) {
                allow(board, permission, open ? "1" : "2");
            }
            for (var permission : new AclPermission[]{AclPermission.WRITE, AclPermission.COMMENT}) {
                allow(board, permission, "2");
            }
            jdbcTemplate.update("UPDATE boards SET use_collection = true WHERE id = ?", board.getId());
        }
    }

    private void allow(Board board, AclPermission permission, String level) {
        aclPolicyRepository.save(AclPolicy.allow("BOARD", String.valueOf(board.getId()), permission, AclSubjectType.LEVEL, level));
    }

    static Path picture(int width, int height, Color back, Color front) throws Exception {
        var image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        var graphics = image.createGraphics();
        graphics.setColor(back);
        graphics.fillRect(0, 0, width, height);
        graphics.setColor(front);
        graphics.fillOval(width / 4, height / 4, width / 2, height / 2);
        graphics.dispose();
        var file = Files.createTempFile("collection-picture", ".png");
        ImageIO.write(image, "png", file.toFile());
        return file;
    }

    /** Writes a post, with a picture unless {@code null}, and stays on it. */
    void write(String board, String title, Path picture) {
        page.navigate("/boards/" + board + "/write");
        page.locator("#article-title-input, input[name=title]").first().fill(title);
        page.locator("textarea[name=content]").fill(BODY);
        if (picture != null) {
            page.locator("#content input[type=file]").first().setInputFiles(picture);
        }
        page.locator("#content form[enctype] button[type=submit]").last().click();
        assertThat(page.locator("#article-title")).containsText(title);
    }

    /** Picks a style or a theme in 꾸미기: the choice is drawn, its radio button only for the keyboard and screen readers. */
    void pick(String name, String value) {
        page.locator("label:has(input[name=" + name + "][value='" + value + "'])").click();
    }

    /** The footer's editor, folded until it is asked for. */
    Locator openFooter() {
        page.locator("#footer > summary").click();
        var editor = page.locator("#footer .rich-input");
        assertThat(editor).isVisible();
        return editor;
    }

    /** The collection's name and its posts' titles are as large as the text under them. */
    void expectOneTextSize(String where) {
        Assertions.assertThat((List<?>) page.evaluate("""
                () => [...document.querySelectorAll(".pc-head h1, .sc-head h1, .pc-title, .pc-opening")]
                        .map(text => getComputedStyle(text).fontSize).filter(size => size !== "14px")""")).as(where).isEmpty();
        assertThat(page.locator(".pc-title").first()).isVisible();
    }
}
