package com.javaboard.controller.answer;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.service.ai.AiChat;
import com.javaboard.service.answer.AnswerSettings;
import com.javaboard.service.board.BoardDirectory;
import com.javaboard.service.market.MarketBoardSkin;
import com.javaboard.domain.member.UserGroup;
import com.javaboard.domain.member.UserGroupMember;
import com.javaboard.repository.member.UserGroupMemberRepository;
import com.javaboard.repository.member.UserGroupRepository;
import com.javaboard.service.mcp.McpHiddenMembers;
import com.javaboard.service.settings.DisplayTime;
import com.jayway.jsonpath.DocumentContext;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.json.JsonMapper;

import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * "AI 답 보기" over a searched list: offered where the board says so and to whom it says, the AI reads only posts this member
 * may open, and what it says is shown only with the posts it comes from. Usernames start with "lans-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ListAnswerWebTest extends BoardWebTest {

    private static final String LIST = "/boards/lans_market";
    private static final String BUTTON = "AI 답 보기</button>";

    @MockitoBean
    private AiChat ai;

    @Autowired
    private DisplayTime displayTime;

    @Autowired
    private McpHiddenMembers hiddenMembers;

    @Autowired
    private UserGroupRepository userGroups;

    @Autowired
    private UserGroupMemberRepository memberships;

    @Autowired
    private BoardDirectory directory;

    private Board market;
    private long open;
    private long secret;
    private long unseen;
    private int words;

    @BeforeAll
    void seed() throws Exception {
        members(Map.of("lans-seller", "답판매자", "lans-reader", "답구경꾼", "lans-shy", "답숨은이", "lans-shop", "답가게", "lans-boss", "답관리자"));
        members().appoint("lans-boss", AdminRole.ADMIN);
        members().admin("lans-admin", PASSWORD, AdminRole.SUPER_ADMIN);
        market = board(openGroup("lans_group", "답 그룹"), "lans_market", "답 장터", true);
        grantDefaults("BOARD", market.getId());
        jdbcTemplate.update("UPDATE boards SET skin = ? WHERE id = ?", MarketBoardSkin.ID, market.getId());
        var seller = member("lans-seller");
        open = write(seller, market, "그래픽카드 <b>팝니다</b>", "삼십만원, 연락 010-1234-5678");
        secret = write(seller, market, "그래픽카드 비밀 거래", "비밀내용");
        unseen = write(member("lans-shy"), market, "그래픽카드 숨은 거래", "숨은내용");
        jdbcTemplate.update("UPDATE articles SET is_secret = TRUE WHERE id = ?", secret);
        jdbcTemplate.update("UPDATE articles SET created_at = TIMESTAMP '2024-10-28 12:00:00' WHERE id = ?", open);
        hiddenMembers.choose(Long.valueOf(userId("lans-shy")), true);
    }

    @BeforeEach
    void ready() {
        offered("MEMBERS");
        siteSettings().put(AnswerSettings.MEMBER_KEY, 5);
        siteSettings().put(AnswerSettings.SITE_KEY, 300);
        jdbcTemplate.update("DELETE FROM answer_uses");
        when(ai.configured(any())).thenReturn(true);
        // Another price each time: an answer to the same posts is kept for a while.
        jdbcTemplate.update("UPDATE articles SET content = ? WHERE id = ?", "삼십만원, 연락 010-1234-5678 판 " + ++words, open);
        says("{\"sentences\":[{\"text\":\"삼십만원입니다.\",\"posts\":[1]},{\"text\":\"근거 없는 말\",\"posts\":[9]}]}");
        clearInvocations(ai);
    }

    private void offered(String to) {
        assertThat(chosen(to).statusCode()).isEqualTo(204);
    }

    private HttpResponse<String> chosen(String to) {
        try {
            return sendJson("PUT", "/api/admin/ai-answers/boards", "lans-admin", PASSWORD, "{\"boards\":{\"" + market.getId() + "\":\"" + to + "\"}}");
        } catch (java.io.IOException | InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }

    private void says(String json) {
        when(ai.ask(any(), any(), anyString(), anyInt())).thenReturn(JsonMapper.builder().build().readTree(json));
    }

    private HttpResponse<String> press(HttpClient client) throws Exception {
        return submitInPlace(client, "/boards/lans_market/write", LIST + "/answer?q=" + encoded("그래픽카드"), Map.of());
    }

    private static String encoded(String text) {
        return URLEncoder.encode(text, StandardCharsets.UTF_8);
    }

    private DocumentContext answer(HttpClient client) throws Exception {
        var response = press(client);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        return JsonPath.parse(response.body());
    }

    private String searched(HttpClient client) throws Exception {
        return page(client, LIST + "?q=" + encoded("그래픽카드"));
    }

    @Test
    void theButtonStandsOverASearchForThoseTheBoardNames() throws Exception {
        var reader = member("lans-reader");
        assertThat(searched(reader)).contains(BUTTON).contains("사기 전에 판매글을 확인하세요");
        assertThat(page(reader, LIST)).as("no search").doesNotContain(BUTTON);
        assertThat(page(reader, LIST + "?q=" + encoded("없는말없는말"))).as("nothing found").doesNotContain(BUTTON);
        assertThat(searched(browser())).as("a visitor").doesNotContain(BUTTON);

        offered("ADMINS");
        assertThat(searched(reader)).doesNotContain(BUTTON);
        assertThat(press(reader).statusCode()).isEqualTo(404);
        assertThat(searched(member("lans-boss"))).contains(BUTTON);

        offered("OFF");
        assertThat(searched(member("lans-boss"))).doesNotContain(BUTTON);
        verify(ai, never()).ask(any(), any(), anyString(), anyInt());
    }

    @Test
    void theAiReadsOnlyWhatMayBeReadAndSaysNothingWithoutAPost() throws Exception {
        var answer = answer(member("lans-reader"));
        var question = ArgumentCaptor.forClass(String.class);
        verify(ai).ask(any(), any(), question.capture(), anyInt());
        assertThat(question.getValue()).contains("팝니다", "삼십만원", "(전화번호)")
                .contains("쓴 날: 2024-10-28\n", "오늘: " + displayTime.today() + "\n")
                .doesNotContain("010-1234", "답판매자", "비밀", "숨은");
        assertThat(answer.read("$.scope", String.class)).isEqualTo("검색에 나온 글 가운데 1개를 읽음");
        assertThat(answer.read("$.sentences[*].text", List.class)).isEqualTo(List.of("삼십만원입니다."));
        assertThat(answer.read("$.sources[*].address", List.class)).isEqualTo(List.of(LIST + "/" + open));
        assertThat(answer.read("$.left", Integer.class)).isEqualTo(4);
    }

    /** 마이페이지 "내 글을 AI에게 보이지 않기" holds whoever asks. */
    @Test
    void aMemberWhoKeepsTheirWritingFromAiIsNotReadEvenForThemselves() throws Exception {
        var shy = member("lans-shy");
        assertThat(searched(shy)).contains("그래픽카드 숨은 거래");
        answer(shy);
        long id = Long.parseLong(userId("lans-shy"));
        hiddenMembers.choose(id, false);
        try {
            answer(shy);
        } finally {
            hiddenMembers.choose(id, true);
        }
        var questions = ArgumentCaptor.forClass(String.class);
        verify(ai, times(2)).ask(any(), any(), questions.capture(), anyInt());
        assertThat(questions.getAllValues().getFirst()).contains("삼십만원").doesNotContain("숨은내용");
        assertThat(questions.getAllValues().getLast()).contains("삼십만원", "숨은내용");
    }

    /** A board made one of questions, or closed, after it was chosen stays on the screen to be turned off. */
    @Test
    void aBoardThatIsNoLongerOfferedCanStillBeTurnedOff() throws Exception {
        var admin = browser();
        login(admin, "lans-admin", PASSWORD);
        for (var change : List.of("list_scope = 'OWN', secret_mode = 'ALWAYS'", "is_active = FALSE")) {
            offered("MEMBERS");
            changed(change);
            try {
                assertThat(page(admin, "/admin/ai-answers")).as(change).contains("답 장터");
                assertThat(chosen("OFF").statusCode()).as(change).isEqualTo(204);
                assertThat(page(admin, "/admin/ai-answers")).as(change).doesNotContain("답 장터");
                assertThat(chosen("MEMBERS").statusCode()).as(change).isEqualTo(400);
            } finally {
                changed("list_scope = 'ALL', secret_mode = 'OFF', is_active = TRUE");
            }
        }
    }

    @Test
    void theQuestionsOfMembersAreNotTriedOnAnAi() throws Exception {
        changed("list_scope = 'OWN', secret_mode = 'ALWAYS'");
        try {
            var tried = sendJson("POST", "/api/admin/ai-answers/try", "lans-admin", PASSWORD, "{\"boardId\":" + market.getId() + ",\"query\":\"그래픽카드\"}");
            assertThat(tried.statusCode()).isEqualTo(400);
            assertThat(tried.body()).contains("AI에게 보내지 않습니다");
        } finally {
            changed("list_scope = 'ALL', secret_mode = 'OFF'");
        }
        verify(ai, never()).ask(any(), any(), anyString(), anyInt());
    }

    private void changed(String columns) {
        jdbcTemplate.update("UPDATE boards SET " + columns + " WHERE id = ?", market.getId());
        directory.forget();
    }

    @Test
    void theSameQuestionIsAnsweredOnceAndCountsOnce() throws Exception {
        var reader = member("lans-reader");
        answer(reader);
        assertThat(answer(reader).read("$.left", Integer.class)).isEqualTo(4);
        verify(ai, times(1)).ask(any(), any(), anyString(), anyInt());
    }

    @Test
    void aMembersDayEnds() throws Exception {
        siteSettings().put(AnswerSettings.MEMBER_KEY, 1);
        var reader = member("lans-reader");
        answer(reader);
        jdbcTemplate.update("UPDATE articles SET content = '새 값' WHERE id = ?", open);
        assertThat(answer(reader).read("$.problem", String.class)).contains("오늘 볼 수 있는 답을 모두");
        verify(ai, times(1)).ask(any(), any(), anyString(), anyInt());
    }

    @Test
    void anAnswerThatFailedIsNotCounted() throws Exception {
        when(ai.ask(any(), any(), anyString(), anyInt())).thenThrow(mock(AiChat.Unavailable.class));
        var answer = answer(member("lans-reader"));
        assertThat(answer.read("$.problem", String.class)).contains("잠시 뒤 다시");
        assertThat(answer.read("$.left", Integer.class)).isEqualTo(5);
    }

    /** "일반판매" kept on leaves the sellers' posts out of what the AI reads, though the address says nothing of it. */
    @Test
    void theCheckButtonsAMemberLeftOnHoldForTheAnswerToo() throws Exception {
        var sellers = userGroups.save(new UserGroup("LANS_SHOPS", "답 가게들", null));
        memberships.save(new UserGroupMember(userRepository.findById(Long.valueOf(userId("lans-shop"))).orElseThrow(), sellers));
        jdbcTemplate.update("UPDATE boards SET skin_options = ? WHERE id = ?", "relistGroup=" + sellers.getId(), market.getId());
        long shops = write(member("lans-shop"), market, "그래픽카드 가게 재고", "가게내용");
        try {
            var reader = member("lans-reader");
            answer(reader);
            submitForm(reader, LIST, LIST + "/list-choice", Map.of("general", "true"));
            assertThat(answer(reader).read("$.scope", String.class)).startsWith("일반판매 글");
            var questions = ArgumentCaptor.forClass(String.class);
            verify(ai, times(2)).ask(any(), any(), questions.capture(), anyInt());
            assertThat(questions.getAllValues().getFirst()).contains("가게내용", "삼십만원");
            assertThat(questions.getAllValues().getLast()).contains("삼십만원").doesNotContain("가게내용");
        } finally {
            submitForm(member("lans-reader"), LIST, LIST + "/list-choice", Map.of());
            jdbcTemplate.update("UPDATE boards SET skin_options = NULL WHERE id = ?", market.getId());
            jdbcTemplate.update("DELETE FROM articles WHERE id = ?", shops);
        }
    }

    @Test
    void administratorsTryASearch() throws Exception {
        var model = new com.javaboard.service.ai.AiModels.Model("claude", "m1", java.math.BigDecimal.ONE, java.math.BigDecimal.TEN);
        when(ai.ready()).thenReturn(List.of(model));
        when(ai.askOne(any(), anyString(), anyString(), anyInt())).thenReturn(new com.javaboard.service.ai.AiAnswer(JsonMapper.builder().build()
                .readTree("{\"sentences\":[{\"text\":\"한 장 있습니다.\",\"posts\":[1]}]}"), 100, 20, null));
        var tried = JsonPath.parse(sendJson("POST", "/api/admin/ai-answers/try", "lans-admin", PASSWORD,
                "{\"boardId\":" + market.getId() + ",\"query\":\"그래픽카드\"}").body());
        assertThat(tried.read("$.found[*].how", List.class)).isEqualTo(List.of("낱말"));
        assertThat(tried.read("$.answers[0].sentences[0].sources", List.class)).isEqualTo(List.of(1));
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM answer_uses", Integer.class)).as("nobody's answer of the day").isZero();
        assertThat(sendJson("POST", "/api/admin/ai-answers/try", "lans-admin", PASSWORD, "{\"boardId\":" + market.getId() + "}").statusCode()).isEqualTo(400);
    }

    @Test
    void theScreenShowsAndKeepsWhatIsChosen() throws Exception {
        offered("ADMINS");
        assertThat(lastAudit("AI_ANSWER_BOARD_UPDATE")).containsEntry("TARGET_ID", String.valueOf(market.getId())).hasEntrySatisfying("DETAIL", detail -> assertThat(detail.toString()).contains("audience=ADMINS"));
        assertThat(sendJson("PUT", "/api/admin/ai-answers/settings", "lans-admin", PASSWORD, "{\"ai_answer.member_daily_limit\":\"7\",\"ai_answer.daily_limit\":\"400\"}").statusCode()).isEqualTo(204);
        assertThat(sendJson("PUT", "/api/admin/ai-answers/settings", "lans-admin", PASSWORD, "{\"ai_answer.member_daily_limit\":\"0\"}").statusCode()).isEqualTo(400);
        assertThat(sendJson("PUT", "/api/admin/ai-answers/boards", "lans-admin", PASSWORD, "{\"boards\":{\"999999\":\"ADMINS\"}}").statusCode()).isEqualTo(400);
        var admin = browser();
        login(admin, "lans-admin", PASSWORD);
        var screen = page(admin, "/admin/ai-answers");
        assertThat(screen).contains("답 장터", "value=\"7\"", "value=\"400\"", "설치 안 됨");
    }
}
