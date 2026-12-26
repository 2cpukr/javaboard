package com.javaboard.controller.admin.dashboard;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.config.StorageTimeZone;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.service.admin.dashboard.SiteActivity;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The dashboard's site summary: members and those that joined in the last day, posts and comments of the last day,
 * members that visited in the last 7 days; counted again only after a few minutes. Usernames start with "sitesum-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class SiteActivityTest extends BoardWebTest {

    private static final String ADMIN = "sitesum-admin";

    @Autowired
    private AdminUserRepository adminUserRepository;

    @Autowired
    private SiteActivity activity;

    @Autowired
    private StorageTimeZone storageTimeZone;

    private Board board;

    @BeforeAll
    void seed() {
        adminUserRepository.save(new AdminUser(
                userRepository.save(new User(ADMIN, passwordEncoder.encode(PASSWORD))), AdminRole.ADMIN));
        board = board(openGroup("sitesum_group", "요약 그룹"), "sitesum_board", "요약 게시판", true);
    }

    private SiteActivity.Summary fresh() {
        activity.forget();
        return activity.now();
    }

    @Test
    void theDashboardSumsUpMembersPostsCommentsAndActiveMembers() throws Exception {
        var before = fresh();
        members(Map.of("sitesum-new", "요약새회원", "sitesum-old", "요약옛회원"));
        jdbcTemplate.update("UPDATE users SET created_at = ? WHERE username = 'sitesum-old'",
                Timestamp.from(Instant.now().minusSeconds(3 * 24 * 3600)));
        var writer = member("sitesum-new");
        long post = write(writer, board, "요약 글", "내용");
        submitForm(writer, "/boards/sitesum_board/" + post, "/boards/sitesum_board/" + post + "/comments",
                Map.of("content", "요약 댓글"));
        var today = LocalDate.now(storageTimeZone.zone());
        for (var visit : Map.of("sitesum-new", today, "sitesum-old", today.minusDays(10)).entrySet()) {
            jdbcTemplate.update("INSERT INTO visit_logs (visit_date, visitor_key, user_id, created_at) "
                    + "SELECT ?, ?, id, ? FROM users WHERE username = ?", Date.valueOf(visit.getValue()),
                    "sitesum-" + visit.getKey(), Timestamp.from(Instant.now()), visit.getKey());
        }

        assertThat(activity.now()).as("counted again only after a few minutes").isEqualTo(before);
        var after = fresh();
        // Other tests count the day's visits.
        jdbcTemplate.update("DELETE FROM visit_logs WHERE visitor_key LIKE 'sitesum-%'");
        assertThat(after.members() - before.members()).isEqualTo(2);
        assertThat(after.newMembers() - before.newMembers()).as("joined in the last day").isEqualTo(1);
        assertThat(after.articles() - before.articles()).isEqualTo(1);
        assertThat(after.comments() - before.comments()).isEqualTo(1);
        assertThat(after.activeMembers() - before.activeMembers()).as("visited in the last 7 days").isEqualTo(1);

        var admin = browser();
        login(admin, ADMIN, PASSWORD);
        assertThat(page(admin, "/admin/dashboard")).contains("id=\"site-summary\"",
                "id=\"summary-articles\" class=\"text-2xl font-bold text-slate-900\">" + String.format("%,d<", after.articles()),
                "id=\"summary-new-members\" class=\"font-semibold text-indigo-600\">+" + String.format("%,d명", after.newMembers()));
    }
}
