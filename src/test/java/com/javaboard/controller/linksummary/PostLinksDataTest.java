package com.javaboard.controller.linksummary;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.service.linksummary.EarlierPostLinks;
import com.javaboard.service.linksummary.LinkSummarySettings;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** The rows that tie links to posts (post_links) follow the posts: edited, copied, moved and deleted. */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PostLinksDataTest extends LinkPostsWebTest {

    @Autowired
    private EarlierPostLinks earlierPosts;

    private Board open;
    private Board target;

    @BeforeAll
    void seed() {
        members(Map.of("postlink-writer", "잇기올림", "postlink-manager", "잇기지기"));
        var group = openGroup("postlink_group", "잇기 그룹");
        open = board(group, "postlink_open", "잇기 공개", true);
        target = board(group, "postlink_target", "잇기 옮길 곳", true);
        for (var board : List.of(open, target)) {
            grantDefaults("BOARD", board.getId());
            allow("BOARD", board.getId(), AclPermission.MANAGE, AclSubjectType.USER, userId("postlink-manager"));
        }
    }

    @AfterAll
    void leaveItOff() {
        jdbcTemplate.update("DELETE FROM post_links");
        siteSettings().put(LinkSummarySettings.ENABLED_KEY, false);
    }

    private static String link(String page) {
        return "https://news.postlink.example.com/" + page;
    }

    private static long id(String post) {
        return Long.parseLong(post.substring(post.lastIndexOf('/') + 1));
    }

    private List<String> links(long article) {
        return jdbcTemplate.queryForList("SELECT address FROM post_links WHERE article_id = ? ORDER BY address", String.class, article);
    }

    @Test
    void anEditKeepsWhatStaysAndWhenItWasPosted() throws Exception {
        var writer = member("postlink-writer");
        var post = post(writer, open, "고칠 글", link("a") + "\n" + link("b"));
        assertThat(links(id(post))).containsExactly(link("a"), link("b"));
        var before = jdbcTemplate.queryForMap("SELECT id, listed_at FROM post_links WHERE article_id = ? AND address = ?", id(post), link("b"));
        submitForm(writer, post + "/edit", post + "/edit", fields("고친 글", link("b") + "\n" + link("c") + "\n" + link("b"), false));
        assertThat(links(id(post))).containsExactly(link("b"), link("c"));
        assertThat(jdbcTemplate.queryForMap("SELECT id, listed_at FROM post_links WHERE article_id = ? AND address = ?", id(post), link("b"))).isEqualTo(before);
        summarised();
    }

    @Test
    void aCopyAndAMovedPostHaveThemOnTheirBoard() throws Exception {
        var manager = member("postlink-manager");
        var writer = member("postlink-writer");
        var post = post(writer, open, "옮길 글", link("moved") + "\n" + link("off"));
        submitForm(writer, post, post + "/link-summary/remove", Map.of("address", link("off")));
        long copy = postId(submitForm(manager, post + "/copy", post + "/copy", Map.of("target", target.getCode())));
        assertThat(links(id(post))).containsExactly(link("moved"));
        assertThat(links(copy)).as("without the one the author took off").containsExactly(link("moved"));
        assertThat(jdbcTemplate.queryForObject("SELECT board_id FROM post_links WHERE article_id = ?", Long.class, copy)).isEqualTo(target.getId());
        long moved = postId(submitForm(manager, post + "/copy", post + "/copy", Map.of("target", target.getCode(), "move", "true")));
        assertThat(links(moved)).containsExactly(link("moved"));
        assertThat(moved == id(post) ? List.of() : links(id(post))).isEmpty();
        assertThat(jdbcTemplate.queryForObject("SELECT board_id FROM post_links WHERE article_id = ?", Long.class, moved)).isEqualTo(target.getId());
    }

    /** As after the update that brought the table: posts of the last 30 days get theirs, without what the author took off and secret ones. */
    @Test
    void earlierPostsGetTheirsWhenTheSiteStarts() throws Exception {
        var writer = member("postlink-writer");
        var earlier = post(writer, open, "전에 쓴 글", link("earlier") + "\n" + link("taken"));
        submitForm(writer, earlier, earlier + "/link-summary/remove", Map.of("address", link("taken")));
        var old = post(writer, open, "오래된 글", link("old"));
        var secret = post(writer, open, "숨긴 글", link("secret"));
        jdbcTemplate.update("DELETE FROM post_links");
        jdbcTemplate.update("UPDATE articles SET created_at = DATEADD('DAY', -31, created_at) WHERE id = ?", id(old));
        jdbcTemplate.update("UPDATE articles SET is_secret = TRUE WHERE id = ?", id(secret));
        for (int start = 0; start < 2; start++) {
            earlierPosts.readAll();
            assertThat(links(id(earlier))).containsExactly(link("earlier"));
            assertThat(links(id(old))).isEmpty();
            assertThat(links(id(secret))).isEmpty();
        }
    }

    /** Turned off, no new ones come, but a deleted post still takes its own away. */
    @Test
    void deletingLeavesNothing() throws Exception {
        var writer = member("postlink-writer");
        var post = post(writer, open, "지울 글", link("gone"));
        siteSettings().put(LinkSummarySettings.ENABLED_KEY, false);
        assertThat(links(id("/" + write(writer, open, "꺼진 뒤", link("later"))))).isEmpty();
        submitForm(writer, post, post + "/delete", Map.of());
        assertThat(links(id(post))).isEmpty();
    }
}
