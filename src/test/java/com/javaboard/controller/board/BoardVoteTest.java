package com.javaboard.controller.board;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardSettings;
import com.javaboard.domain.board.BoardVoting;
import com.javaboard.domain.board.DeletedCommentDisplay;
import com.javaboard.domain.member.MemberStatus;
import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.service.system.DatabasePoolGauge;
import com.javaboard.support.InParallel;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import javax.sql.DataSource;
import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Recommending and not recommending posts: one vote per member and post recorded in {@code article_votes}, pressing
 * it again takes it back, the other turns it around; the author cannot vote; each board chooses its votes and whether
 * the list shows them. Usernames start with "vote-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class BoardVoteTest extends BoardWebTest {

    @Autowired
    private AdminUserRepository adminUserRepository;
    @Autowired
    private DatabasePoolGauge pool;
    @Autowired
    private DataSource dataSource;

    private Board both;
    private Board upOnly;
    private Board none;

    @BeforeAll
    void seed() {
        members(Map.of("vote-writer", "추천글쓴이", "vote-fan", "추천하는이", "vote-critic", "비추천하는이", "vote-leaver", "떠날추천인"));
        grantAllAdminMenus(adminUserRepository.save(new AdminUser(
                userRepository.save(new User("vote-admin", passwordEncoder.encode(PASSWORD))), AdminRole.ADMIN)));
        var group = openGroup("votes_group", "추천 그룹");
        both = votingBoard(group, "vote_both", new BoardVoting(true, true, true));
        upOnly = votingBoard(group, "vote_up", new BoardVoting(true, false, false));
        none = board(group, "vote_none", "추천 없음", true);
    }

    private Board votingBoard(com.javaboard.domain.board.BoardGroup group, String code, BoardVoting voting) {
        return boardRepository.save(new Board(group, code,
                new BoardSettings(code, null, 5, DeletedCommentDisplay.SHOW_TEXT, 0, true, voting)));
    }

    private static String post(Board board, long id) {
        return "/boards/" + board.getCode() + "/" + id;
    }

    private HttpResponse<String> vote(HttpClient client, Board board, long article, String type) throws Exception {
        return submitForm(client, post(board, article), post(board, article) + "/vote", Map.of("type", type));
    }

    private Map<String, Object> counts(long article) {
        return jdbcTemplate.queryForMap("SELECT recommend_count AS up, disrecommend_count AS down FROM articles WHERE id = ?", article);
    }

    private int votes(long article) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM article_votes WHERE article_id = ?", Integer.class, article);
    }

    @Test
    void aVoteIsRecordedTakenBackAndTurnedAround() throws Exception {
        long article = write(member("vote-writer"), both, "추천받을 글", "본문");
        var fan = member("vote-fan");

        var response = vote(fan, both, article, "UP");
        assertThat(location(response)).endsWith(post(both, article) + "#votes");
        assertThat(page(fan, location(response))).contains("추천했습니다.", "aria-pressed=\"true\"");
        assertThat(counts(article)).containsEntry("UP", 1).containsEntry("DOWN", 0);
        assertThat(jdbcTemplate.queryForMap("SELECT user_id, vote_type FROM article_votes WHERE article_id = ?", article))
                .containsEntry("USER_ID", Long.valueOf(userId("vote-fan"))).containsEntry("VOTE_TYPE", "UP");

        assertThat(page(fan, location(vote(fan, both, article, "DOWN")))).contains("추천을 비추천으로 바꿨습니다.");
        assertThat(counts(article)).containsEntry("UP", 0).containsEntry("DOWN", 1);

        vote(member("vote-critic"), both, article, "DOWN");
        assertThat(counts(article)).containsEntry("DOWN", 2);
        assertThat(votes(article)).isEqualTo(2);

        assertThat(page(fan, location(vote(fan, both, article, "DOWN")))).contains("비추천을 취소했습니다.");
        assertThat(counts(article)).containsEntry("UP", 0).containsEntry("DOWN", 1);
        assertThat(votes(article)).isEqualTo(1);
    }

    private HttpResponse<String> voteInPlace(HttpClient client, Board board, long article, String type) throws Exception {
        return submitInPlace(client, post(board, article), post(board, article) + "/vote", Map.of("type", type));
    }

    @Test
    void aVoteSentInPlaceAnswersWithTheButtonsWithoutAPageLoad() throws Exception {
        var writer = member("vote-writer");
        long article = write(writer, both, "제자리 추천 글", "본문");
        var fan = member("vote-fan");

        var response = voteInPlace(fan, both, article, "UP");
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains("\"message\":\"추천했습니다.\"", "\"recommends\":1", "\"mine\":\"UP\"");
        assertThat(counts(article)).containsEntry("UP", 1);

        response = voteInPlace(fan, both, article, "UP");
        assertThat(response.body()).contains("\"recommends\":0", "\"mine\":null");

        var own = voteInPlace(writer, both, article, "UP");
        assertThat(own.statusCode()).isEqualTo(409);
        assertThat(own.body()).contains("\"error\":\"내 글에는 추천할 수 없습니다.\"");
        assertThat(votes(article)).isZero();
    }

    /**
     * The same member sending the same button many times at once (a second tab, a script): the vote is locked, so the
     * requests take turns, each seeing what the last one left, and the counts always match the stored votes. A request
     * that lost to its own first one answers 409 with the buttons as they are, never 500.
     */
    @Test
    void manyRequestsInParallelKeepTheCountsMatchingTheVotes() throws Exception {
        long article = write(member("vote-writer"), both, "연타 글", "본문");
        var fan = member("vote-fan");
        for (int round = 0; round < 5; round++) {
            if (votes(article) == 0 || !counts(article).get("UP").equals(1)) {
                voteInPlace(fan, both, article, "UP");
            }
            for (var response : InParallel.run(20, n -> voteInPlace(fan, both, article, "DOWN"))) {
                assertThat(response.statusCode()).isIn(200, 409);
                if (response.statusCode() == 409) {
                    assertThat(response.body()).contains("\"votes\":{");
                }
            }
            var stored = jdbcTemplate.queryForList("SELECT vote_type FROM article_votes WHERE article_id = ?",
                    String.class, article);
            assertThat(counts(article)).as("round %d, stored %s", round, stored)
                    .containsEntry("UP", stored.contains("UP") ? 1 : 0)
                    .containsEntry("DOWN", stored.contains("DOWN") ? 1 : 0);
        }
    }

    /**
     * A vote needs a second connection for what follows it. It gets one while nearly all of them are in use, so the
     * requests go on one after another instead of each waiting for the others to give theirs up
     * ({@code config/SpareConnections}).
     */
    @Test
    void votesInParallelAreAnsweredWhileOthersHoldTheConnections() throws Exception {
        long article = write(member("vote-writer"), both, "붐빌 때의 글", "본문");
        var fan = member("vote-fan");
        voteInPlace(fan, both, article, "UP");
        var usage = pool.usage().orElseThrow();
        var others = InParallel.run(usage.max() - usage.spare() - 1, n -> dataSource.getConnection());
        try {
            assertThat(InParallel.run(20, n -> voteInPlace(fan, both, article, "DOWN")))
                    .extracting(HttpResponse::statusCode).isSubsetOf(200, 409);
        } finally {
            for (var connection : others) {
                connection.close();
            }
        }
        assertThat(counts(article)).containsEntry("UP", 0).containsEntry("DOWN", votes(article));
    }

    @Test
    void theAuthorAndBoardsWithoutTheVoteAreRefused() throws Exception {
        var writer = member("vote-writer");
        long own = write(writer, both, "내 글", "본문");
        assertThat(page(writer, post(both, own))).contains("id=\"votes\"", "own-votes").doesNotContain("disabled");
        assertThat(page(writer, location(vote(writer, both, own, "UP")))).contains("내 글에는 추천할 수 없습니다.");
        assertThat(votes(own)).isZero();

        long article = write(writer, upOnly, "추천만", "본문");
        var fan = member("vote-fan");
        assertThat(page(fan, post(upOnly, article))).contains("value=\"UP\"").doesNotContain("value=\"DOWN\"");
        assertThat(page(fan, location(vote(fan, upOnly, article, "DOWN")))).contains("이 게시판은 비추천을 쓰지 않습니다.");
        assertThat(votes(article)).isZero();

        long plain = write(writer, none, "추천 없는 글", "본문");
        assertThat(page(fan, post(none, plain))).doesNotContain("id=\"votes\"");
        vote(fan, none, plain, "UP");
        assertThat(votes(plain)).isZero();
    }

    @Test
    void signedOutVisitorsSeeTheCountsAndAreSentToSignIn() throws Exception {
        long article = write(member("vote-writer"), both, "손님이 본 글", "본문");
        var guest = browser();
        assertThat(page(guest, post(both, article))).contains("id=\"votes\"", "vote-up-count", "value=\"UP\"");
        var response = postForm(guest, post(both, article) + "/vote", Map.of("type", "UP"));
        assertThat(response.statusCode()).isIn(302, 403);
        assertThat(votes(article)).isZero();
    }

    /** User decision 2026-12-29: who wrote a post cannot vote on it, so the counts are words there, not buttons. */
    @Test
    void theAuthorReadsTheCountsWithoutButtons() throws Exception {
        var writer = member("vote-writer");
        long article = write(writer, both, "글쓴이가 본 추천", "본문");
        vote(member("vote-fan"), both, article, "UP");
        assertThat(page(writer, post(both, article))).contains("own-votes")
                .containsPattern("vote-up-count[^>]*>1<").containsPattern("vote-down-count[^>]*>0<")
                .doesNotContain("value=\"UP\"", "value=\"DOWN\"");
        long single = write(writer, upOnly, "추천만 있는 글쓴이의 글", "본문");
        assertThat(page(writer, post(upOnly, single))).contains("vote-up-count").doesNotContain("vote-down-count");
    }

    @Test
    void theListShowsVotesOnlyWhereTheBoardSaysSo() throws Exception {
        var writer = member("vote-writer");
        long article = write(writer, both, "목록 추천 글", "본문");
        vote(member("vote-fan"), both, article, "UP");
        assertThat(page(browser(), "/boards/" + both.getCode())).contains("추천/비추천", "article-votes");

        write(writer, upOnly, "목록에 없는 추천", "본문");
        assertThat(page(browser(), "/boards/" + upOnly.getCode())).doesNotContain("article-votes");
    }

    @Test
    void deletingAPostOrPurgingAMemberRemovesTheirVotes() throws Exception {
        var writer = member("vote-writer");
        long gone = write(writer, both, "지울 글", "본문");
        vote(member("vote-fan"), both, gone, "UP");
        assertThat(location(submitForm(writer, post(both, gone), post(both, gone) + "/delete", Map.of())))
                .contains("/boards/" + both.getCode());
        assertThat(votes(gone)).isZero();

        long article = write(writer, both, "떠난 추천인 글", "본문");
        vote(member("vote-leaver"), both, article, "UP");
        vote(member("vote-critic"), both, article, "DOWN");
        var leaver = userRepository.findByUsername("vote-leaver").orElseThrow();
        leaver.setStatus(MemberStatus.WITHDRAWN);
        userRepository.save(leaver);
        assertThat(sendJson("DELETE", "/api/admin/withdrawn-members/" + leaver.getId(), "vote-admin", PASSWORD, "")
                .statusCode()).isEqualTo(204);
        assertThat(counts(article)).containsEntry("UP", 0).containsEntry("DOWN", 1);
        assertThat(votes(article)).isEqualTo(1);
    }
}
