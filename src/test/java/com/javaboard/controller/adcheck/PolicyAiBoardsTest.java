package com.javaboard.controller.adcheck;

import com.javaboard.domain.answer.AnswerBoard;
import com.javaboard.domain.answer.ListAnswers;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.repository.answer.AnswerBoardRepository;
import com.javaboard.service.board.BoardDirectory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * "지금 AI를 쓰는 게시판" under the privacy policy: the boards whose posts go to an AI now, and never the name of one the
 * reader may not see. Usernames start with "polai-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PolicyAiBoardsTest extends AdCheckTestSupport {

    private static final String MORE = "로그인하면 회원만 보는 게시판까지 나옵니다.";

    @Autowired
    private AnswerBoardRepository answerBoards;
    @Autowired
    private BoardDirectory directory;

    private Board open;
    private AnswerBoard answered;

    @BeforeAll
    void seed() {
        members(Map.of("polai-member", "방침읽음"));
        var group = openGroup("polai_group", "방침 그룹");
        open = seen(board(group, "polai_open", "방침 모두", true), "1");
        seen(board(group, "polai_members", "방침 회원만", true), "2");
        seen(board(group, "polai_staff", "방침 운영진", true), "9");
        seen(board(group, "polai_closed", "방침 닫음", false), "1");
        seen(board(group, "polai_off", "방침 안 씀", true), "1");
        find("polai_open", "polai_members", "polai_staff", "polai_closed");
        answered = answerBoards.save(new AnswerBoard(open.getId(), ListAnswers.ADMINS));
    }

    private Board seen(Board board, String level) {
        allow("BOARD", board.getId(), AclPermission.LIST, AclSubjectType.LEVEL, level);
        return board;
    }

    private void find(String... codes) {
        for (var code : codes) {
            jdbcTemplate.update("UPDATE boards SET find_ads = TRUE WHERE code = ?", code);
        }
        directory.forget();
    }

    @AfterAll
    void turnOff() {
        answerBoards.delete(answered);
        jdbcTemplate.update("UPDATE boards SET find_ads = FALSE WHERE code LIKE 'polai%'");
        directory.forget();
    }

    private static String part(String html) {
        int start = html.indexOf("policy-ai-boards");
        return start < 0 ? "" : html.substring(start, html.indexOf("</section>", start));
    }

    @Test
    void onlyBoardsTheReaderMaySeeAreNamed() throws Exception {
        var visitor = part(page(browser(), "/legal/privacy"));
        assertThat(visitor).contains("지금 AI를 쓰는 게시판", "광고 글 찾기", "AI 답 보기", "방침 모두", MORE)
                .doesNotContain("방침 회원만", "방침 운영진", "방침 닫음", "방침 안 씀");

        var member = part(page(member("polai-member"), "/legal/privacy"));
        assertThat(member).contains("방침 모두", "방침 회원만").doesNotContain("방침 운영진", "방침 닫음", "방침 안 씀", MORE);
    }

    @Test
    void itIsAlsoInTheSignUpPopupAndOnlyUnderThePrivacyPolicy() throws Exception {
        assertThat(part(page(browser(), "/register"))).contains("방침 모두").doesNotContain("방침 회원만", "방침 운영진");
        assertThat(page(browser(), "/legal/terms")).doesNotContain("policy-ai-boards");
    }

    @Test
    void nothingIsShownWhileNoAiCanBeAsked() throws Exception {
        when(ai.configured(any())).thenReturn(false);
        assertThat(page(browser(), "/legal/privacy")).contains("개인정보처리방침").doesNotContain("policy-ai-boards");
    }

    /** User decision 2027-01-01: what is off has no line, and with everything off not even the heading is there. */
    @Test
    void aFeatureThatIsOffHasNoLine() throws Exception {
        answerBoards.delete(answered);
        try {
            assertThat(part(page(browser(), "/legal/privacy"))).contains("광고 글 찾기").doesNotContain("AI 답 보기");
        } finally {
            answered = answerBoards.save(new AnswerBoard(open.getId(), ListAnswers.ADMINS));
        }
        var on = jdbcTemplate.queryForList("SELECT code FROM boards WHERE find_ads = TRUE", String.class);
        jdbcTemplate.update("UPDATE boards SET find_ads = FALSE");
        directory.forget();
        try {
            assertThat(part(page(browser(), "/legal/privacy"))).contains("AI 답 보기").doesNotContain("광고 글 찾기");
            answerBoards.delete(answered);
            assertThat(page(browser(), "/legal/privacy")).doesNotContain("policy-ai-boards", "지금 AI를 쓰는 게시판");
        } finally {
            answered = answerBoards.save(new AnswerBoard(open.getId(), ListAnswers.ADMINS));
            find(on.toArray(String[]::new));
        }
    }
}
