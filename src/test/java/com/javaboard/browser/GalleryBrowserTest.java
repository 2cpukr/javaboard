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
import com.javaboard.domain.member.User;
import com.javaboard.domain.member.UserProfile;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclPolicy;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.repository.board.BoardGroupRepository;
import com.javaboard.repository.board.BoardRepository;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.support.BrowserTest;
import com.javaboard.support.BrowserTestSupport;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Locator;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeAll;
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

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

/**
 * The gallery skin in headless Chromium on a phone and a desktop: a member posts a picture and a post without one,
 * the list shows them as cards (the picture loaded, a placeholder for the other) in 2 or 4 columns, and nothing scrolls
 * sideways. Screenshots go to build/browser-screenshots.
 */
@BrowserTest
class GalleryBrowserTest extends BrowserTestSupport {

    private static final String PASSWORD = "Br0wser!gallery";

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
            for (var screen : new String[]{"mobile", "desktop"}) {
                var user = userRepository.save(new User("browser-gallery-" + screen, passwordEncoder.encode(PASSWORD)));
                entityManager.persist(new UserProfile(user, "갤러리" + screen));
            }
        });
        // First in the menu so the home page widgets (first boards only) include these boards.
        var group = groupRepository.save(new BoardGroup("brg_group", "갤러리 그룹", -100, true));
        for (var code : new String[]{"brg_mobile", "brg_desktop"}) {
            boardRepository.save(new Board(group, code, new BoardSettings("갤러리 " + code.substring(4), null, 15,
                    DeletedCommentDisplay.SHOW_TEXT, 0, true, BoardVoting.OFF, false, false,
                    new BoardAttachments(true, 2, 100, "", true, ImagePosition.TOP, 800, false), BoardEditor.TEXT,
                    NewMark.DEFAULT, "gallery", "gallery")));
        }
        for (var permission : new AclPermission[]{AclPermission.LIST, AclPermission.READ}) {
            aclPolicyRepository.save(AclPolicy.allow("BOARD_GROUP", String.valueOf(group.getId()), permission,
                    AclSubjectType.LEVEL, "1"));
        }
        aclPolicyRepository.save(AclPolicy.allow("BOARD_GROUP", String.valueOf(group.getId()), AclPermission.WRITE,
                AclSubjectType.LEVEL, "2"));
    }

    private static Path picture() throws Exception {
        var image = new BufferedImage(120, 90, BufferedImage.TYPE_INT_RGB);
        var graphics = image.createGraphics();
        graphics.setColor(Color.CYAN);
        graphics.fillRect(0, 0, 120, 90);
        graphics.dispose();
        var file = Files.createTempFile("gallery-picture", ".png");
        ImageIO.write(image, "png", file.toFile());
        return file;
    }

    @ParameterizedTest
    @ValueSource(strings = {"mobile", "desktop"})
    void postsShowAsPictureCards(String screen) throws Exception {
        openPage(screen.equals("mobile")
                ? new Browser.NewContextOptions().setViewportSize(360, 740).setIsMobile(true).setHasTouch(true)
                : new Browser.NewContextOptions().setViewportSize(1280, 800));
        page.navigate("/login");
        page.locator("#username").fill("browser-gallery-" + screen);
        page.locator("#password").fill(PASSWORD);
        page.locator("#content button[type=submit]").click();
        page.waitForURL(url -> url.endsWith(":" + port + "/"));

        var board = "/boards/brg_" + screen;
        page.navigate(board + "/write");
        page.locator("#title").fill("글자만 있는 글");
        page.locator("#article-body").fill("내용");
        page.locator("main form[method=post] button[type=submit]").last().click();
        page.waitForURL("**" + board + "/*");
        page.navigate(board + "/write");
        page.locator("#title").fill("사진 글");
        page.locator("#article-body").fill("내용");
        page.locator("#article-files").setInputFiles(picture());
        page.locator("main form[method=post] button[type=submit]").last().click();
        // The write page's own address fits "board/*" too, and a post with a file is sent by script (upload-progress.js).
        page.waitForURL(url -> url.matches(".*" + board + "/\\d+.*"));

        page.navigate(board);
        var cards = page.locator(".gallery-card");
        assertThat(cards).hasCount(2);
        assertThat(cards.nth(0)).containsText("사진 글");
        assertThat(cards.nth(1).locator(".gallery-placeholder")).isVisible();
        page.waitForFunction("() => document.querySelector('.gallery-image').naturalWidth > 0");
        var first = cards.nth(0).boundingBox();
        var second = cards.nth(1).boundingBox();
        org.assertj.core.api.Assertions.assertThat(second.y).as("cards share a row").isEqualTo(first.y);
        org.assertj.core.api.Assertions.assertThat(first.width).as("2 columns on phones, 4 on PCs")
                .isLessThan(screen.equals("mobile") ? 180 : 320);
        screenshot(screen + "-gallery-list");
        expectNoSidewaysScroll(screen + "-gallery-list");

        // The gallery latest-post skin on the home page.
        page.navigate("/");
        var widget = page.locator("article.board-widget").filter(new Locator.FilterOptions().setHasText("갤러리 " + screen));
        assertThat(widget.locator(".latest-card")).hasCount(2);
        assertThat(widget.locator(".latest-card").nth(1).locator(".gallery-placeholder")).isVisible();
        page.waitForFunction("() => document.querySelector('.latest-gallery .gallery-image').naturalWidth > 0");
        screenshot(screen + "-gallery-latest");
        expectNoSidewaysScroll(screen + "-gallery-latest");
    }
}
