package com.javaboard.controller.board;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardGroup;
import com.javaboard.service.board.ArticleSavedEvent;
import com.javaboard.service.qna.QnaBoardSkin;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.event.EventListener;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * An edit of a post that crosses another change to it: the edit locks the post first, so a vote or view counted, or an
 * answer chosen, while the edit is being saved is kept instead of being written over with the edit's older copy. The
 * edit is held in the middle (after it read the post, before it is saved) by a listener of its {@link ArticleSavedEvent}.
 * Usernames start with "ce-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ConcurrentEditTest extends BoardWebTest {

    private static final Pattern COMMENT_ID = Pattern.compile("#comment-(\\d+)$");

    static volatile CountDownLatch held;
    static volatile CountDownLatch released;

    /** Holds an edit (not a new post) until the test releases it. */
    @TestConfiguration
    static class HoldEdits {
        @Bean
        EditHolder editHolder() {
            return new EditHolder();
        }
    }

    static class EditHolder {
        @EventListener
        @Order(Ordered.HIGHEST_PRECEDENCE)
        public void onSaved(ArticleSavedEvent event) throws InterruptedException {
            var hold = held;
            var release = released;
            if (hold != null && release != null && !event.created()) {
                hold.countDown();
                release.await(10, TimeUnit.SECONDS);
            }
        }
    }

    @Autowired
    private TransactionTemplate transactions;

    private Board plain;

    @BeforeAll
    void seed() {
        members(Map.of("ce-asker", "수정경합질문자", "ce-helper", "수정경합답변자"));
        BoardGroup group = openGroup("ce_group", "수정 경합");
        plain = board(group, "ce_plain", "수정 경합 일반", true);
        Board qna = board(group, "ce_qna", "수정 경합 질문", true);
        jdbcTemplate.update("UPDATE boards SET skin = ? WHERE id = ?", QnaBoardSkin.ID, qna.getId());
        grantDefaults("BOARD", plain.getId());
        grantDefaults("BOARD", qna.getId());
        points(true);
    }

    @AfterEach
    void releaseEdits() {
        if (released != null) {
            released.countDown();
        }
        held = null;
        released = null;
    }

    @AfterAll
    void pointsOff() {
        points(false);
    }

    @Test
    void votesAndViewsCountedDuringAnEditAreKept() throws Exception {
        var author = member("ce-asker");
        long id = write(author, plain, "세는 글", "내용");
        var edit = "/boards/ce_plain/" + id + "/edit";

        var editing = holdEdit(() -> submitForm(author, edit, edit, fields("세는 글 고침", "내용", false)).statusCode());
        // What a vote and the view counter do: an increment of their own, which waits for the edit's lock.
        var counting = CompletableFuture.runAsync(() -> jdbcTemplate.update(
                "UPDATE articles SET recommend_count = recommend_count + 3, view_count = view_count + 7 WHERE id = ?", id));
        Thread.sleep(200);
        released.countDown();

        assertThat(editing.get(10, TimeUnit.SECONDS)).isEqualTo(302);
        counting.get(10, TimeUnit.SECONDS);
        assertThat(jdbcTemplate.queryForMap("SELECT title, recommend_count, view_count FROM articles WHERE id = ?", id))
                .containsEntry("TITLE", "세는 글 고침").containsEntry("RECOMMEND_COUNT", 3).containsEntry("VIEW_COUNT", 7);
    }

    @Test
    void anAnswerChosenDuringAnEditStaysChosen() throws Exception {
        jdbcTemplate.update("UPDATE users SET points = 1000 WHERE username IN ('ce-asker', 'ce-helper')");
        var asker = member("ce-asker");
        var helper = member("ce-helper");
        var write = "/boards/ce_qna/write";
        long id = postId(submitForm(asker, write, write, question("고치는 질문")));
        var post = "/boards/ce_qna/" + id;
        var matcher = COMMENT_ID.matcher(location(submitForm(helper, post, post + "/comments", Map.of("content", "답"))));
        assertThat(matcher.find()).isTrue();
        long comment = Long.parseLong(matcher.group(1));
        var edit = post + "/edit";

        var editing = holdEdit(() -> submitForm(asker, edit, edit, question("고친 질문")).statusCode());
        var choosing = CompletableFuture.supplyAsync(() -> {
            try {
                return submitForm(asker, post, post + "/answer", Map.of("commentId", String.valueOf(comment))).statusCode();
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        });
        Thread.sleep(200);
        released.countDown();

        assertThat(editing.get(10, TimeUnit.SECONDS)).isEqualTo(302);
        assertThat(choosing.get(10, TimeUnit.SECONDS)).isEqualTo(302);
        assertThat(jdbcTemplate.queryForObject("SELECT extra_num_2 FROM articles WHERE id = ?", Long.class, id))
                .as("the chosen answer").isEqualTo(comment);
        assertThat(jdbcTemplate.queryForObject("SELECT title FROM articles WHERE id = ?", String.class, id)).isEqualTo("고친 질문");
    }

    @Test
    void aCommentMadeSecretDuringAnEditStaysSecret() throws Exception {
        long id = commentEditedDuring("UPDATE article_comments SET is_secret = TRUE WHERE id = ?", 302);
        assertThat(jdbcTemplate.queryForMap("SELECT content, is_secret FROM article_comments WHERE id = ?", id))
                .containsEntry("CONTENT", "고친 댓글").containsEntry("IS_SECRET", true);
    }

    @Test
    void aCommentDeletedDuringAnEditStaysDeleted() throws Exception {
        long id = commentEditedDuring("UPDATE article_comments SET is_deleted = TRUE, content = '' WHERE id = ?", 404);
        assertThat(jdbcTemplate.queryForMap("SELECT content, is_deleted FROM article_comments WHERE id = ?", id))
                .containsEntry("CONTENT", "").containsEntry("IS_DELETED", true);
    }

    /** Edits a new comment while {@code change} of it is done but not committed yet; returns the comment's id. */
    private long commentEditedDuring(String change, int answer) throws Exception {
        var author = member("ce-asker");
        var post = "/boards/ce_plain/" + write(author, plain, "댓글 경합", "내용");
        var matcher = COMMENT_ID.matcher(location(submitForm(author, post, post + "/comments", Map.of("content", "댓글"))));
        assertThat(matcher.find()).isTrue();
        long id = Long.parseLong(matcher.group(1));
        var editing = new AtomicReference<CompletableFuture<Integer>>();
        transactions.executeWithoutResult(status -> {
            jdbcTemplate.update(change, id);
            editing.set(CompletableFuture.supplyAsync(() -> {
                try {
                    return submitForm(author, post, post + "/comments/" + id + "/edit", Map.of("content", "고친 댓글")).statusCode();
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            }));
            try {
                // Long enough for the edit to have read the comment, had it not waited for the lock.
                Thread.sleep(700);
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
            assertThat(editing.get()).as("the edit waits").isNotDone();
        });
        assertThat(editing.get().get(10, TimeUnit.SECONDS)).isEqualTo(answer);
        return id;
    }

    /** Starts {@code edit} in the background and returns once it is held. */
    private CompletableFuture<Integer> holdEdit(java.util.concurrent.Callable<Integer> edit) throws InterruptedException {
        held = new CountDownLatch(1);
        released = new CountDownLatch(1);
        var editing = CompletableFuture.supplyAsync(() -> {
            try {
                return edit.call();
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        });
        assertThat(held.await(10, TimeUnit.SECONDS)).as("the edit reached its save").isTrue();
        return editing;
    }

    private static Map<String, String> question(String title) {
        var fields = fields(title, "질문 내용", false);
        fields.put("extras[reward]", "100");
        return fields;
    }

    private void points(boolean on) {
        jdbcTemplate.update("UPDATE site_settings SET setting_value = ? WHERE setting_key = 'point.enabled'", String.valueOf(on));
    }
}
