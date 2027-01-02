package com.javaboard.controller.collection;

import com.jayway.jsonpath.JsonPath;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.member.MemberStatus;
import com.javaboard.service.collection.SiteCollectionSwitch;
import com.javaboard.service.member.MemberPurgeService;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import java.net.http.HttpClient;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The rows of the site's 모음 stay right: a post its author takes down while managers add it is not in it, managers changing it at
 * once lose nothing, and one who is gone leaves what they put in. Usernames start with "sited-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class SiteCollectionDataTest extends SiteCollectionWebTest {

    private static final String SITE_ITEMS =
            "post_collection_items WHERE collection_id IN (SELECT collection_id FROM site_collections)";

    @Autowired
    private MemberPurgeService purge;

    private Board board;
    private HttpClient admin;

    @BeforeAll
    void seed() throws Exception {
        members(Map.of("sited-writer", "사이트자료쓴이", "sited-gone", "사이트파기지기", "sited-dismissed", "사이트해제지기", "sited-moved", "사이트옮긴지기"));
        board = collected(openGroup("sited_group", "사이트 자료 그룹"), "sited_board", "사이트 자료 게시판");
        siteSettings().put(SiteCollectionSwitch.KEY, "true");
        admin = superAdministrator("sited-super");
    }

    private int count(String sql, Object... values) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + sql, Integer.class, values);
    }

    @Test
    void takingDownInParallelWithAddingLeavesThePostNowhere() throws Exception {
        var writer = member("sited-writer");
        long post = write(writer, board, "동시에 내린 글", "본문");
        managers(admin, "sited-moved");
        var manager = member("sited-moved");
        List<Callable<Object>> presses = List.of(() -> pick(admin, board, post), () -> pick(manager, board, post), () -> {
            submitForm(writer, post(board, post), "/my/moum/takedown", Map.of("board", board.getCode(), "id", String.valueOf(post)));
            return null;
        });
        try (var pool = Executors.newFixedThreadPool(presses.size())) {
            for (var done : pool.invokeAll(presses)) {
                done.get();
            }
        }
        // Whoever came first: the post is not there twice, and never while its author has it down.
        int down = count("site_collection_takedowns WHERE article_id = ? AND allowed_at IS NULL", post);
        assertThat(count("post_collection_items WHERE article_id = ?", post)).isEqualTo(down == 0 ? 1 : 0);
    }

    /** Two managers put posts in and move them at the same moment: every post is there once and the order has no two alike. */
    @Test
    void managersChangingItAtOnceLoseNothing() throws Exception {
        var writer = member("sited-writer");
        managers(admin, "sited-moved", "sited-dismissed");
        var one = member("sited-moved");
        var two = member("sited-dismissed");
        var posts = new ArrayList<Long>();
        for (int i = 0; i < 4; i++) {
            posts.add(write(writer, board, "함께 넣는 글 " + i, "본문"));
        }
        List<Callable<Object>> presses = List.of(() -> pick(one, board, posts.get(0)) + pick(one, board, posts.get(1)),
                () -> pick(two, board, posts.get(2)) + pick(two, board, posts.get(3)) + pick(two, board, posts.get(0)));
        try (var pool = Executors.newFixedThreadPool(2)) {
            for (var done : pool.invokeAll(presses)) {
                done.get();
            }
        }
        assertThat(count(SITE_ITEMS)).isEqualTo(4);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(DISTINCT sort_order) FROM " + SITE_ITEMS, Integer.class)).isEqualTo(4);
    }

    @Test
    void aDeletedPostLeavesIt() throws Exception {
        var writer = member("sited-writer");
        long post = write(writer, board, "지울 글", "본문");
        pick(admin, board, post);
        submitForm(writer, post(board, post), post(board, post) + "/delete", Map.of());
        assertThat(count("post_collection_items WHERE article_id = ?", post)).isZero();
        assertThat(page(admin, ADMIN_DESK)).contains("실린 글 0개");
    }

    @Test
    void aManagerWhoIsGoneLeavesWhatTheyPutIn() throws Exception {
        long post = write(member("sited-writer"), board, "떠난 지기가 넣은 글", "본문");
        managers(admin, "sited-gone", "sited-dismissed");
        pick(member("sited-gone"), board, post);
        var gone = Long.valueOf(userId("sited-gone"));
        assertThat(count("post_collection_items WHERE article_id = ? AND added_by = ?", post, gone)).isEqualTo(1);
        transactionTemplate.executeWithoutResult(status -> {
            var user = userRepository.findById(gone).orElseThrow();
            user.setStatus(MemberStatus.WITHDRAWN);
            user.setWithdrawnAt(Instant.now().minusSeconds(60));
        });
        assertThat(page(member("sited-dismissed"), DESK)).as("withdrawn").doesNotContain("사이트파기지기");
        assertThat(purge.purgeWithdrawnBefore(gone, Instant.now())).isTrue();
        assertThat(count("site_collection_managers WHERE user_id = ?", gone)).isZero();
        assertThat(count("post_collection_items WHERE article_id = ? AND added_by IS NULL", post)).isEqualTo(1);

        var adminId = JsonPath.<Number>read(api(admin, "POST", "/api/admin/users/appoint",
                "{\"nickname\":\"사이트해제지기\",\"otpExempt\":false}").body(), "$.id");
        assertThat(api(admin, "DELETE", "/api/admin/users/" + adminId, null).statusCode()).isEqualTo(204);
        assertThat(count("site_collection_managers WHERE user_id = ?", Long.valueOf(userId("sited-dismissed"))))
                .as("no administrator any more, still a member who manages it").isEqualTo(1);
    }
}
