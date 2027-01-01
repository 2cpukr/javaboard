package com.javaboard.service.answer;

import com.javaboard.service.ai.AiEmbedding;
import com.javaboard.service.common.KeptValue;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * What posts mean, as numbers (table {@code post_vectors}, V198). The table is there only where PostgreSQL has the
 * extension pgvector ({@link #ready}); without it, and on H2 in the tests, every other method must not be called.
 * None are made of secret posts nor of members who keep their writing away from AI, and those of a post that becomes one
 * are forgotten; what may be found is asked of the posts as they are when somebody searches ({@link #nearest}).
 */
@Component
class PostVectors {

    /** A post whose numbers are missing or older than its text. */
    record Waiting(long id, String title, String text, LocalDateTime updatedAt) {
    }

    /** The posts that may be sent out at all. */
    private static final String SENT = """
            a.is_secret = FALSE AND NOT EXISTS (SELECT 1 FROM user_profiles p WHERE p.user_id = a.author_id AND p.mcp_hidden = TRUE)""";

    private final JdbcTemplate jdbc;
    private final KeptValue<Boolean> table = new KeptValue<>(Duration.ofMinutes(1));

    PostVectors(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Whether posts can be found by what they mean here. */
    boolean ready() {
        return table.get(() -> jdbc.queryForObject(
                "SELECT COUNT(*) FROM information_schema.tables WHERE table_name = 'post_vectors' AND table_schema = CURRENT_SCHEMA", Long.class) > 0);
    }

    /** The version of pgvector, for the admin screen; empty when there is none. */
    Optional<String> version() {
        try {
            return ready() ? jdbc.queryForList("SELECT extversion FROM pg_extension WHERE extname = 'vector'", String.class).stream().findFirst()
                    : Optional.empty();
        } catch (DataAccessException e) {
            return Optional.empty();
        }
    }

    /** How many posts of each board have the numbers of this model. */
    Map<Long, Long> made(String model) {
        return counts("SELECT board_id, COUNT(*) FROM post_vectors WHERE model = ? GROUP BY board_id", model);
    }

    /** How many posts of each board are to have them. */
    Map<Long, Long> wanted() {
        return counts("SELECT a.board_id, COUNT(*) FROM articles a WHERE " + SENT + " GROUP BY a.board_id");
    }

    private Map<Long, Long> counts(String sql, Object... values) {
        var counts = new LinkedHashMap<Long, Long>();
        jdbc.query(sql, row -> {
            counts.put(row.getLong(1), row.getLong(2));
        }, values);
        return counts;
    }

    /** Posts of the board to send next, newest first. */
    List<Waiting> waiting(long board, String model, int length, int limit) {
        return jdbc.query("SELECT a.id, a.title, SUBSTRING(a.content, 1, ?) AS opening, a.updated_at FROM articles a "
                        + "LEFT JOIN post_vectors v ON v.article_id = a.id WHERE a.board_id = ? AND " + SENT
                        + " AND (v.article_id IS NULL OR v.model <> ? OR v.post_updated_at <> a.updated_at) ORDER BY a.id DESC LIMIT ?",
                (row, number) -> new Waiting(row.getLong("id"), row.getString("title"), row.getString("opening"),
                        row.getObject("updated_at", LocalDateTime.class)), length, board, model, limit);
    }

    void keep(long board, String model, List<Waiting> posts, List<float[]> numbers) {
        var rows = new ArrayList<Object[]>();
        for (int i = 0; i < posts.size(); i++) {
            var post = posts.get(i);
            rows.add(new Object[]{post.id(), board, model, post.updatedAt(), text(numbers.get(i))});
        }
        jdbc.batchUpdate("INSERT INTO post_vectors (article_id, board_id, model, post_updated_at, meaning) VALUES (?, ?, ?, ?, ?::halfvec) "
                + "ON CONFLICT (article_id) DO UPDATE SET board_id = EXCLUDED.board_id, model = EXCLUDED.model, "
                + "post_updated_at = EXCLUDED.post_updated_at, meaning = EXCLUDED.meaning", rows);
    }

    /** Forgets all of the boards not named. */
    void forgetOthers(Collection<Long> boards) {
        if (boards.isEmpty()) {
            forgetAll();
            return;
        }
        jdbc.update("DELETE FROM post_vectors WHERE board_id NOT IN (" + String.join(", ", Collections.nCopies(boards.size(), "?")) + ")",
                boards.toArray());
    }

    /** Forgets posts that are gone, moved, secret or kept from AI by now. They are not found meanwhile either. */
    void forgetGone() {
        jdbc.update("DELETE FROM post_vectors v WHERE NOT EXISTS (SELECT 1 FROM articles a "
                + "WHERE a.id = v.article_id AND a.board_id = v.board_id AND " + SENT + ")");
    }

    void forgetAll() {
        jdbc.update("DELETE FROM post_vectors");
    }

    /** The posts of the board nearest in meaning, nearest first, with how near: 1 is the same, about 0 nothing in common. */
    Map<Long, Double> nearest(long board, String model, float[] meaning, int limit) {
        var near = new LinkedHashMap<Long, Double>();
        jdbc.query("SELECT v.article_id, 1 - (v.meaning <=> ?::halfvec) AS near FROM post_vectors v JOIN articles a ON a.id = v.article_id "
                + "AND a.board_id = v.board_id WHERE v.board_id = ? AND v.model = ? AND " + SENT
                + " ORDER BY near DESC, v.article_id DESC LIMIT ?", row -> {
            near.put(row.getLong(1), row.getDouble(2));
        }, text(meaning), board, model, limit);
        return near;
    }

    private static String text(float[] numbers) {
        var text = new StringBuilder(AiEmbedding.DIMENSIONS * 12).append('[');
        for (var number : numbers) {
            text.append(text.length() == 1 ? "" : ",").append(number);
        }
        return text.append(']').toString();
    }
}
