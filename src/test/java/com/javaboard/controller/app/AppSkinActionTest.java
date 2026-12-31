package com.javaboard.controller.app;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.board.Board;
import com.javaboard.service.board.skin.JobBoardSkin;
import com.javaboard.service.board.skin.OneLineBoardSkin;
import com.javaboard.service.market.MarketBoardSkin;
import com.javaboard.service.qna.QnaBoardSkin;
import com.javaboard.domain.member.UserGroup;
import com.javaboard.domain.member.UserGroupMember;
import com.javaboard.repository.member.UserGroupMemberRepository;
import com.javaboard.repository.member.UserGroupRepository;
import org.springframework.beans.factory.annotation.Autowired;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * What board skins let members do from the app: the board tells its skin and write fields, the list its marks, the
 * post its state; a Q&A answer is chosen, a trade's status switched, a job closed and lines written on a 한줄 board,
 * each with the web's rules. Usernames start with "appsk-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AppSkinActionTest extends BoardWebTest {

    @Autowired
    private UserGroupRepository userGroups;
    @Autowired
    private UserGroupMemberRepository memberships;

    private String writer;
    private String other;

    @BeforeAll
    void seed() throws Exception {
        members(Map.of("appsk-writer", "앱스킨쓴이", "appsk-other", "앱스킨이웃"));
        var group = openGroup("appsk_group", "앱 스킨 그룹");
        skin(board(group, "appsk_qna", "앱 질문답변", true), QnaBoardSkin.ID);
        skin(board(group, "appsk_market", "앱 장터", true), MarketBoardSkin.ID);
        skin(board(group, "appsk_jobs", "앱 구인", true), JobBoardSkin.ID);
        skin(board(group, "appsk_lines", "앱 한줄", true), OneLineBoardSkin.ID);
        board(group, "appsk_plain", "앱 일반", true);
        writer = appToken("appsk-writer", PASSWORD);
        other = appToken("appsk-other", PASSWORD);
    }

    private void skin(Board board, String skin) {
        jdbcTemplate.update("UPDATE boards SET skin = ? WHERE id = ?", skin, board.getId());
    }

    private long created(HttpResponse<String> response) {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        return ((Number) JsonPath.read(response.body(), "$.id")).longValue();
    }

    private String articles(String board) {
        return "/api/v1/boards/" + board + "/articles";
    }

    @Test
    void aFieldTellsItsUnitAndNote() throws Exception {
        var reward = JsonPath.parse(appCall("GET", "/api/v1/boards/appsk_qna", writer, null).body());
        assertThat((List<String>) reward.read("$.fields[?(@.name == 'reward')].unit")).containsExactly("P");
        assertThat((List<String>) reward.read("$.fields[?(@.name == 'reward')].note")).singleElement().asString()
                .contains("뺀 포인트를 드립니다").contains("\n");
        var deadline = JsonPath.parse(appCall("GET", "/api/v1/boards/appsk_jobs", writer, null).body());
        assertThat((List<String>) deadline.read("$.fields[?(@.name == 'deadline')].unit")).as("none").containsOnlyNulls();
    }

    @Test
    void theAskerChoosesAnAnswer() throws Exception {
        assertThat((String) JsonPath.read(appCall("GET", "/api/v1/boards/appsk_qna", null, null).body(), "$.skin"))
                .isEqualTo("qna");
        long question = created(appCall("POST", articles("appsk_qna"), writer, "{\"title\":\"앱 질문\",\"content\":\"내용\"}"));
        var post = articles("appsk_qna") + "/" + question;
        long answer = created(appCall("POST", post + "/comments", other, "{\"content\":\"앱 답변\"}"));
        assertThat((Object) JsonPath.read(appCall("GET", post, writer, null).body(), "$.skin.question.chosenId")).isNull();
        assertThat((Boolean) JsonPath.read(appCall("GET", post, writer, null).body(), "$.skin.question.asker")).isTrue();

        assertThat(appCall("POST", post + "/answer", null, "{\"commentId\":" + answer + "}").statusCode()).isEqualTo(401);
        assertThat(appCall("POST", post + "/answer", other, "{\"commentId\":" + answer + "}").statusCode())
                .as("only the asker chooses").isNotEqualTo(204);
        assertThat(appCall("POST", post + "/answer", writer, "{}").statusCode()).isEqualTo(400);
        var chosen = appCall("POST", post + "/answer", writer, "{\"commentId\":" + answer + "}");
        assertThat(chosen.statusCode()).as(chosen.body()).isEqualTo(204);
        assertThat(((Number) JsonPath.read(appCall("GET", post, other, null).body(), "$.skin.question.chosenId")).longValue())
                .isEqualTo(answer);
        assertThat(appCall("POST", post + "/answer", writer, "{\"commentId\":" + answer + "}").statusCode())
                .as("once").isEqualTo(409);
        assertThat((Map<String, Object>) JsonPath.read(appCall("GET", articles("appsk_qna"), null, null).body(), "$.badges"))
                .containsKey(String.valueOf(question));
    }

    @Test
    void theSellerSwitchesATradesStatus() throws Exception {
        var info = appCall("GET", "/api/v1/boards/appsk_market", null, null);
        assertThat((String) JsonPath.read(info.body(), "$.skin")).isEqualTo("market");
        long trade = created(appCall("POST", articles("appsk_market"), writer,
                "{\"title\":\"앱 판매 글\",\"content\":\"내용\"}"));
        var post = articles("appsk_market") + "/" + trade;
        assertThat((String) JsonPath.read(appCall("GET", post, writer, null).body(), "$.skin.trade.status")).isEqualTo("SELLING");
        assertThat((Map<?, ?>) JsonPath.read(appCall("GET", articles("appsk_market"), null, null).body(), "$.badges")).isEmpty();

        assertThat(appCall("PUT", post + "/market-status", other, "{\"status\":\"HOLD\"}").statusCode())
                .as("only the seller").isNotEqualTo(204);
        assertThat(appCall("PUT", post + "/market-status", writer, "{}").statusCode()).isEqualTo(400);
        var held = appCall("PUT", post + "/market-status", writer, "{\"status\":\"HOLD\"}");
        assertThat(held.statusCode()).as(held.body()).isEqualTo(204);
        assertThat((String) JsonPath.read(appCall("GET", post, writer, null).body(), "$.skin.trade.status")).isEqualTo("HOLD");
        assertThat((String) JsonPath.read(appCall("GET", articles("appsk_market"), null, null).body(),
                "$.badges['" + trade + "'].text")).isEqualTo("보류");
        assertThat((String) JsonPath.read(appCall("GET", articles("appsk_market"), null, null).body(),
                "$.badges['" + trade + "'].letter")).isEqualTo("보");
        assertThat((Boolean) JsonPath.read(appCall("GET", post, other, null).body(), "$.skin.trade.counted")).isTrue();
        var counts = appCall("GET", post + "/seller-counts", other, null);
        assertThat((Integer) JsonPath.read(counts.body(), "$.held")).as(counts.body()).isEqualTo(1);
        assertThat(appCall("PUT", articles("appsk_plain") + "/1/market-status", writer, "{\"status\":\"HOLD\"}").statusCode())
                .as("another skin's board").isEqualTo(404);
    }

    @Test
    void aClosedTradeIsPutUpAgainAndSortedByState() throws Exception {
        var sellers = userGroups.save(new UserGroup("APPSK_AGAIN", "앱 다시 올리는 이들", null));
        memberships.save(new UserGroupMember(userRepository.findById(Long.valueOf(userId("appsk-other"))).orElseThrow(), sellers));
        jdbcTemplate.update("UPDATE boards SET skin_options = ? WHERE code = 'appsk_market'", "relistGroup=" + sellers.getId());
        try {
            long old = created(appCall("POST", articles("appsk_market"), other, "{\"title\":\"앱 다시 팔 글\",\"content\":\"내용\"}"));
            var relist = articles("appsk_market") + "/" + old + "/relist";
            assertThat(appCall("GET", relist, null, null).statusCode()).isEqualTo(401);
            assertThat((String) JsonPath.read(appCall("GET", articles("appsk_market") + "/" + old, other, null).body(), "$.skin.trade.closingQuestion"))
                    .contains("되돌릴 수 없습니다.");
            appCall("PUT", articles("appsk_market") + "/" + old + "/market-status", other, "{\"status\":\"SOLD\"}");
            var closed = appCall("GET", articles("appsk_market") + "/" + old, other, null).body();
            assertThat((Boolean) JsonPath.read(closed, "$.skin.trade.relist.now")).isTrue();
            assertThat((Boolean) JsonPath.read(closed, "$.skin.trade.counted")).isFalse();
            assertThat((String) JsonPath.read(appCall("GET", relist, other, null).body(), "$.note")).startsWith("지난 글의");
            assertThat(appCall("GET", relist, writer, null).statusCode()).isEqualTo(403);

            long again = created(appCall("POST", relist, other, "{\"title\":\"앱 끌어 올린 글\",\"content\":\"내용\"}"));
            assertThat(appCall("POST", relist, other, "{\"title\":\"또\",\"content\":\"내용\"}").statusCode()).isEqualTo(409);

            assertThat((String) JsonPath.read(appCall("GET", "/api/v1/boards/appsk_market", null, null).body(), "$.openState.key"))
                    .isEqualTo("selling");
            assertThat((List<Integer>) JsonPath.read(appCall("GET", articles("appsk_market") + "?state=selling", null, null).body(),
                    "$.rows[*].id")).contains((int) again).doesNotContain((int) old);

            var board = boardRepository.findByCode("appsk_market").orElseThrow().getId();
            var mine = appCall("GET", "/api/v1/me/articles?board=" + board + "&state=closed", other, null).body();
            assertThat((List<Integer>) JsonPath.read(mine, "$.rows[*].articleId")).containsExactly((int) old);
            assertThat((String) JsonPath.read(mine, "$.rows[0].state.tone")).isEqualTo("OVER");
            assertThat((Boolean) JsonPath.read(mine, "$.rows[0].relist")).as("already put up again").isFalse();
            assertThat((List<String>) JsonPath.read(mine, "$.states[*].label")).containsExactly("판매중", "보류", "끝남");
        } finally {
            jdbcTemplate.update("UPDATE boards SET skin_options = NULL WHERE code = 'appsk_market'");
        }
    }

    @Test
    void theRulesFitWhoeverLooksAndTheListsChecksAreKept() throws Exception {
        var sellers = userGroups.save(new UserGroup("APPSK_SELLERS", "앱 판매자들", null));
        memberships.save(new UserGroupMember(userRepository.findById(Long.valueOf(userId("appsk-other"))).orElseThrow(), sellers));
        int shop = (int) created(appCall("POST", articles("appsk_market"), other, "{\"title\":\"앱 가게 글\",\"content\":\"내용\"}"));
        int person = (int) created(appCall("POST", articles("appsk_market"), writer, "{\"title\":\"앱 개인 글\",\"content\":\"내용\"}"));
        var post = articles("appsk_market") + "/" + shop;
        assertThat((List<String>) JsonPath.read(appCall("GET", post, other, null).body(), "$.skin.trade.rules"))
                .anyMatch(rule -> rule.startsWith("거래 중이면 보류로"));
        assertThat((List<String>) JsonPath.read(appCall("GET", post, writer, null).body(), "$.skin.trade.rules"))
                .anyMatch(rule -> rule.contains("알림을 받습니다")).noneMatch(rule -> rule.startsWith("거래 중이면 보류로"));

        var info = "/api/v1/boards/appsk_market";
        var choice = info + "/list-choice";
        assertThat((Boolean) JsonPath.read(appCall("GET", info, writer, null).body(), "$.sellerFilter")).as("no group").isFalse();
        jdbcTemplate.update("UPDATE boards SET skin_options = ? WHERE code = 'appsk_market'", "relistGroup=" + sellers.getId());
        try {
            assertThat((Boolean) JsonPath.read(appCall("GET", info, writer, null).body(), "$.sellerFilter")).isTrue();
            assertThat((Boolean) JsonPath.read(appCall("GET", post, writer, null).body(), "$.skin.trade.counted")).isFalse();
            assertThat(appCall("GET", post + "/seller-counts", writer, null).statusCode()).as("of the seller group").isEqualTo(404);
            assertThat((List<Integer>) JsonPath.read(appCall("GET", articles("appsk_market") + "?general=true", null, null).body(),
                    "$.rows[*].id")).contains(person).doesNotContain(shop);
            assertThat(appCall("PUT", choice, null, "{\"general\":true}").statusCode()).isEqualTo(401);
            assertThat(appCall("PUT", choice, writer, "{\"state\":\"selling\",\"general\":true}").statusCode()).isEqualTo(204);
            var kept = appCall("GET", info, writer, null).body();
            assertThat((String) JsonPath.read(kept, "$.listChoice.state")).isEqualTo("selling");
            assertThat((Boolean) JsonPath.read(kept, "$.listChoice.general")).isTrue();
            assertThat((Boolean) JsonPath.read(appCall("GET", info, other, null).body(), "$.listChoice.general")).as("their own").isFalse();
            assertThat((List<Integer>) JsonPath.read(appCall("GET", articles("appsk_market"), writer, null).body(), "$.rows[*].id"))
                    .as("the app asks for what is on").contains(person, shop);
        } finally {
            jdbcTemplate.update("DELETE FROM board_list_choices");
            jdbcTemplate.update("UPDATE boards SET skin_options = NULL WHERE code = 'appsk_market'");
        }
    }

    @Test
    void thePosterClosesAJob() throws Exception {
        var info = appCall("GET", "/api/v1/boards/appsk_jobs", null, null);
        assertThat((List<String>) JsonPath.read(info.body(), "$.fields[*].name")).contains("deadline");
        assertThat((List<String>) JsonPath.read(info.body(), "$.fields[?(@.name == 'deadline')].kind")).containsExactly("DATE");
        var deadline = LocalDate.now(ZoneId.of("Asia/Seoul")).plusDays(7);
        long job = created(appCall("POST", articles("appsk_jobs"), writer,
                "{\"title\":\"앱 구인 글\",\"content\":\"내용\",\"extras\":{\"deadline\":\"" + deadline + "\"}}"));
        var post = articles("appsk_jobs") + "/" + job;
        assertThat((Boolean) JsonPath.read(appCall("GET", post, writer, null).body(), "$.skin.job.closed")).isFalse();
        assertThat(appCall("POST", post + "/close", other, null).statusCode()).as("only the poster").isNotEqualTo(204);
        assertThat(appCall("POST", post + "/close", writer, null).statusCode()).isEqualTo(204);
        assertThat((Boolean) JsonPath.read(appCall("GET", post, writer, null).body(), "$.skin.job.closed")).isTrue();
        var closed = appCall("GET", post, other, null);
        assertThat(closed.statusCode()).isEqualTo(403);
        assertThat((String) JsonPath.read(closed.body(), "$.code")).as("not a missing permission").isEqualTo("POST_CLOSED");
        assertThat(appCall("POST", post + "/close", writer, null).statusCode()).as("already closed").isEqualTo(409);
        assertThat((String) JsonPath.read(appCall("GET", articles("appsk_jobs"), null, null).body(),
                "$.badges['" + job + "'].text")).isEqualTo("마감");
    }

    @Test
    void membersWriteAndChangeLines() throws Exception {
        var info = appCall("GET", "/api/v1/boards/appsk_lines", null, null);
        assertThat((String) JsonPath.read(info.body(), "$.skin")).isEqualTo("oneline");
        assertThat((Boolean) JsonPath.read(info.body(), "$.postForm")).isFalse();
        var lines = "/api/v1/boards/appsk_lines/lines";
        assertThat(appCall("POST", lines, null, "{\"text\":\"한 줄\"}").statusCode()).isEqualTo(401);
        assertThat(appCall("POST", lines, writer, "{\"text\":\"  \"}").statusCode()).isEqualTo(409);
        assertThat(appCall("POST", lines, writer, "{\"text\":\"" + "가".repeat(101) + "\"}").statusCode()).isEqualTo(409);
        long line = created(appCall("POST", lines, writer, "{\"text\":\" 앱에서 쓴 한 줄 \"}"));
        assertThat((List<String>) JsonPath.read(appCall("GET", articles("appsk_lines"), null, null).body(), "$.rows[*].title"))
                .containsExactly("앱에서 쓴 한 줄");

        assertThat(appCall("PUT", lines + "/" + line, other, "{\"text\":\"남이 고침\"}").statusCode())
                .as("only the writer").isNotEqualTo(204);
        assertThat(appCall("PUT", lines + "/" + line, writer, "{\"text\":\"고친 한 줄\"}").statusCode()).isEqualTo(204);
        assertThat((List<String>) JsonPath.read(appCall("GET", articles("appsk_lines"), null, null).body(), "$.rows[*].title"))
                .containsExactly("고친 한 줄");
        assertThat(appCall("POST", "/api/v1/boards/appsk_plain/lines", writer, "{\"text\":\"한 줄\"}").statusCode())
                .as("a board with post pages").isEqualTo(404);
    }
}
