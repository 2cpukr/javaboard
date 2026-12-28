package com.javaboard.controller.site;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardGroup;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.service.block.LlmsTxt;
import com.javaboard.service.block.UserAgentRules;
import com.javaboard.service.board.BoardDirectory;
import com.javaboard.service.settings.GeneralSiteSettings;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;

import java.util.List;
import java.util.Map;

import static com.javaboard.support.TextOrder.inOrder;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * /llms.txt names the site and the boards a visitor sees, whoever asks: never a members' board, a closed one or one
 * administrators closed to AI. Usernames start with "llms-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class LlmsTxtSecurityTest extends BoardWebTest {

    @Autowired
    private BoardDirectory directory;

    @Autowired
    private LlmsTxt llmsTxt;

    @BeforeAll
    void seed() {
        siteSettings().keep(LlmsTxt.KEY, UserAgentRules.RULES_KEY, GeneralSiteSettings.TITLE_KEY);
        members(Map.of("llms-member", "엘엘회원"));
        var open = openGroup("llms_group", "소개 그룹");
        board(open, "llms_open", "열린 [자유] 게시판", true);
        board(open, "llms_off", "닫은 게시판", false);
        var noAi = board(open, "llms_no_ai", "AI에 닫은 게시판", true);
        transactionTemplate.executeWithoutResult(status ->
                entityManager.find(Board.class, noAi.getId()).changeMcpOpen(false));
        var closed = groupRepository.save(new BoardGroup("llms_members", "회원끼리 그룹", 0, true));
        var members = board(closed, "llms_only", "회원끼리 게시판", true);
        allow("BOARD", members.getId(), AclPermission.LIST, AclSubjectType.LEVEL, "2");
        allow("BOARD", members.getId(), AclPermission.READ, AclSubjectType.LEVEL, "2");
        directory.forget();
    }

    @Test
    void itNamesTheSiteAndOnlyTheBoardsAVisitorSees() throws Exception {
        siteSettings().set(LlmsTxt.KEY, llmsTxt.siteSettings().getFirst().defaultValue());
        siteSettings().set(GeneralSiteSettings.TITLE_KEY, "소개 {게시판 목록}\n사이트");
        var member = member("llms-member");
        assertThat(get(member, "/").body()).contains("llms_only");
        for (var reader : List.of(browser(), member)) {
            var shown = get(reader, "/llms.txt");
            assertThat(shown.statusCode()).isEqualTo(200);
            assertThat(shown.headers().firstValue(HttpHeaders.CONTENT_TYPE).orElseThrow()).startsWith("text/plain");
            assertThat(shown.body()).startsWith("# 소개 {게시판 목록} 사이트\n\n> ")
                    .satisfies(inOrder("## 소개 그룹\n\n", "- [열린 \\[자유\\] 게시판](http://localhost:" + port + "/boards/llms_open)\n"))
                    .doesNotContain("llms_only", "회원끼리", "llms_off", "llms_no_ai", "AI에 닫은");
        }
    }

    @Test
    void administratorsWriteTheirOwnOrNone() throws Exception {
        siteSettings().set(LlmsTxt.KEY, "# 우리 사이트\n\n직접 쓴 소개");
        assertThat(get(browser(), "/llms.txt").body()).isEqualTo("# 우리 사이트\n\n직접 쓴 소개\n");
        siteSettings().set(LlmsTxt.KEY, "");
        assertThat(get(browser(), "/llms.txt").statusCode()).isEqualTo(404);
    }

    @Test
    void aRobotAdministratorsBlockedDoesNotReadIt() throws Exception {
        siteSettings().set(UserAgentRules.RULES_KEY, "llms-robot");
        assertThat(send(htmlRequest("/llms.txt").setHeader(HttpHeaders.USER_AGENT, "Llms-Robot/1.0").GET()).statusCode())
                .isEqualTo(403);
    }
}
