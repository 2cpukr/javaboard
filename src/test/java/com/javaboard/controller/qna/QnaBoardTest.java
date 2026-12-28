package com.javaboard.controller.qna;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardGroup;
import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.service.qna.QnaBoardSkin;
import com.javaboard.service.settings.DisplayTime;
import com.javaboard.support.InParallel;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import static com.javaboard.support.TextOrder.inOrder;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Q&A boards (skin "qna"): administrators set the board's fee and reward limits (스킨 설정); while points are on the
 * asker puts up a reward held from their points (changed only while unanswered), chooses one other member's answer
 * once, and its author gets the reward less the fee, unless the board's time for it is over; the chosen answer and question
 * stay, an unanswered question gives the board's share of the reward back when deleted, a copy holds nothing and a move takes
 * the reward along. Usernames start with "qna-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class QnaBoardTest extends BoardWebTest {

    private static final String ADMIN = "qna-admin";
    private static final Pattern COMMENT_ID = Pattern.compile("\\?c=(\\d+)$");

    @Autowired
    private DisplayTime displayTime;

    @Autowired
    private AdminUserRepository adminUserRepository;

    private Board qna;
    private Board other;
    private Board options;

    @BeforeAll
    void seed() {
        members(Map.of("qna-asker", "질문자", "qna-helper", "답변자", "qna-third", "세번째답변자", "qna-manager", "큐앤에이지기"));
        grantAllAdminMenus(adminUserRepository.save(new AdminUser(
                userRepository.save(new User(ADMIN, passwordEncoder.encode(PASSWORD))), AdminRole.ADMIN)));
        BoardGroup group = openGroup("qna_group", "Q&A 그룹");
        qna = board(group, "qna_board", "질문답변", true);
        other = board(group, "qna_other", "질문답변 둘", true);
        options = board(group, "qna_options", "질문답변 설정", true);
        Board plain = board(group, "qna_plain", "일반", true);
        jdbcTemplate.update("UPDATE boards SET skin = ? WHERE id IN (?, ?, ?)", QnaBoardSkin.ID, qna.getId(),
                other.getId(), options.getId());
        for (var board : new Board[] {qna, other, options, plain}) {
            allow("BOARD", board.getId(), AclPermission.MANAGE, AclSubjectType.USER, userId("qna-manager"));
            grantDefaults("BOARD", board.getId());
        }
        points(true);
    }

    /** Asking well is worth points too: nobody answering gives nothing back (user decision 2026-12-28). */
    @Test
    void anOldQuestionPaysNobody() throws Exception {
        var asker = member("qna-asker");
        var helper = member("qna-helper");
        balance("qna-asker", 1000);
        balance("qna-helper", 0);
        long id = ask(asker, qna, "오래 둔 질문", "300");
        long helped = answer(helper, id, "답변");
        var post = "/boards/qna_board/" + id;

        for (int days : new int[]{0, 364}) {
            askedDaysAgo(id, days);
            var last = LocalDate.parse(displayTime.today()).plusDays(365 - days) + "까지";
            assertThat(page(helper, post)).satisfies(inOrder("aria-label=\"채택 포인트 300, " + last + "\"", "채택 되면", ">300P</b>", ">" + last + "</span>"));
        }
        askedDaysAgo(id, 366);
        assertThat(page(helper, post)).satisfies(inOrder("class=\"reward-box is-done\"", ">300P</b>", ">기간 지남</span>"))
                .doesNotContain("채택 되면");
        assertThat(page(asker, post)).contains("이 답변을 채택할까요? 되돌릴 수 없습니다. 질문한 지 365일이 지나 채택해도 포인트는 지급되지 않습니다.");
        assertThat(page(helper, "/boards/qna_board")).contains("오래 둔 질문").doesNotContain("aria-label=\"300포인트\"");

        choose(asker, id, helped);
        assertThat(balance("qna-helper")).isZero();
        assertThat(balance("qna-asker")).as("nor back to the asker, who could wait for it").isEqualTo(700);
        assertThat(stored(id)).containsEntry("EXTRA_NUM_1", null).containsEntry("EXTRA_NUM_2", helped);
        assertThat(lastAudit("QNA_ANSWER_CHOOSE")).extractingByKey("DETAIL").asString().endsWith("reward=300, paid=0");
        assertThat(page(helper, post)).contains("qna-stamp").doesNotContain("reward-box");
        assertThat(location(submitForm(asker, post + "/edit", post + "/edit", question("고친 오래 둔 질문", "")))).isEqualTo(post);
    }

    @Test
    void theBoardSaysHowLongAnAnswerIsPaid() throws Exception {
        var asker = member("qna-asker");
        var helper = member("qna-helper");
        balance("qna-asker", 1000);
        balance("qna-helper", 0);
        long limited = ask(asker, qna, "사흘짜리 질문", "100");
        long unlimited = ask(asker, qna, "끝없는 질문", "100");
        long late = answer(helper, limited, "늦은 답변");
        long never = answer(helper, unlimited, "언제든 답변");
        askedDaysAgo(limited, 4);
        askedDaysAgo(unlimited, 700);
        try {
            jdbcTemplate.update("UPDATE boards SET skin_options = 'paidDays=3' WHERE id = ?", qna.getId());
            choose(asker, limited, late);
            assertThat(balance("qna-helper")).isZero();
            jdbcTemplate.update("UPDATE boards SET skin_options = 'paidDays=0' WHERE id = ?", qna.getId());
            assertThat(page(asker, write(qna))).contains("수수료 10%를 뺀 포인트를 드립니다.").doesNotContain("지나 채택하면");
            assertThat(page(asker, "/boards/qna_board/" + unlimited)).contains("채택 되면").doesNotContain("reward-note");
            choose(asker, unlimited, never);
            assertThat(balance("qna-helper")).isEqualTo(90);
        } finally {
            jdbcTemplate.update("UPDATE boards SET skin_options = NULL WHERE id = ?", qna.getId());
        }
    }

    /** The board's share, 90% until set, also when a manager deletes the question (user decision 2026-12-28). */
    @Test
    void deletingAQuestionGivesTheBoardsShareBack() throws Exception {
        var asker = member("qna-asker");
        balance("qna-asker", 1000);
        var post = "/boards/qna_board/" + ask(asker, qna, "지울 질문", "105");
        assertThat(page(asker, post)).contains("이 글을 삭제할까요? 되돌릴 수 없습니다. 채택 포인트 105점 중 94점을 돌려받습니다.");
        var manager = member("qna-manager");
        assertThat(page(manager, post)).contains("이 글을 삭제할까요? 되돌릴 수 없습니다.\"").doesNotContain("돌려받습니다");
        submitForm(asker, post, post + "/delete", Map.of());
        assertThat(balance("qna-asker")).isEqualTo(989);
        var managed = "/boards/qna_board/" + ask(asker, qna, "관리자가 지울 질문", "100");
        submitForm(manager, managed, managed + "/delete", Map.of());
        assertThat(balance("qna-asker")).isEqualTo(979);
        try {
            jdbcTemplate.update("UPDATE boards SET skin_options = 'refundPercent=0' WHERE id = ?", qna.getId());
            var gone = "/boards/qna_board/" + ask(asker, qna, "못 돌려받는 질문", "100");
            assertThat(page(asker, gone)).contains("채택 포인트 100점은 돌려받지 못합니다.");
            submitForm(asker, gone, gone + "/delete", Map.of());
            assertThat(balance("qna-asker")).isEqualTo(879);
        } finally {
            jdbcTemplate.update("UPDATE boards SET skin_options = NULL WHERE id = ?", qna.getId());
        }
    }

    @Test
    void aQuestionDeletedTwiceAtOnceGivesBackOnce() throws Exception {
        var browsers = List.of(member("qna-asker"), member("qna-asker"), member("qna-asker"));
        balance("qna-asker", 1000);
        var post = "/boards/qna_board/" + ask(browsers.get(0), qna, "두 번 지운 질문", "100");
        InParallel.run(browsers.size(), n -> submitForm(browsers.get(n), "/boards/qna_board/write", post + "/delete", Map.of()));
        assertThat(balance("qna-asker")).isEqualTo(990);
    }

    /** What it is lowered by comes back whole (user decision 2026-12-28); on a question past its time nobody would be paid more. */
    @Test
    void aRewardIsLoweredFreelyAndNotRaisedOnAnOldQuestion() throws Exception {
        var asker = member("qna-asker");
        balance("qna-asker", 1000);
        long id = ask(asker, qna, "포인트를 바꾸는 질문", "100");
        var edit = "/boards/qna_board/" + id + "/edit";
        submitForm(asker, edit, edit, question("포인트를 바꾸는 질문", "50"));
        assertThat(balance("qna-asker")).isEqualTo(950);
        submitForm(asker, edit, edit, question("포인트를 바꾸는 질문", "150"));
        assertThat(balance("qna-asker")).isEqualTo(850);
        askedDaysAgo(id, 366);
        assertThat(submitForm(asker, edit, edit, question("포인트를 바꾸는 질문", "200")).body())
                .contains("채택 포인트를 주는 기간이 지난 질문입니다.");
        assertThat(balance("qna-asker")).isEqualTo(850);
    }

    private void askedDaysAgo(long id, int days) {
        jdbcTemplate.update("UPDATE articles SET created_at = ? WHERE id = ?", java.sql.Timestamp.from(
                java.time.Instant.now().minus(java.time.Duration.ofDays(days))), id);
    }

    @Test
    void theNoteOnAMovedQuestionIsNoAnswer() throws Exception {
        var asker = member("qna-asker");
        var manager = member("qna-manager");
        balance("qna-asker", 1000);
        var asked = "/boards/qna_other/" + ask(asker, other, "옮겨진 질문", "100");
        long moved = postId(submitForm(manager, asked + "/copy", asked + "/copy", Map.of("target", "qna_board", "move", "true")));
        long note = jdbcTemplate.queryForObject("SELECT id FROM article_comments WHERE article_id = ? AND is_note = TRUE", Long.class, moved);
        var path = "/boards/qna_board/" + moved;

        assertThat(page(asker, path)).contains("이동되었습니다.").doesNotContain("qna-choose-button");
        choose(asker, moved, note);
        assertThat(page(asker, path)).contains("안내 댓글은 채택할 수 없습니다.");
        submitForm(asker, path + "/edit", path + "/edit", question("옮겨진 질문", "300"));
        assertThat(stored(moved)).as("still unanswered: the reward may change").containsEntry("EXTRA_NUM_1", 300L);
        assertThat(balance("qna-asker")).isEqualTo(700);
    }

    @AfterEach
    void pointsBackOn() {
        points(true);
    }

    private void points(boolean on) {
        siteSettings().set("point.enabled", on);
    }

    private void balance(String username, long points) {
        jdbcTemplate.update("UPDATE users SET points = ? WHERE username = ?", points, username);
    }

    private long balance(String username) {
        return jdbcTemplate.queryForObject("SELECT points FROM users WHERE username = ?", Long.class, username);
    }

    private Map<String, Object> stored(long id) {
        return jdbcTemplate.queryForMap("SELECT extra_num_1, extra_num_2 FROM articles WHERE id = ?", id);
    }

    private static String write(Board board) {
        return "/boards/" + board.getCode() + "/write";
    }

    private static Map<String, String> question(String title, String reward) {
        var fields = fields(title, "질문 내용", false);
        fields.put("extras[reward]", reward);
        return fields;
    }

    private long ask(HttpClient client, Board board, String title, String reward) throws Exception {
        return postId(submitForm(client, write(board), write(board), question(title, reward)));
    }

    private long answer(HttpClient client, long id, String content) throws Exception {
        return comment(client, "/boards/qna_board/" + id, content);
    }

    private HttpResponse<String> choose(HttpClient client, long id, long comment) throws Exception {
        var post = "/boards/qna_board/" + id;
        return submitForm(client, post, post + "/answer", Map.of("commentId", String.valueOf(comment)));
    }

    private HttpResponse<String> skinOptions(String method, Board board, String body) throws Exception {
        return sendJson(method, "/api/admin/boards/" + board.getId() + "/skin-options", ADMIN, PASSWORD, body);
    }

    @Test
    void anAnswerChosenInParallelIsPaidOnce() throws Exception {
        // Signed in first: the day's sign-in points come before the balances are set.
        var browsers = List.of(member("qna-asker"), member("qna-asker"), member("qna-asker"), member("qna-asker"));
        var helper = member("qna-helper");
        var third = member("qna-third");
        balance("qna-asker", 1000);
        balance("qna-helper", 0);
        balance("qna-third", 0);
        long id = ask(browsers.get(0), qna, "두 번 누른 채택", "100");
        long first = answer(helper, id, "답변 하나");
        long second = answer(third, id, "답변 둘");
        InParallel.run(browsers.size(), n -> choose(browsers.get(n), id, n % 2 == 0 ? first : second));
        assertThat(balance("qna-helper") + balance("qna-third")).as("the reward less the board's 10% fee, once").isEqualTo(90);
    }

    @Test
    void administratorsSetTheBoardsFeeAndRewardLimits() throws Exception {
        var found = skinOptions("GET", options, "");
        assertThat(found.statusCode()).isEqualTo(200);
        assertThat(found.body()).contains("\"skin\":\"qna\"", "\"name\":\"feePercent\"", "\"value\":10",
                "\"name\":\"maxReward\"", "\"value\":10000", "\"name\":\"paidDays\"", "\"value\":365", "\"name\":\"refundPercent\"", "\"value\":90");
        var saved = skinOptions("PUT", options, "{\"values\":{\"feePercent\":20,\"minReward\":100,\"maxReward\":5000,\"paidDays\":180,\"refundPercent\":80}}");
        assertThat(saved.statusCode()).as(saved.body()).isEqualTo(200);
        assertThat(jdbcTemplate.queryForObject("SELECT skin_options FROM boards WHERE id = ?", String.class, options.getId()))
                .isEqualTo("feePercent=20\nminReward=100\nmaxReward=5000\npaidDays=180\nrefundPercent=80");
        assertThat(lastAudit("BOARD_SKIN_OPTIONS_UPDATE")).containsEntry("TARGET_ID", String.valueOf(options.getId()))
                .extractingByKey("DETAIL").asString().endsWith("skin=qna, feePercent=20, minReward=100, maxReward=5000, paidDays=180, refundPercent=80");

        assertThat(skinOptions("PUT", options, "{\"values\":{\"feePercent\":101,\"minReward\":100,\"maxReward\":5000,\"paidDays\":365,\"refundPercent\":90}}")
                .statusCode()).isEqualTo(400);
        assertThat(skinOptions("PUT", options, "{\"values\":{\"feePercent\":5,\"minReward\":100,\"maxReward\":5000,\"paidDays\":365,\"refundPercent\":90,\"x\":1}}")
                .statusCode()).isEqualTo(400);
        assertThat(skinOptions("GET", boardRepository.findByCode("qna_plain").orElseThrow(), "").statusCode()).isEqualTo(409);

        var asker = member("qna-asker");
        assertThat(page(asker, write(options))).contains("id=\"extra-reward\"", "placeholder=\"채택 포인트\"", "class=\"skin-field-unit\" aria-hidden=\"true\">P</span>",
                "수수료 20%를 뺀 포인트를 드립니다.\n질문한 지 180일이 지나 채택하면 드리지 않습니다.\n댓글이 달리면 바꿀 수 없고, 그 전에 지우면 80%를 돌려받습니다.");
        var refused = submitForm(asker, write(options), write(options), question("적은 포인트", "50"));
        assertThat(refused.body()).contains("채택 포인트 칸에는 100 이상 5,000 이하의 숫자를 입력하세요.");
    }

    @Test
    void theRewardIsHeldAndPaidToTheChosenAnswerLessTheFee() throws Exception {
        // Signed in first: the day's sign-in points come before the balances are set.
        var asker = member("qna-asker");
        var helper = member("qna-helper");
        balance("qna-asker", 1000);
        balance("qna-helper", 0);
        long id = ask(asker, qna, "자바 질문", "100");
        assertThat(balance("qna-asker")).isEqualTo(900);
        assertThat(stored(id)).containsEntry("EXTRA_NUM_1", 100L).containsEntry("EXTRA_NUM_2", null);

        var edit = "/boards/qna_board/" + id + "/edit";
        assertThat(location(submitForm(asker, edit, edit, question("자바 질문", "200")))).isEqualTo("/boards/qna_board/" + id);
        assertThat(balance("qna-asker")).isEqualTo(800);

        // What the asker put up, at the title, not on a line of its own; what is left after the fee is nowhere to be read.
        assertThat(page(helper, "/boards/qna_board/" + id)).satisfies(inOrder("class=\"reward-box\"",
                "aria-label=\"채택 포인트 200, ", ">채택 되면</span>", ">200P</b>", "까지</span>", "id=\"article-title\"")).doesNotContain("skin-values", "180P", "180점", "수수료");

        long helped = answer(helper, id, "이렇게 하세요");
        long own = answer(asker, id, "고맙습니다");
        var changed = submitForm(asker, edit, edit, question("자바 질문", "100"));
        assertThat(changed.body()).contains("답변이 달린 질문은 포인트를 바꿀 수 없습니다.");
        assertThat(balance("qna-asker")).isEqualTo(800);

        assertThat(page(asker, "/boards/qna_board/" + id)).contains("qna-choose-button", "이 답변을 채택할까요? 되돌릴 수 없습니다.")
                .doesNotContain("qna-answer", "180점");
        // Nothing is paid while points are off, so nothing is promised.
        points(false);
        assertThat(page(helper, "/boards/qna_board/" + id)).doesNotContain("reward-box", "skin-values");
        points(true);
        assertThat(page(helper, "/boards/qna_board/" + id)).doesNotContain("qna-choose-button");
        assertThat(choose(helper, id, helped).statusCode()).isEqualTo(403);
        assertThat(location(choose(asker, id, own))).isEqualTo("/boards/qna_board/" + id + "#comments");
        assertThat(page(asker, "/boards/qna_board/" + id)).contains("내 댓글은 채택할 수 없습니다.");

        assertThat(location(choose(asker, id, helped))).isEqualTo("/boards/qna_board/" + id + "?c=" + helped);
        assertThat(balance("qna-helper")).isEqualTo(180);
        assertThat(balance("qna-asker")).isEqualTo(800);
        assertThat(stored(id)).containsEntry("EXTRA_NUM_2", helped);
        assertThat(lastAudit("QNA_ANSWER_CHOOSE")).containsEntry("TARGET_ID", String.valueOf(helped))
                .extractingByKey("DETAIL").asString().endsWith("board=qna_board, article=" + id + ", reward=200, paid=180");
        // The answer's author is told, by the asker's name, about the question.
        var told = jdbcTemplate.queryForMap("SELECT * FROM notifications WHERE notification_type = 'ANSWER_CHOSEN' "
                + "AND target_id = ?", helped);
        assertThat(((Number) told.get("USER_ID")).longValue()).isEqualTo(Long.parseLong(userId("qna-helper")));
        assertThat(told).containsEntry("SUMMARY", "+180점");
        assertThat(page(helper, "/notifications")).contains("님이 내 답변을 채택했습니다.", "자바 질문");
        var view = page(helper, "/boards/qna_board/" + id);
        assertThat(view).satisfies(inOrder("class=\"reward-box is-done\"", "aria-label=\"채택 포인트 200\"", "200P", "질문 내용", "class=\"qna-answer ", "class=\"qna-stamp\"", "답변자", "이렇게 하세요",
                "id=\"comments\"", "id=\"comment-" + helped + "\"", "class=\"qna-chosen ", "class=\"qna-stamp\"", "채택된 답변", "이렇게 하세요")).doesNotContain("180P", "채택 되면");
        assertThat(page(asker, "/boards/qna_board")).satisfies(inOrder("<span>조회</span>", ">포인트</span>", "class=\"row-badge row-reward is-done\"", "채택됨"));

        var thirdMember = member("qna-third");
        long thirdBefore = balance("qna-third");
        long third = answer(thirdMember, id, "늦은 답변");
        choose(asker, id, third);
        assertThat(page(asker, "/boards/qna_board/" + id)).contains("이미 답변을 채택했습니다.").doesNotContain("qna-choose-button");
        assertThat(balance("qna-third")).isEqualTo(thirdBefore);

        var post = "/boards/qna_board/" + id;
        submitForm(helper, post, post + "/comments/" + helped + "/delete", Map.of());
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM article_comments WHERE id = ? AND is_deleted = FALSE",
                Integer.class, helped)).isEqualTo(1);
    }

    /** The one place that tells the fee and its reason to everyone; not while points are off (no page at all). */
    @Test
    void thePointPolicySaysTheFeeAndWhy() throws Exception {
        assertThat(page(member("qna-asker"), "/legal/points")).satisfies(inOrder("id=\"point-policy-qna\"", "Q&amp;A 채택 포인트는", "수수료 ",
                "를 빼고 지급합니다. 회원끼리 포인트를 임의로 옮기는 것을 막기 위한 것입니다.",
                "지나 채택된 답변에는", "채택 전에 질문이 삭제되면"));
    }

    @Test
    void aRewardTheAskerCannotPayIsRefusedAndAnUnansweredQuestionGivesItBack() throws Exception {
        var asker = member("qna-asker");
        balance("qna-asker", 100);
        long before = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM articles WHERE board_id = ?", Long.class, qna.getId());
        var refused = submitForm(asker, write(qna), write(qna), question("비싼 질문", "500"));
        assertThat(refused.statusCode()).isEqualTo(200);
        assertThat(refused.body()).contains("포인트가 부족합니다. (필요 500점, 보유 100점)", "aria-invalid=\"true\"");
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM articles WHERE board_id = ?", Long.class, qna.getId()))
                .isEqualTo(before);
        assertThat(balance("qna-asker")).isEqualTo(100);
        assertThat(page(asker, "/boards/qna_board")).contains("class=\"write-link ");

        long id = ask(asker, qna, "답 없는 질문", "60");
        assertThat(balance("qna-asker")).isEqualTo(40);
        // The list's own column, all of it, as on the question's page; not among the title's marks.
        assertThat(page(asker, "/boards/qna_board")).contains("class=\"row-badge row-reward\"", "aria-label=\"60포인트\"", ">60<span class=\"md:hidden\">P</span></span>").doesNotContain(">54<", "54포인트");
        points(false);
        assertThat(page(asker, "/boards/qna_board")).contains(">채택</span>").doesNotContain("60포인트");
        points(true);
        var post = "/boards/qna_board/" + id;
        assertThat(location(submitForm(asker, post, post + "/delete", Map.of()))).isEqualTo("/boards/qna_board?deleted");
        assertThat(balance("qna-asker")).as("90% of 60 back").isEqualTo(94);
    }

    /** An answer is a comment: a reply post could be neither chosen nor paid, whatever the board's rules allow. */
    @Test
    void aQuestionTakesNoReplyPosts() throws Exception {
        var asker = member("qna-asker");
        balance("qna-asker", 500);
        var post = "/boards/qna_board/" + ask(asker, qna, "답글 없는 질문", "100");
        var helper = member("qna-helper");
        for (var reader : List.of(helper, member("qna-manager"))) {
            assertThat(page(reader, post)).contains("id=\"comment-form\"").doesNotContain(post + "/reply");
            assertThat(get(reader, post + "/reply").statusCode()).isEqualTo(403);
        }
        assertThat(submitForm(helper, post, post + "/reply", fields("Re: 답글 없는 질문", "답글로 답하기", false)).statusCode()).isEqualTo(403);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM articles WHERE title = ?", Long.class, "Re: 답글 없는 질문")).isZero();
    }

    /** Choosing does not edit the question: its time stays, and it is not marked 수정. */
    @Test
    void choosingIsNoEdit() throws Exception {
        var asker = member("qna-asker");
        balance("qna-asker", 500);
        long chosen = ask(asker, qna, "고치지 않은 질문", "100");
        var old = java.sql.Timestamp.from(java.time.Instant.now().minus(java.time.Duration.ofDays(31)));
        jdbcTemplate.update("UPDATE articles SET created_at = ?, updated_at = ? WHERE id = ?", old, old, chosen);
        choose(asker, chosen, answer(member("qna-helper"), chosen, "답변"));
        assertThat(stored(chosen).get("EXTRA_NUM_2")).isNotNull();
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM articles WHERE id = ? AND updated_at = created_at",
                Long.class, chosen)).isEqualTo(1);
    }

    /** The answer under the question comes from whichever comment page it is on, and shows no more than the comment does. */
    @Test
    void theChosenAnswerIsShownUnderTheQuestion() throws Exception {
        var asker = member("qna-asker");
        var helper = member("qna-helper");
        long id = ask(asker, other, "답이 뒤에 있는 질문", "");
        var post = "/boards/qna_other/" + id;
        commentsPerPage(5);
        try {
            long first = comment(helper, post, "첫 댓글");
            for (int n = 2; n <= 5; n++) {
                comment(helper, post, "댓글 " + n);
            }
            long answer = comment(helper, post, "zqanswer 둘째 쪽의 답변");
            submitForm(asker, post + "?cpage=2", post + "/answer", Map.of("commentId", String.valueOf(answer)));
            for (var reader : List.of(helper, browser())) {
                assertThat(page(reader, post)).contains("id=\"comment-" + first + "\"", post + "?c=" + answer)
                        .satisfies(inOrder("class=\"qna-answer ", "zqanswer", "id=\"comments\"")).doesNotContain("id=\"comment-" + answer + "\"");
            }
            jdbcTemplate.update("UPDATE article_comments SET is_secret = TRUE WHERE id = ?", answer);
            assertThat(page(member("qna-third"), post)).contains("class=\"qna-answer ", "비밀글입니다.").doesNotContain("zqanswer");
            jdbcTemplate.update("UPDATE article_comments SET is_deleted = TRUE WHERE id = ?", answer);
            assertThat(page(asker, post)).doesNotContain("qna-answer", "zqanswer", "qna-choose-button");
        } finally {
            commentsPerPage(50);
        }
    }

    private void commentsPerPage(int comments) {
        siteSettings().set("comment.page_size", comments);
    }

    private long comment(HttpClient client, String post, String content) throws Exception {
        var matcher = COMMENT_ID.matcher(location(submitForm(client, post, post + "/comments", Map.of("content", content))));
        assertThat(matcher.find()).isTrue();
        return Long.parseLong(matcher.group(1));
    }

    @Test
    void withoutPointsTheQuestionHasNoRewardAndAnAnswerIsStillChosen() throws Exception {
        points(false);
        var asker = member("qna-asker");
        balance("qna-asker", 100);
        assertThat(page(asker, write(qna))).doesNotContain("extra-reward");
        long id = ask(asker, qna, "포인트 없는 질문", "50");
        assertThat(balance("qna-asker")).isEqualTo(100);
        assertThat(stored(id)).containsEntry("EXTRA_NUM_1", null);
        var helper = member("qna-helper");
        long helped = answer(helper, id, "답변");
        assertThat(page(asker, "/boards/qna_board/" + id)).contains("이 답변을 채택할까요? 되돌릴 수 없습니다.");
        long helperBefore = balance("qna-helper");
        choose(asker, id, helped);
        assertThat(stored(id)).containsEntry("EXTRA_NUM_2", helped);
        assertThat(balance("qna-helper")).isEqualTo(helperBefore);
    }

    @Test
    void aCopyHoldsNothingAndAMoveTakesTheRewardAlong() throws Exception {
        var asker = member("qna-asker");
        balance("qna-asker", 500);
        long id = ask(asker, qna, "옮길 질문", "100");
        var manager = member("qna-manager");
        var path = "/boards/qna_board/" + id + "/copy";
        long copy = postId(submitForm(manager, path, path, Map.of("target", other.getCode(), "move", "false")));
        assertThat(stored(copy)).containsEntry("EXTRA_NUM_1", null).containsEntry("EXTRA_NUM_2", null);
        long moved = postId(submitForm(manager, path, path, Map.of("target", other.getCode(), "move", "true")));
        assertThat(stored(moved)).containsEntry("EXTRA_NUM_1", 100L);
        assertThat(balance("qna-asker")).isEqualTo(400);
        assertThat(jdbcTemplate.queryForObject("SELECT SUM(delta_points) FROM point_histories WHERE ref_action = 'QNA_HOLD' "
                + "AND ref_id = ?", Long.class, String.valueOf(moved))).isEqualTo(-100L);
    }

    /** The question and its entries are as two years later: the month of the entries dropped (design review PR 810, N1). */
    private void agedPastTheLedger(long... questions) {
        var old = java.sql.Timestamp.from(java.time.Instant.now().minus(java.time.Duration.ofDays(800)));
        for (long id : questions) {
            jdbcTemplate.update("UPDATE articles SET created_at = ? WHERE id = ?", old, id);
            assertThat(jdbcTemplate.update("DELETE FROM point_histories WHERE ref_action = 'QNA_HOLD' AND ref_id = ?",
                    String.valueOf(id))).isPositive();
        }
    }

    @Test
    void aRewardIsStillHeldWhenItsEntriesArePastTheRetentionPeriod() throws Exception {
        var asker = member("qna-asker");
        var helper = member("qna-helper");
        var manager = member("qna-manager");
        balance("qna-asker", 1000);
        long answered = ask(asker, qna, "오래된 답변 질문", "100");
        long helped = answer(helper, answered, "오래된 답변");
        long open = ask(asker, qna, "오래된 빈 질문", "200");
        long deleted = ask(asker, qna, "지울 오래된 질문", "50");
        long moving = ask(asker, qna, "옮길 오래된 질문", "30");
        agedPastTheLedger(answered, open, deleted, moving);
        jdbcTemplate.update("UPDATE boards SET skin_options = 'paidDays=0' WHERE id = ?", qna.getId());
        try {
        balance("qna-asker", 1000);
        balance("qna-helper", 0);

        var post = "/boards/qna_board/" + answered;
        assertThat(location(submitForm(asker, post + "/edit", post + "/edit", question("고친 오래된 질문", "100")))).isEqualTo(post);
        assertThat(submitForm(asker, post + "/edit", post + "/edit", question("고친 오래된 질문", "90")).body())
                .contains("답변이 달린 질문은 포인트를 바꿀 수 없습니다.");
        choose(asker, answered, helped);
        assertThat(balance("qna-helper")).as("the reward less the fee").isEqualTo(90);
        assertThat(location(submitForm(asker, post + "/edit", post + "/edit", question("채택 뒤 고친 질문", "100")))).isEqualTo(post);
        assertThat(balance("qna-asker")).isEqualTo(1000);

        // Unanswered: only the difference is taken.
        post = "/boards/qna_board/" + open;
        submitForm(asker, post + "/edit", post + "/edit", question("오래된 빈 질문", "250"));
        assertThat(balance("qna-asker")).isEqualTo(950);
        post = "/boards/qna_board/" + deleted;
        submitForm(asker, post, post + "/delete", Map.of());
        assertThat(balance("qna-asker")).as("90% of 50").isEqualTo(995);
        post = "/boards/qna_board/" + moving + "/copy";
        long moved = postId(submitForm(manager, post, post, Map.of("target", other.getCode(), "move", "true")));
        assertThat(balance("qna-asker")).as("held by the moved question").isEqualTo(995);
        assertThat(stored(moved)).containsEntry("EXTRA_NUM_1", 30L);
        } finally {
            jdbcTemplate.update("UPDATE boards SET skin_options = NULL WHERE id = ?", qna.getId());
        }
    }

    /** The column holds a price, say, from the skin the board had before: nobody put it up, so nobody is paid it. */
    @Test
    void anotherSkinsNumberOnAnOldPostIsNoReward() throws Exception {
        var asker = member("qna-asker");
        long id = ask(asker, qna, "예전 장터 글", "");
        long helped = answer(member("qna-helper"), id, "답변");
        jdbcTemplate.update("UPDATE articles SET created_at = ?, extra_num_1 = 5000 WHERE id = ?",
                java.sql.Timestamp.from(java.time.Instant.now().minus(java.time.Duration.ofDays(800))), id);
        balance("qna-helper", 0);
        choose(asker, id, helped);
        assertThat(stored(id)).containsEntry("EXTRA_NUM_2", helped);
        assertThat(balance("qna-helper")).isZero();
    }
}
