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
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The rows of site collections stay right: a post its author takes down while a manager adds it is in none, a deleted
 * collection keeps the author's wish, and a manager who is gone leaves the collection. Usernames start with "sited-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class SiteCollectionDataTest extends SiteCollectionWebTest {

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
        long first = make(admin, "동시 하나", null);
        long second = make(admin, "동시 둘", null);
        pick(admin, first, board, post);
        var other = administrator("sited-super");
        List<Callable<Object>> presses = List.of(() -> pick(other, second, board, post), () -> {
            takeDown(writer, board, post);
            return null;
        });
        try (var pool = Executors.newFixedThreadPool(2)) {
            for (var done : pool.invokeAll(presses)) {
                done.get();
            }
        }
        assertThat(count("post_collection_items WHERE article_id = ?", post)).isZero();
        assertThat(count("site_collection_takedowns WHERE article_id = ? AND allowed_at IS NULL", post)).isPositive();
    }

    @Test
    void aDeletedCollectionTakesItsRowsAndKeepsTheWish() throws Exception {
        var writer = member("sited-writer");
        long down = write(writer, board, "내린 뒤 모음이 없어진 글", "본문");
        long stays = write(writer, board, "모음이 없어진 글", "본문");
        long id = make(admin, "없앨 모음", null);
        var collection = jdbcTemplate.queryForObject("SELECT collection_id FROM site_collections WHERE id = ?", Long.class, id);
        pick(admin, id, board, down);
        pick(admin, id, board, stays);
        takeDown(writer, board, down);
        assertThat(api(admin, "DELETE", API + "/" + id, null).statusCode()).isEqualTo(204);
        assertThat(count("post_collections WHERE id = ?", collection)).isZero();
        assertThat(count("post_collection_items WHERE collection_id = ?", collection)).isZero();
        assertThat(page(writer, post(board, stays))).contains("모음이 없어진 글");
        long next = make(admin, "다음 모음", null);
        assertThat(pick(admin, next, board, down)).as("the wish stays").contains("글쓴이가 내린 글입니다");

        pick(admin, next, board, stays);
        submitForm(writer, post(board, stays), post(board, stays) + "/delete", Map.of());
        assertThat(count("post_collection_items WHERE article_id = ?", stays)).isZero();
        assertThat(page(admin, desk(admin, next))).contains("실린 글 0개");
    }

    @Test
    void aManagerWhoIsGoneLeavesTheCollection() throws Exception {
        long purged = make(admin, "파기 모음", "sited-gone");
        long dismissed = make(admin, "해제 모음", "sited-dismissed");
        var gone = Long.valueOf(userId("sited-gone"));
        transactionTemplate.executeWithoutResult(status -> {
            var user = userRepository.findById(gone).orElseThrow();
            user.setStatus(MemberStatus.WITHDRAWN);
            user.setWithdrawnAt(Instant.now().minusSeconds(60));
        });
        assertThat(page(admin, "/admin/site-collections")).contains("파기 모음");
        assertThat(purge.purgeWithdrawnBefore(gone, Instant.now())).isTrue();
        assertThat(count("site_collections WHERE id = ? AND manager_id IS NULL", purged)).isEqualTo(1);

        var adminId = JsonPath.<Number>read(api(admin, "POST", "/api/admin/users/appoint",
                "{\"nickname\":\"사이트해제지기\",\"otpExempt\":false}").body(), "$.id");
        assertThat(api(admin, "DELETE", "/api/admin/users/" + adminId, null).statusCode()).isEqualTo(204);
        assertThat(count("site_collections WHERE id = ? AND manager_id IS NOT NULL", dismissed))
                .as("no administrator any more, still a member who manages it").isEqualTo(1);

        long to = make(admin, "옮길 모음", "sited-moved");
        assertThat(api(admin, "DELETE", API + "/" + to, null).statusCode()).isEqualTo(204);
        long again = make(admin, "다시 준 모음", "sited-moved");
        var moved = member("sited-moved");
        assertThat(location(get(moved, "/my/site-collections"))).isEqualTo(desk(moved, again));
    }
}
