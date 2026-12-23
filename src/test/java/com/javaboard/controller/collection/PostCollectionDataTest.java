package com.javaboard.controller.collection;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.domain.member.MemberStatus;
import com.javaboard.service.attachment.AttachmentStore;
import com.javaboard.service.collection.CollectionSwitch;
import com.javaboard.service.collection.visits.CollectionVisitRetention;
import com.javaboard.service.collection.visits.CollectionVisits;
import com.javaboard.service.member.MemberPurgeService;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import java.nio.file.Files;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A collection's rows stay right: a deleted post leaves it, a moved one keeps its place, pressing twice puts in once,
 * and a purged member's collection goes with its files. Usernames start with "pcd-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PostCollectionDataTest extends CollectionWebTest {

    @Autowired
    private MemberPurgeService purge;

    @Autowired
    private AttachmentStore store;

    @Autowired
    private CollectionVisits visits;

    @Autowired
    private CollectionVisitRetention visitRetention;

    private Board first;
    private Board second;

    @BeforeAll
    void seed() {
        members(Map.of("pcd-writer", "모음자료쓴이", "pcd-mover", "모음옮긴이", "pcd-leaver", "모음파기회원", "pcd-twice", "모음두번이", "pcd-visited", "모음방문이"));
        var group = openGroup("pcd_group", "모음 자료 그룹");
        first = collected(group, "pcd_first", "모음 자료 첫 게시판");
        second = collected(group, "pcd_second", "모음 자료 둘째 게시판");
        for (var board : List.of(first, second)) {
            allow("BOARD", board.getId(), AclPermission.MANAGE, AclSubjectType.USER, userId("pcd-mover"));
            for (var permission : new AclPermission[]{AclPermission.LIST, AclPermission.READ}) {
                allow("BOARD", board.getId(), permission, AclSubjectType.LEVEL, "1");
            }
            allow("BOARD", board.getId(), AclPermission.WRITE, AclSubjectType.LEVEL, "2");
        }
        siteSettings().put(CollectionSwitch.KEY, "true");
    }

    private int items(String username) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM post_collection_items i JOIN post_collections c ON c.id = i.collection_id "
                + "JOIN users u ON u.id = c.member_id WHERE u.username = ?", Integer.class, username);
    }

    @Test
    void aDeletedPostLeavesAndAMovedOneStays() throws Exception {
        var writer = member("pcd-writer");
        long deleted = write(writer, first, "모음에서 지울 글", "본문");
        long moved = write(writer, first, "모음에서 옮길 글", "본문");
        put(writer, first, deleted);
        put(writer, first, moved);
        open(writer, true);

        submitForm(writer, post(first, deleted), post(first, deleted) + "/delete", Map.of());
        assertThat(items("pcd-writer")).isEqualTo(1);

        var copy = post(first, moved) + "/copy";
        var manager = member("pcd-mover");
        long there = postId(submitForm(manager, copy, copy, Map.of("target", second.getCode(), "move", "true")));
        assertThat(page(browser(), address("pcd-writer"))).contains("모음에서 옮길 글", "모음 자료 둘째 게시판",
                address("pcd-writer") + "/" + there).doesNotContain("모음에서 지울 글");
        var again = post(second, there) + "/copy";
        submitForm(manager, again, again, Map.of("target", first.getCode(), "move", "false"));
        assertThat(items("pcd-writer")).as("a copy is another post").isEqualTo(1);
    }

    private int visitRows(String where, Object... values) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM post_collection_visit_stats WHERE " + where, Integer.class, values);
    }

    @Test
    void visitNumbersFollowTheirPostAndGoAfterAYear() throws Exception {
        var writer = member("pcd-visited");
        long deleted = write(writer, first, "방문 뒤 지울 글", "본문");
        long moved = write(writer, first, "방문 뒤 옮길 글", "본문");
        put(writer, first, deleted);
        put(writer, first, moved);
        open(writer, true);
        var address = address("pcd-visited");
        page(browser(), address + "/" + deleted);
        page(browser(), address + "/" + moved);
        visits.flush();
        assertThat(visitRows("article_id = ?", deleted)).isEqualTo(1);

        submitForm(writer, post(first, deleted), post(first, deleted) + "/delete", Map.of());
        var copy = post(first, moved) + "/copy";
        long there = postId(submitForm(member("pcd-mover"), copy, copy, Map.of("target", second.getCode(), "move", "true")));
        assertThat(visitRows("article_id IN (?, ?)", deleted, moved)).isZero();
        assertThat(visitRows("article_id = ?", there)).isEqualTo(1);

        var collection = jdbcTemplate.queryForObject("SELECT id FROM post_collections WHERE member_id = ?", Long.class,
                Long.valueOf(userId("pcd-visited")));
        var today = jdbcTemplate.queryForObject("SELECT MAX(stat_date) FROM post_collection_visit_stats", LocalDate.class);
        for (var day : List.of(today.minusYears(1), today.minusYears(1).minusDays(1))) {
            jdbcTemplate.update("INSERT INTO post_collection_visit_stats (collection_id, stat_date, kind, name, article_id, visits) "
                    + "VALUES (?, ?, 'PEOPLE', '', 0, 3)", collection, day);
        }
        visitRetention.run();
        assertThat(visitRows("collection_id = ? AND stat_date = ?", collection, today.minusYears(1))).isEqualTo(1);
        assertThat(visitRows("stat_date < ?", today.minusYears(1))).isZero();
    }

    @Test
    void pressingInParallelPutsThePostInOnce() throws Exception {
        var writer = member("pcd-twice");
        long post = write(writer, first, "두 번 누른 글", "본문");
        var devices = List.of(member("pcd-twice"), member("pcd-twice"), member("pcd-twice"));
        for (var device : devices) {
            page(device, post(first, post));
        }
        var statuses = devices.parallelStream().map(device -> {
            try {
                return submitForm(device, post(first, post), MINE + "/posts",
                        Map.of("board", first.getCode(), "id", String.valueOf(post))).statusCode();
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        }).toList();
        assertThat(statuses).containsOnly(302);
        assertThat(items("pcd-twice")).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM post_collections WHERE member_id = ?", Integer.class,
                Long.valueOf(userId("pcd-twice")))).isEqualTo(1);
    }

    @Test
    void aPurgedMembersCollectionGoesWithItsFiles() throws Exception {
        var leaver = member("pcd-leaver");
        long post = write(leaver, first, "파기될 회원의 글", "본문");
        put(leaver, first, post);
        submitMultipart(leaver, MINE, MINE + "/pictures/logo", Map.of(), List.of(new Part("file", "logo.png", "image/png", png(50, 50))));
        var stored = jdbcTemplate.queryForObject("SELECT stored_name FROM post_collection_images i JOIN post_collections c "
                + "ON c.id = i.collection_id WHERE c.member_id = ?", String.class, Long.valueOf(userId("pcd-leaver")));
        assertThat(Arrays.stream(store.paths(stored, null)).anyMatch(Files::exists)).isTrue();
        var id = Long.valueOf(userId("pcd-leaver"));
        submitForm(leaver, MINE, MINE + "/address", Map.of("address", "pcd-old-home"));
        open(leaver, true);
        page(browser(), address("pcd-leaver"));
        visits.flush();
        page(browser(), address("pcd-leaver") + "/" + post);
        transactionTemplate.executeWithoutResult(status -> {
            var user = userRepository.findById(id).orElseThrow();
            user.setStatus(MemberStatus.WITHDRAWN);
            user.setWithdrawnAt(Instant.now().minusSeconds(60));
        });

        assertThat(visitRows("collection_id = (SELECT id FROM post_collections WHERE member_id = ?)", id)).isPositive();
        // One more visit, not written yet when the collection goes.
        assertThat(purge.purgeWithdrawnBefore(id, Instant.now())).isTrue();
        visits.flush();
        assertThat(visits.queueStatus().pending()).as("a visit to a collection that is gone holds nothing up").isZero();

        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM post_collections WHERE member_id = ?", Integer.class, id)).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM post_collection_items WHERE article_id = ?", Integer.class, post)).isZero();
        assertThat(Arrays.stream(store.paths(stored, null)).anyMatch(Files::exists)).as("the files too").isFalse();
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM post_collection_old_addresses o WHERE o.collection_id NOT IN "
                + "(SELECT c.id FROM post_collections c)", Integer.class)).isZero();
        assertThat(page(browser(), post(first, post))).as("the post stays").contains("파기될 회원의 글");
    }
}
