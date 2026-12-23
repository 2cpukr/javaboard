package com.javaboard.controller.board;

import com.javaboard.domain.board.Board;
import com.javaboard.service.board.skin.JobBoardSkin;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Security: ways to read part of a post that is closed to the reader, each closed once and kept closed here.
 * Usernames start with "leak-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PostLeakSecurityTest extends BoardWebTest {

    private Board inquiry;
    private Board shared;
    private Board jobs;

    @BeforeAll
    void seed() {
        members(Map.of("leak-owner", "글주인", "leak-peeker", "엿보는이"));
        var group = openGroup("leak_group", "누출 그룹");
        inquiry = board(group, "leak_inquiry", "1:1 문의", true);
        shared = board(group, "leak_free", "자유", true);
        jobs = board(group, "leak_jobs", "구인", true);
        for (var board : new Board[]{inquiry, shared, jobs}) {
            grantDefaults("BOARD", board.getId());
        }
        jdbcTemplate.update("UPDATE boards SET skin = 'inquiry', secret_mode = 'ALWAYS', list_scope = 'OWN' WHERE id = ?",
                inquiry.getId());
        jdbcTemplate.update("UPDATE boards SET skin = ? WHERE id = ?", JobBoardSkin.ID, jobs.getId());
    }

    /** An empty reply is answered with the form again, which names the post it is for. */
    private void refusesAnEmptyReply(HttpClient client, Board board, long id, String title) throws Exception {
        var write = "/boards/" + board.getCode() + "/write";
        var answer = submitForm(client, write, "/boards/" + board.getCode() + "/" + id + "/reply",
                Map.of("title", "", "content", ""));
        assertThat(answer.statusCode()).isEqualTo(403);
        assertThat(answer.body()).doesNotContain(title);
    }

    @Test
    void anEmptyReplyDoesNotTellTheTitleOfSomeoneElsesInquiry() throws Exception {
        long id = write(member("leak-owner"), inquiry, "zqleak 계좌 환불 문의", "내 계좌입니다");
        refusesAnEmptyReply(member("leak-peeker"), inquiry, id, "zqleak");
    }

    @Test
    void anEmptyReplyToASecretPostIsRefusedToo() throws Exception {
        long id = write(member("leak-owner"), shared, "zqhidden 비밀 제목", "비밀 내용");
        jdbcTemplate.update("UPDATE articles SET is_secret = TRUE WHERE id = ?", id);
        refusesAnEmptyReply(member("leak-peeker"), shared, id, "zqhidden");
    }

    /** An edit is refused before its form is checked: the form page has the post's stored text and file names. */
    @Test
    void someoneElsesPostIsNotShownOnItsEditForm() throws Exception {
        jdbcTemplate.update("UPDATE boards SET content_editor = 'RICH', use_attachment = true, attachment_extensions = 'txt' "
                + "WHERE id = ?", inquiry.getId());
        try {
            var write = "/boards/leak_inquiry/write";
            long id = postId(submitMultipart(member("leak-owner"), write, write, fields("문의합니다", "zqstored 계좌 번호", false),
                    List.of(new Part("files", "zqfile.txt", "text/plain", "내용".getBytes(StandardCharsets.UTF_8)))));
            var edit = "/boards/leak_inquiry/" + id + "/edit";
            for (var typed : List.of(Map.of("title", "", "content", ""), Map.of("title", "바꾼 제목", "content", "바꾼 내용"))) {
                var refused = submitForm(member("leak-peeker"), write, edit, typed);
                assertThat(refused.statusCode()).isEqualTo(403);
                assertThat(refused.body()).doesNotContain("zqstored", "zqfile");
            }

            var own = submitForm(member("leak-owner"), edit, edit, Map.of("title", "", "content", ""));
            assertThat(own.statusCode()).isEqualTo(200);
            assertThat(own.body()).as("its author's form comes back with the post").contains("zqstored", "zqfile.txt");
        } finally {
            jdbcTemplate.update("UPDATE boards SET content_editor = 'TEXT', use_attachment = false WHERE id = ?", inquiry.getId());
        }
    }

    @Test
    void theTextOfAClosedJobCannotBeGuessedBySearching() throws Exception {
        var write = "/boards/leak_jobs/write";
        var fields = fields("zqjob 개발자 구인", "연락처 010-7777-1234", false);
        fields.put("extras[deadline]", LocalDate.now(ZoneId.of("Asia/Seoul")).plusDays(5).toString());
        long id = postId(submitForm(member("leak-owner"), write, write, fields));
        var link = "/boards/leak_jobs/" + id;
        assertThat(found(member("leak-peeker"), "7777-1234", link)).as("open posts are found by their text").isTrue();

        // Another word each time: a site search keeps its counts for a while.
        jdbcTemplate.update("UPDATE articles SET extra_1 = ? WHERE id = ?", JobBoardSkin.CLOSED, id);
        assertThat(found(member("leak-peeker"), "010-7777", link)).as("closed").isFalse();
        assertThat(found(browser(), "010-7777", link)).as("closed, to a visitor").isFalse();
        assertThat(found(member("leak-owner"), "010-7777", link)).as("to its author").isTrue();
        assertThat(found(member("leak-peeker"), "zqjob", link)).as("its title is still shown").isTrue();

        jdbcTemplate.update("UPDATE articles SET extra_1 = NULL, extra_date_1 = ? WHERE id = ?",
                java.sql.Date.valueOf(LocalDate.now(ZoneId.of("Asia/Seoul")).minusDays(1)), id);
        assertThat(found(member("leak-peeker"), "10-7777-12", link)).as("past its date").isFalse();
    }

    /** Whether the site search and the board's own search find the post; both must agree. */
    private boolean found(HttpClient client, String word, String link) throws Exception {
        var q = URLEncoder.encode(word, StandardCharsets.UTF_8);
        // The link ends there or goes on with the search it came from.
        var row = Pattern.compile(Pattern.quote(link) + "[\"?]");
        boolean site = row.matcher(page(client, "/search?q=" + q)).find();
        boolean board = row.matcher(page(client, "/boards/leak_jobs?field=ALL&q=" + q)).find();
        assertThat(site).as("site and board search for " + word).isEqualTo(board);
        return site;
    }
}
