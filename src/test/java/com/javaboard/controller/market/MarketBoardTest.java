package com.javaboard.controller.market;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardGroup;
import com.javaboard.domain.point.BoardPointSettings;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.repository.point.BoardPointSettingsRepository;
import com.javaboard.service.market.MarketBoardSkin;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 중고장터 (skin "market"): the seller (or a board manager) holds a trade, puts it back on sale and closes it (완료,
 * 미판매) for good; a closed trade turns secret and only its seller, the board's managers and those who commented see
 * it; closing gives back the board's share of the 100 points writing cost, once; an edit keeps it secret and deleting
 * it takes the refund back. Usernames start with "mkt-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class MarketBoardTest extends BoardWebTest {

    private static final String LIST = "/boards/mkt_market";

    @Autowired
    private BoardPointSettingsRepository boardPointSettings;

    private Board market;

    @BeforeAll
    void seed() {
        members(Map.of("mkt-seller", "중고판매자", "mkt-buyer", "중고구매자", "mkt-other", "중고구경꾼", "mkt-manager", "중고지기"));
        BoardGroup group = openGroup("mkt_group", "장터 그룹");
        market = board(group, "mkt_market", "중고장터", true);
        jdbcTemplate.update("UPDATE boards SET skin = ? WHERE id = ?", MarketBoardSkin.ID, market.getId());
        allow("BOARD", market.getId(), AclPermission.MANAGE, AclSubjectType.USER, userId("mkt-manager"));
        grantDefaults("BOARD", market.getId());
        var pointRules = new BoardPointSettings(market.getId());
        pointRules.change(true, -100, 0, 0, 0, 0, 0);
        boardPointSettings.save(pointRules);
        points(true);
    }

    @AfterEach
    void defaults() {
        points(true);
        jdbcTemplate.update("UPDATE boards SET skin_options = NULL, secret_mode = 'OFF' WHERE id = ?", market.getId());
    }

    @AfterAll
    void pointsOff() {
        points(false);
    }

    private void points(boolean on) {
        jdbcTemplate.update("UPDATE site_settings SET setting_value = ? WHERE setting_key = 'point.enabled'", String.valueOf(on));
    }

    private void balance(String username, long points) {
        jdbcTemplate.update("UPDATE users SET points = ? WHERE username = ?", points, username);
    }

    private long balance(String username) {
        return jdbcTemplate.queryForObject("SELECT points FROM users WHERE username = ?", Long.class, username);
    }

    private Map<String, Object> stored(long id) {
        return jdbcTemplate.queryForMap("SELECT extra_1, is_secret FROM articles WHERE id = ?", id);
    }

    private static String post(long id) {
        return LIST + "/" + id;
    }

    private HttpResponse<String> status(HttpClient client, long id, String status) throws Exception {
        return submitForm(client, post(id), post(id) + "/market-status", Map.of("status", status));
    }

    private void comment(HttpClient client, long id) throws Exception {
        assertThat(location(submitForm(client, post(id), post(id) + "/comments", Map.of("content", "구매 원해요"))))
                .startsWith(post(id) + "?c=");
    }

    @Test
    void aTradeIsHeldReopenedAndClosedForGood() throws Exception {
        var seller = member("mkt-seller");
        balance("mkt-seller", 1000);
        long id = write(seller, market, "자전거 팝니다", "상태 좋아요");
        assertThat(balance("mkt-seller")).isEqualTo(900);
        var buyer = member("mkt-buyer");
        comment(buyer, id);
        var other = member("mkt-other");

        assertThat(page(seller, post(id))).contains("market-status", "판매중", "market-sold", "market-hold", "market-unsold",
                "글쓰기 포인트 중 50점을 돌려받습니다.");
        assertThat(page(other, post(id))).contains("market-status").doesNotContain("market-sold");

        assertThat(location(status(seller, id, "HOLD"))).isEqualTo(post(id));
        assertThat(stored(id)).containsEntry("EXTRA_1", "HOLD").containsEntry("IS_SECRET", false);
        assertThat(page(other, LIST)).contains("보류");
        assertThat(page(seller, post(id))).contains("hover:bg-amber-50\">판매중</button>");
        status(seller, id, "SELLING");
        assertThat(stored(id)).containsEntry("EXTRA_1", "SELLING");

        status(seller, id, "SOLD");
        assertThat(stored(id)).containsEntry("EXTRA_1", "SOLD").containsEntry("IS_SECRET", true);
        assertThat(balance("mkt-seller")).isEqualTo(950);
        assertThat(lastAudit("MARKET_STATUS_CHANGE")).containsEntry("TARGET_ID", String.valueOf(id))
                .extractingByKey("DETAIL").asString().endsWith("board=mkt_market, from=SELLING, status=SOLD, refund=50");
        assertThat(page(other, LIST)).contains("완료", "자전거 팝니다");

        assertThat(page(buyer, post(id))).contains("상태 좋아요").doesNotContain("market-sold");
        assertThat(get(other, post(id)).statusCode()).isEqualTo(403);
        assertThat(get(browser(), post(id)).statusCode()).isNotEqualTo(200);
        assertThat(page(member("mkt-manager"), post(id))).contains("상태 좋아요");
        comment(buyer, id);

        status(seller, id, "SELLING");
        assertThat(page(seller, post(id))).contains("거래가 끝난 글은 상태를 바꿀 수 없습니다.");
        status(seller, id, "UNSOLD");
        assertThat(stored(id)).containsEntry("EXTRA_1", "SOLD");
        assertThat(balance("mkt-seller")).isEqualTo(950);
    }

    @Test
    void onlyTheSellerOrAManagerChangesATradeAndTheBoardSetsTheRefund() throws Exception {
        var seller = member("mkt-seller");
        balance("mkt-seller", 1000);
        jdbcTemplate.update("UPDATE boards SET skin_options = ? WHERE id = ?",
                MarketBoardSkin.REFUND_PERCENT + "=30", market.getId());
        long id = write(seller, market, "책 팝니다", "전공책");
        assertThat(status(member("mkt-other"), id, "SOLD").statusCode()).isEqualTo(403);
        assertThat(stored(id)).containsEntry("EXTRA_1", null);

        status(member("mkt-manager"), id, "UNSOLD");
        assertThat(stored(id)).containsEntry("EXTRA_1", "UNSOLD").containsEntry("IS_SECRET", true);
        assertThat(balance("mkt-seller")).isEqualTo(930);
        assertThat(page(seller, post(id))).contains("미판매", "전공책");

        points(false);
        long free = write(seller, market, "무료 나눔", "가져가세요");
        assertThat(page(seller, post(free))).doesNotContain("돌려받습니다");
        long before = balance("mkt-seller");
        status(seller, free, "SOLD");
        assertThat(balance("mkt-seller")).isEqualTo(before);
    }

    @Test
    void aClosedTradeStaysSecretWhenEditedAndDeletingTakesTheRefundBack() throws Exception {
        jdbcTemplate.update("UPDATE boards SET secret_mode = 'OPTIONAL' WHERE id = ?", market.getId());
        var seller = member("mkt-seller");
        balance("mkt-seller", 1000);
        long id = write(seller, market, "의자 팝니다", "튼튼해요");
        status(seller, id, "SOLD");
        assertThat(balance("mkt-seller")).isEqualTo(950);

        var edit = post(id) + "/edit";
        assertThat(location(submitForm(seller, edit, edit, fields("의자 팔렸어요", "감사합니다", false)))).isEqualTo(post(id));
        assertThat(stored(id)).containsEntry("IS_SECRET", true).containsEntry("EXTRA_1", "SOLD");

        assertThat(location(submitForm(seller, post(id), post(id) + "/delete", Map.of()))).isEqualTo(LIST + "?deleted");
        assertThat(balance("mkt-seller")).isEqualTo(1000);
    }

    @Test
    void otherBoardsHaveNoTradeStatus() throws Exception {
        var plain = board(groupRepository.findAll().stream().filter(g -> g.getCode().equals("mkt_group")).findFirst()
                .orElseThrow(), "mkt_plain", "일반", true);
        grantDefaults("BOARD", plain.getId());
        var seller = member("mkt-seller");
        long id = write(seller, plain, "일반 글", "내용");
        var path = "/boards/mkt_plain/" + id;
        assertThat(page(seller, path)).doesNotContain("market-status");
        assertThat(submitForm(seller, path, path + "/market-status", Map.of("status", "SOLD")).statusCode()).isEqualTo(404);
    }
}
