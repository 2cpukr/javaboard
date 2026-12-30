package com.javaboard.db.migration;

import com.javaboard.config.StorageTimeZone;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

import static org.assertj.core.api.Assertions.assertThat;

/** V191 takes the comment bot's comments out of the counts kept on posts, and leaves the other posts' counts alone. */
class V191SiteCommentsNotCountedTest {

    private final SingleConnectionDataSource dataSource = new SingleConnectionDataSource(
            "jdbc:h2:mem:v191;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE", "sa", "", true);
    private final JdbcTemplate jdbc = new JdbcTemplate(dataSource);

    @Test
    void postsWithABotCommentAreCountedAgain() {
        var flyway = Flyway.configure().dataSource(dataSource).locations("classpath:db/migration")
                .javaMigrations(new V5__Seed_admin_menu_permissions(new StorageTimeZone("Asia/Seoul")));
        flyway.target("189").load().migrate();
        jdbc.execute("SET REFERENTIAL_INTEGRITY FALSE");
        post(1, 1);
        comment(1, "comment-bot", false);
        post(2, 2);
        comment(2, "comment-bot", false);
        comment(2, null, false);
        comment(2, null, true);
        post(3, 7);
        comment(3, null, false);

        flyway.target("191").load().migrate();

        assertThat(jdbc.queryForList("SELECT comment_count FROM articles ORDER BY id", Integer.class))
                .containsExactly(0, 1, 7);
    }

    private void post(long id, int count) {
        jdbc.update("INSERT INTO articles (id, board_id, title, content, thread_no, comment_count, created_at, updated_at) "
                + "VALUES (?, 1, '글', '본문', ?, ?, TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00')", id, id, count);
    }

    private void comment(long post, String siteWriter, boolean deleted) {
        jdbc.update("INSERT INTO article_comments (board_id, article_id, content, site_writer, is_deleted, created_at, updated_at) "
                + "VALUES (1, ?, '댓글', ?, ?, TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00')", post, siteWriter, deleted);
    }
}
