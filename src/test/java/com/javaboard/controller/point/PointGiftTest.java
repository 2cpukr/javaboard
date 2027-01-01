package com.javaboard.controller.point;

import com.javaboard.domain.point.PointEntryType;
import com.javaboard.domain.point.PointReason;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.message.MessageBlockService;
import com.javaboard.service.point.PointChange;
import com.javaboard.service.point.PointLedger;
import com.javaboard.service.point.gift.PointGiftService;
import com.javaboard.support.InParallel;
import com.javaboard.support.WebIntegrationTest;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

import java.net.http.HttpClient;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 포인트 선물하기: only while gifting and the point system are on; the giver pays the gift and the fee (and a message's
 * cost when one goes along), the receiver gets the gift and a notification; the amount's range, the limit of gifts in
 * a number of days, oneself, blocks and too few points are refused on the form; the app does the same; gifts received
 * are not counted as earned in the rankings. Usernames start with "pg-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PointGiftTest extends WebIntegrationTest {

    private static final String PASSWORD = "Gift!pass123";
    private static final String GIFT = "/my/points/gift";

    @Autowired
    private PointLedger ledger;

    @Autowired
    private TransactionTemplate transactions;

    @Autowired
    private MessageBlockService blocks;

    @Autowired
    private PointGiftService gifts;

    private int next;

    @BeforeAll
    void seed() {
        members().members(PASSWORD, Map.of("pg-give", "선물주는이", "pg-take", "선물받는이", "pg-limit", "선물한도",
                "pg-poor", "선물가난", "pg-block", "선물차단", "pg-app", "선물앱", "pg-msg", "선물쪽지", "pg-rush", "선물동시",
                "pg-swap", "선물맞교환"));
        siteSettings().set("point.enabled", "true");
        siteSettings().set("point.gift_enabled", "true");
    }

    @BeforeEach
    void defaults() {
        siteSettings().set("point.gift_fee_percent", "10");
        siteSettings().set("point.gift_limit_days", "3");
        siteSettings().set("point.gift_limit_count", "0");
        siteSettings().set("point.gift_min", "1000");
        siteSettings().set("point.gift_max", "50000");
        siteSettings().set("point.message_send", "1");
        siteSettings().set("point.login", "0");
        siteSettings().set("point.gift_enabled", "true");
        siteSettings().set("point.enabled", "true");
    }

    private void give(String username, long points) {
        transactions.executeWithoutResult(status -> ledger.apply(new PointChange(members().id(username),
                PointEntryType.ADJUST, points, PointReason.ADMIN_GRANT, "test-" + next++, null, "테스트", false, false)));
    }

    private long points(String username) {
        return jdbcTemplate.queryForObject("SELECT points FROM users WHERE username = ?", Long.class, username);
    }

    private HttpClient signedIn(String username) throws Exception {
        var client = browser();
        loginMember(client, username, PASSWORD);
        return client;
    }

    private java.net.http.HttpResponse<String> gift(HttpClient client, String nickname, long points, String message)
            throws Exception {
        var fields = new LinkedHashMap<String, Object>();
        fields.put("nickname", nickname);
        fields.put("points", points);
        if (message != null) {
            fields.put("message", message);
        }
        return submitForm(client, GIFT, GIFT, fields);
    }

    @Test
    void theGiverPaysTheGiftAndItsFeeAndTheReceiverGetsTheGiftAndANotification() throws Exception {
        give("pg-give", 20_000);
        long receiverBefore = points("pg-take");
        var client = signedIn("pg-give");
        var form = get(client, GIFT + "?to=" + java.net.URLEncoder.encode("선물받는이", java.nio.charset.StandardCharsets.UTF_8));
        assertThat(form.body()).contains("value=\"선물받는이\"", "1,000~50,000점", "수수료는 선물하는 사람이 더 냅니다.", "20,000점");

        var sent = gift(client, "선물받는이", 10_000, null);
        assertThat(sent.statusCode()).isEqualTo(302);
        assertThat(location(sent)).isEqualTo("/my/points");
        assertThat(get(client, "/my/points").body()).contains("선물받는이님에게 10,000점을 선물했습니다.");
        assertThat(points("pg-give")).isEqualTo(9_000);
        assertThat(points("pg-take")).isEqualTo(receiverBefore + 10_000);
        assertThat(jdbcTemplate.queryForObject("SELECT description FROM point_histories WHERE user_id = ? "
                + "AND ref_action = 'GIFT_SEND'", String.class, members().id("pg-give")))
                .isEqualTo("포인트 선물 → 선물받는이 (수수료 1,000점)");
        assertThat(jdbcTemplate.queryForObject("SELECT description FROM point_histories WHERE user_id = ? "
                + "AND ref_action = 'GIFT_RECEIVE' AND ref_id = ?", String.class, members().id("pg-take"),
                String.valueOf(members().id("pg-give"))))
                .isEqualTo("포인트 선물 ← 선물주는이");
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM notifications WHERE user_id = ? "
                + "AND notification_type = 'POINT_GIFT' AND actor_id = ?", Long.class,
                members().id("pg-take"), members().id("pg-give"))).isEqualTo(1);
        assertThat(lastAudit("POINT_GIFT").get("detail").toString()).endsWith("points=10000,fee=1000");
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM messages WHERE sender_id = ?", Long.class,
                members().id("pg-give"))).isZero();
    }

    @Test
    void aMessageGoesAsAMessageFromTheGiverAndItsCostIsNeededToo() throws Exception {
        siteSettings().set("point.message_send", "-5");
        give("pg-msg", 1_100);
        var client = signedIn("pg-msg");
        var refused = gift(client, "선물받는이", 1_000, "고마워요");
        assertThat(refused.statusCode()).isEqualTo(200);
        assertThat(refused.body()).contains("포인트가 부족합니다. (필요 1,105점, 보유 1,100점)");

        give("pg-msg", 5);
        assertThat(gift(client, "선물받는이", 1_000, "고마워요").statusCode()).isEqualTo(302);
        assertThat(points("pg-msg")).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT title || '/' || content FROM messages WHERE sender_id = ?",
                String.class, members().id("pg-msg"))).isEqualTo("포인트 선물/고마워요");
    }

    @Test
    void theRangeOneselfBlocksAndTooFewPointsAreRefusedOnTheForm() throws Exception {
        give("pg-poor", 1_500);
        var client = signedIn("pg-poor");
        assertThat(gift(client, "선물받는이", 999, null).body()).contains("선물할 포인트는 1,000~50,000점 사이로 입력하세요.");
        assertThat(gift(client, "선물받는이", 50_001, null).body()).contains("선물할 포인트는 1,000~50,000점 사이로 입력하세요.");
        assertThat(gift(client, "선물가난", 1_000, null).body()).contains("포인트를 선물할 수 없는 회원입니다.");
        assertThat(gift(client, "없는닉네임", 1_000, null).body()).contains("포인트를 선물할 수 없는 회원입니다.");
        assertThat(gift(client, "선물받는이", 1_400, null).body()).contains("포인트가 부족합니다. (필요 1,540점, 보유 1,500점)");

        transactions.executeWithoutResult(status -> blocks.block(members().id("pg-block"), "선물가난"));
        assertThat(gift(client, "선물차단", 1_000, null).body()).contains("포인트를 선물할 수 없는 회원입니다.");
        assertThat(points("pg-poor")).isEqualTo(1_500);

        // The box asks first, and hears the same words for nobody, oneself and a block.
        for (var refused : new String[]{"선물차단", "없는닉네임", "선물가난"}) {
            assertThat(checked(client, refused)).isEqualTo("{\"refused\":\"포인트를 선물할 수 없는 회원입니다.\"}");
        }
        assertThat(checked(client, "선물받는이")).isEqualTo("{\"refused\":null}");
    }

    private String checked(HttpClient client, String nickname) throws Exception {
        return getJson(client, GIFT + "/check?nickname=" + java.net.URLEncoder.encode(nickname, java.nio.charset.StandardCharsets.UTF_8)).body();
    }

    @Test
    void membersSendAsManyGiftsAsTheSettingAllowsInItsDays() throws Exception {
        siteSettings().set("point.gift_limit_count", "1");
        give("pg-limit", 10_000);
        var client = signedIn("pg-limit");
        assertThat(get(client, GIFT).body()).contains("3일에 1번 (남은 1번)");
        assertThat(gift(client, "선물받는이", 1_000, null).statusCode()).isEqualTo(302);
        assertThat(get(client, GIFT).body()).contains("3일에 1번 (남은 0번)");
        assertThat(gift(client, "선물받는이", 1_000, null).body()).contains("선물은 3일에 1번까지 보낼 수 있습니다.");
        assertThat(points("pg-limit")).isEqualTo(8_900);
    }

    /** The same member pressing twice (two tabs, the app): the limit counts the gift sent just before. */
    @Test
    void giftsSentInParallelStillKeepTheLimitAndTheBalance() throws Exception {
        long giver = members().id("pg-rush");
        give("pg-rush", 10_000);
        siteSettings().set("point.gift_limit_count", "1");
        assertThat(giftsInParallel(giver)).as("one gift in the days").isEqualTo(1);
        assertThat(points("pg-rush")).isEqualTo(8_900);

        siteSettings().set("point.gift_limit_count", "0");
        assertThat(giftsInParallel(giver)).as("8,900 points pay eight gifts of 1,100").isEqualTo(8);
        assertThat(points("pg-rush")).isEqualTo(100);
    }

    private long giftsInParallel(long giver) throws Exception {
        return InParallel.run(10, n -> {
            try {
                gifts.give(giver, "선물받는이", 1_000, null);
                return true;
            } catch (BusinessException refused) {
                return false;
            }
        }).stream().filter(sent -> sent).count();
    }

    /** Two members gifting each other at the same moment wait for one another, never for ever. */
    @Test
    void membersGiftingEachOtherInParallelBothGoThrough() throws Exception {
        give("pg-swap", 20_000);
        give("pg-give", 20_000);
        long both = points("pg-swap") + points("pg-give");
        InParallel.run(10, n -> n % 2 == 0 ? gifts.give(members().id("pg-swap"), "선물주는이", 1_000, null)
                : gifts.give(members().id("pg-give"), "선물맞교환", 1_000, null));
        assertThat(points("pg-swap") + points("pg-give")).as("only the fees are gone").isEqualTo(both - 1_000);
    }

    @Test
    void nothingIsOpenWhileGiftingOrThePointSystemIsOff() throws Exception {
        var client = signedIn("pg-give");
        assertThat(get(client, "/my/points").body()).contains("point-gift-link");
        assertThat(appCall("GET", "/api/v1/app", null, null).body()).contains("\"pointGift\":true");
        siteSettings().set("point.gift_enabled", "false");
        assertThat(get(client, GIFT).statusCode()).isEqualTo(404);
        assertThat(appCall("GET", "/api/v1/app", null, null).body()).contains("\"pointGift\":false");
        assertThat(get(client, "/my/points").body()).doesNotContain("point-gift-link");
        siteSettings().set("point.gift_enabled", "true");
        siteSettings().set("point.enabled", "false");
        assertThat(get(client, GIFT).statusCode()).isEqualTo(404);
    }

    @Test
    void theAppReadsTheRulesAndGives() throws Exception {
        give("pg-app", 5_000);
        var token = appToken("pg-app", PASSWORD);
        var rules = appCall("GET", "/api/v1/me/points/gift", token, null);
        assertThat(rules.statusCode()).isEqualTo(200);
        assertThat(rules.body()).contains("\"balance\":5000", "\"feePercent\":10", "\"min\":1000", "\"giftsLeft\":-1");
        var sent = appCall("POST", "/api/v1/me/points/gift", token, """
                {"nickname":"선물받는이","points":2000}
                """);
        assertThat(sent.statusCode()).isEqualTo(201);
        assertThat(sent.body()).contains("\"points\":2000", "\"fee\":200", "\"balance\":2800");
        assertThat(appCall("POST", "/api/v1/me/points/gift", token, """
                {"nickname":"선물앱","points":1000}
                """).statusCode()).isEqualTo(400);
    }
}
