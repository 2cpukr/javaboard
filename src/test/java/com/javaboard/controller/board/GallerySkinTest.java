package com.javaboard.controller.board;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardAttachments;
import com.javaboard.domain.board.BoardEditor;
import com.javaboard.domain.board.BoardGroup;
import com.javaboard.domain.board.BoardSettings;
import com.javaboard.domain.board.BoardVoting;
import com.javaboard.domain.board.ContentFormat;
import com.javaboard.domain.board.DeletedCommentDisplay;
import com.javaboard.domain.board.ImagePosition;
import com.javaboard.domain.board.NewMark;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.service.board.home.HomeCache;
import com.javaboard.service.board.home.HomeLayout;
import org.springframework.beans.factory.annotation.Autowired;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import java.util.List;
import java.util.Map;

import static com.javaboard.support.TextOrder.inOrder;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Board skins: a gallery board lists posts as picture cards (the first image attachment, else the first editor image,
 * else a placeholder), notices stay rows above them, visitors who may list but not read get placeholders only, and a
 * board whose stored skin is unknown shows the basic list; the gallery latest-post skin shows a board's newest posts
 * as picture cards on the home page, chosen apart from the list skin. Usernames start with "gal-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class GallerySkinTest extends BoardWebTest {

    /** Rows changed in SQL here bypass the events that clear the home page copy. */
    @Autowired
    private HomeCache homeCache;

    private Board gallery;

    @BeforeAll
    void seed() {
        members(Map.of("gal-writer", "갤러리쓴이"));
        var group = openGroup("gal_group", "갤러리 그룹");
        gallery = boardRepository.save(new Board(group, "gal_board", new BoardSettings("갤러리", null, 10,
                DeletedCommentDisplay.SHOW_TEXT, 0, true, BoardVoting.OFF, false, false,
                new BoardAttachments(true, 2, 100, "", true, ImagePosition.TOP, 800, false),
                new BoardEditor(ContentFormat.RICH, 1), new NewMark(24), "gallery")));
        // Everyone may list the board, only members read it.
        allow("BOARD", gallery.getId(), AclPermission.LIST, AclSubjectType.LEVEL, "1");
        allow("BOARD", gallery.getId(), AclPermission.READ, AclSubjectType.LEVEL, "2");
        allow("BOARD", gallery.getId(), AclPermission.WRITE, AclSubjectType.LEVEL, "2");
    }

    @Test
    void postsAreCardsWithTheirFirstPicture() throws Exception {
        var writer = member("gal-writer");
        var write = "/boards/gal_board/write";
        long withFile = postId(submitMultipart(writer, write, write, fields("첨부 사진 글", "내용", false),
                List.of(new Part("files", "사진.png", "image/png", png(40, 30)))));
        long file = jdbcTemplate.queryForObject("SELECT id FROM article_attachments WHERE article_id = ?", Long.class, withFile);
        long image = editorImage(writer, gallery, png(4, 3));
        long withEditorImage = postId(submitForm(writer, write, write, pictureFields("편집기 사진 글", image)));
        long noPicture = write(writer, gallery, "사진 없는 글", "내용");
        long notice = write(writer, gallery, "갤러리 공지", "내용");
        jdbcTemplate.update("UPDATE articles SET is_notice = TRUE WHERE id = ?", notice);

        var page = page(writer, "/boards/gal_board");
        assertThat(page).contains("gallery-list", "갤러리쓴이")
                .contains("src=\"/boards/gal_board/" + withFile + "/files/" + file + "/image?size=small\"")
                .contains("src=\"/boards/gal_board/images/" + image + "?size=small\"");
        assertThat(page).satisfies(inOrder("notice-row", "notice-mark", "갤러리 공지", "gallery-list",
                "gallery-placeholder", "갤러리 공지", "gallery-placeholder", "사진 없는 글", "gallery-image", "편집기 사진 글", "gallery-image", "첨부 사진 글"));
        assertThat(page).doesNotContain("<span>번호</span>");
        assertThat(page.split("class=\"gallery-card").length - 1).as("the notice too").isEqualTo(4);
        assertThat(page).contains("/boards/gal_board/" + noPicture, "/boards/gal_board/" + withEditorImage);

        // Signed-out visitors may list but not read, so the pictures (which need read permission) are not shown.
        var visitor = page(browser(), "/boards/gal_board");
        assertThat(visitor).contains("gallery-list", "첨부 사진 글").doesNotContain("gallery-image");
        assertThat(visitor.split("gallery-placeholder").length - 1).isEqualTo(4);
    }

    @Test
    void anUnknownStoredSkinShowsTheBasicList() throws Exception {
        var group = openGroup("gal_old_group", "옛 스킨 그룹");
        var old = board(group, "gal_old", "옛 스킨", true);
        jdbcTemplate.update("UPDATE boards SET skin = 'removed' WHERE id = ?", old.getId());
        write(member("gal-writer"), old, "옛 스킨 글", "내용");
        assertThat(page(browser(), "/boards/gal_old")).contains("<span>번호</span>", "옛 스킨 글")
                .doesNotContain("gallery-list");
    }

    @Test
    void theGalleryLatestSkinShowsPicturesOnTheHomePage() throws Exception {
        // First in the menu so its widget is among the home page's first boards.
        var group = groupRepository.save(new BoardGroup("gal_home_group", "갤러리 홈 그룹", -100, true));
        grantDefaults("BOARD_GROUP", group.getId());
        var home = boardRepository.save(new Board(group, "gal_home", new BoardSettings("홈 갤러리", null, 10,
                DeletedCommentDisplay.SHOW_TEXT, 0, true, BoardVoting.OFF, false, false,
                new BoardAttachments(true, 2, 100, "", true, ImagePosition.TOP, 800, false),
                BoardEditor.TEXT, new NewMark(24), "basic", "gallery")));
        allow("BOARD", home.getId(), AclPermission.LIST, AclSubjectType.LEVEL, "1");
        allow("BOARD", home.getId(), AclPermission.READ, AclSubjectType.LEVEL, "2");
        allow("BOARD", home.getId(), AclPermission.WRITE, AclSubjectType.LEVEL, "2");
        var writer = member("gal-writer");
        var write = "/boards/gal_home/write";
        long withFile = postId(submitMultipart(writer, write, write, fields("홈 사진 글", "내용", false),
                List.of(new Part("files", "사진.png", "image/png", png(40, 30)))));
        long file = jdbcTemplate.queryForObject("SELECT id FROM article_attachments WHERE article_id = ?", Long.class, withFile);
        for (int i = 1; i <= 4; i++) {
            write(writer, home, "홈 글 " + i, "내용");
        }

        var widget = homeWidget(page(writer, "/"));
        assertThat(widget).contains("latest-gallery", "홈 글 4", "홈 글 1").doesNotContain("홈 사진 글");
        assertThat(widget.split("class=\"latest-card").length - 1).as("four posts").isEqualTo(4);
        assertThat(widget).as("two pictures a row in a half box").doesNotContain("md:grid-cols-4");
        siteSettings().set(HomeLayout.ROWS, "recent | gal_home\ngal_home 3");
        var placed = page(writer, "/");
        assertThat(placed.substring(0, placed.indexOf("home-wide"))).contains("latest-gallery").doesNotContain("md:grid-cols-4");
        var wide = placed.substring(placed.indexOf("home-wide"), placed.indexOf("</main>"));
        assertThat(wide).as("four in a wide box").contains("latest-gallery", "md:grid-cols-4");
        assertThat(wide.split("class=\"latest-card").length - 1).isEqualTo(3);
        siteSettings().set(HomeLayout.ROWS, "");
        assertThat(page(writer, "/boards/gal_home")).as("the list keeps its own skin").contains("<span>번호</span>");

        jdbcTemplate.update("DELETE FROM articles WHERE board_id = ? AND title LIKE '홈 글 %'", home.getId());
        homeCache.evict(home.getId());
        assertThat(homeWidget(page(writer, "/"))).contains("src=\"/boards/gal_home/" + withFile + "/files/" + file + "/image?size=small\"");
        assertThat(homeWidget(page(browser(), "/"))).as("pictures need read permission").contains("gallery-placeholder", "홈 사진 글")
                .doesNotContain("gallery-image");

        jdbcTemplate.update("UPDATE boards SET latest_skin = 'removed' WHERE id = ?", home.getId());
        homeCache.evict(home.getId());
        assertThat(homeWidget(page(writer, "/"))).as("an unknown latest skin shows the basic one")
                .contains("홈 사진 글").doesNotContain("latest-gallery");
    }

    /** The "홈 갤러리" widget of the home page. */
    private static String homeWidget(String page) {
        var widget = page.substring(page.indexOf(">홈 갤러리</a>", page.indexOf("class=\"board-group")));
        return widget.substring(0, widget.indexOf("</article>"));
    }
}
