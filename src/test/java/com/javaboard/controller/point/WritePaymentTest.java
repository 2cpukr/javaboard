package com.javaboard.controller.point;

import com.jayway.jsonpath.JsonPath;
import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.member.UserGroup;
import com.javaboard.domain.member.UserGroupMember;
import com.javaboard.domain.point.BoardPointSettings;
import com.javaboard.dto.point.WriteCost;
import com.javaboard.repository.member.UserGroupMemberRepository;
import com.javaboard.repository.member.UserGroupRepository;
import com.javaboard.repository.point.BoardPointSettingsRepository;
import com.javaboard.service.board.ArticleSavedEvent;
import com.javaboard.service.member.MemberGroupPage;
import com.javaboard.service.member.MyPageMenu;
import com.javaboard.service.point.WritePayment;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static com.javaboard.support.TextOrder.inOrder;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * A site adds another payment for writing (WritePayment) a word in the menu of 마이페이지 (MyPageMenu) and a page about a group (MemberGroupPage) with beans
 * only: who has coupons pays with one and keeps their points, the others pay points as before, and the form says which.
 * Usernames start with "wpay-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class WritePaymentTest extends BoardWebTest {

    /** Coupons by member id: one for each post. */
    private static final Map<Long, Integer> COUPONS = new HashMap<>();

    @TestConfiguration
    static class CouponConfig {
        @Bean
        WritePayment coupons() {
            return new WritePayment() {
                @Override
                public boolean pays(ArticleSavedEvent event, int price) {
                    return COUPONS.computeIfPresent(event.memberId(), (id, left) -> left - 1) != null;
                }

                @Override
                public Optional<WriteCost> note(Board board, Long memberId, int price) {
                    return Optional.ofNullable(COUPONS.get(memberId)).map(left -> new WriteCost("쿠폰 ", "한 장(" + price + "점)",
                            "을 씁니다.", "쿠폰함", "/my/coupons"));
                }

                @Override
                public boolean covers(Board board, Long memberId, int price) {
                    return COUPONS.getOrDefault(memberId, 0) > 0;
                }

                @Override
                public Optional<Means> means(Board board, Long memberId, int price) {
                    return Optional.ofNullable(COUPONS.get(memberId)).map(left -> new Means("쿠폰 한 장이나", "쿠폰 " + left + "장"));
                }
            };
        }

        @Bean
        MyPageMenu couponMenu() {
            return member -> COUPONS.containsKey(member) ? List.of(new MyPageMenu.Item("coupons", "/my/coupons", "쿠폰")) : List.of();
        }

        @Bean
        MemberGroupPage sellerPage() {
            return group -> Optional.of("/coupon-sellers").filter(path -> group.code().equals("WPAY_SELLERS"));
        }
    }

    @Autowired
    private BoardPointSettingsRepository boardPointSettings;
    @Autowired
    private UserGroupRepository userGroups;
    @Autowired
    private UserGroupMemberRepository memberships;

    private Board market;
    private long holder;

    @BeforeAll
    void seed() {
        members(Map.of("wpay-holder", "쿠폰회원", "wpay-other", "포인트회원", "wpay-short", "모자란회원", "wpay-both", "둘다없는회원"));
        holder = Long.parseLong(userId("wpay-holder"));
        COUPONS.put(holder, 5);
        var group = userGroups.save(new UserGroup("WPAY_SELLERS", "쿠폰 판매자", null));
        memberships.save(new UserGroupMember(userRepository.findById(holder).orElseThrow(), group));
        memberships.save(new UserGroupMember(userRepository.findById(holder).orElseThrow(), userGroups.save(new UserGroup("WPAY_PLAIN", "쿠폰 이웃", null))));
        market = board(openGroup("wpay_group", "쿠폰 그룹"), "wpay_market", "쿠폰장터", true);
        jdbcTemplate.update("UPDATE boards SET skin = 'market', skin_options = ? WHERE id = ?",
                "relistPercent=50\nrelistGroup=" + group.getId(), market.getId());
        grantDefaults("BOARD", market.getId());
        points(true);
        siteSettings().set("point.enabled", true);
        jdbcTemplate.update("UPDATE users SET points = 1000 WHERE username LIKE 'wpay-%'");
    }

    private void points(boolean on) {
        var rules = boardPointSettings.findById(market.getId()).orElseGet(() -> new BoardPointSettings(market.getId()));
        rules.change(on, -100, 0, 0, 0, 0, 0);
        boardPointSettings.save(rules);
    }

    private long balance(String username) {
        return jdbcTemplate.queryForObject("SELECT points FROM users WHERE username = ?", Long.class, username);
    }

    @Test
    void whoHasAnotherPaymentKeepsTheirPoints() throws Exception {
        var with = member("wpay-holder");
        var form = "/boards/wpay_market/write";
        assertThat(page(with, form)).satisfies(inOrder("post-cost", "쿠폰 ", "한 장(100점)", "을 씁니다.", "href=\"/my/coupons\"", "쿠폰함", "post-send"));
        long points = balance("wpay-holder");
        long post = write(with, market, "쿠폰으로 쓴 글", "내용");
        assertThat(COUPONS.get(holder)).isEqualTo(4);
        assertThat(balance("wpay-holder")).isEqualTo(points);

        var relist = "/boards/wpay_market/" + post + "/relist";
        assertThat(page(with, relist)).as("the share of a post put up again, said once").contains("한 장(50점)")
                .doesNotContain("점을 씁니다");
        assertThat((String) JsonPath.read(appCall("GET", "/api/v1/boards/wpay_market/articles/" + post + "/relist",
                appToken("wpay-holder", PASSWORD), null).body(), "$.note")).endsWith(" 쿠폰 한 장(50점)을 씁니다.");
        assertThat(postId(submitForm(with, relist, relist, fields("끌어 올린 글", "내용", false)))).isGreaterThan(post);
        assertThat(COUPONS.get(holder)).isEqualTo(3);
        assertThat(balance("wpay-holder")).isEqualTo(points);
        assertThat(page(with, "/boards/wpay_market/" + post + "/edit")).as("an edit takes nothing").doesNotContain("post-cost");

        var cost = "/api/v1/boards/wpay_market/post-cost";
        assertThat(appCall("GET", cost, appToken("wpay-holder", PASSWORD), null).body()).as("the app's form says it too")
                .isEqualTo("{\"note\":\"쿠폰 한 장(100점)을 씁니다.\"}");
        assertThat(appCall("GET", cost, appToken("wpay-other", PASSWORD), null).statusCode()).as("points as ever").isEqualTo(204);
        assertThat(appCall("GET", cost, null, null).statusCode()).as("signed out").isEqualTo(401);

        var without = member("wpay-other");
        assertThat(page(without, form)).doesNotContain("post-cost");
        points = balance("wpay-other");
        write(without, market, "포인트로 쓴 글", "내용");
        assertThat(balance("wpay-other")).isEqualTo(points - 100);

        points(false);
        assertThat(page(with, form)).as("writing is free").doesNotContain("post-cost");
        write(with, market, "그냥 쓴 글", "내용");
        assertThat(COUPONS.get(holder)).isEqualTo(3);
        points(true);
    }

    /** Too few points for the post: told at the button (web and app) what it takes and what they have, and no form opens. */
    @Test
    void whoCannotPayIsToldBeforeWriting() throws Exception {
        var client = member("wpay-short");
        var form = "/boards/wpay_market/write";
        setPoints("wpay-short", 100);
        assertThat(ask(client, form).statusCode()).as("just enough").isEqualTo(204);
        long post = write(client, market, "포인트를 다 쓴 글", "내용");
        setPoints("wpay-short", 30);

        assertThat(ask(client, form).body())
                .isEqualTo("{\"reason\":\"글 하나에 포인트 100점이 듭니다.\",\"then\":\"지금 30점이 있습니다.\"}");
        assertThat(ask(client, "/boards/wpay_market/" + post + "/reply").body()).contains("포인트 100점이");
        var page = get(client, form);
        assertThat(page.statusCode()).isEqualTo(403);
        assertThat(page.body()).contains("글 하나에 포인트 100점이 듭니다. 지금 30점이 있습니다.").doesNotContain("post-send");
        var relist = "/boards/wpay_market/" + post + "/relist";
        assertThat(ask(client, relist).body()).as("its own price").contains("끌어 올리는 데 포인트 50점이 듭니다.");

        var app = appToken("wpay-short", PASSWORD);
        assertThat(appCall("GET", "/api/v1/boards/wpay_market/post-wait", app, null).body())
                .contains("글 하나에 포인트 100점이 듭니다.", "지금 30점이 있습니다.").containsPattern("\"millis\":\\d{7,}");

        setPoints("wpay-short", 50);
        assertThat(ask(client, relist).statusCode()).as("half is enough to put it up again").isEqualTo(204);

        points(false);
        assertThat(ask(client, form).statusCode()).as("writing is free").isEqualTo(204);
        points(true);
    }

    @Test
    void whoIsShortOfBothIsToldOfBoth() throws Exception {
        var client = member("wpay-both");
        long id = Long.parseLong(userId("wpay-both"));
        setPoints("wpay-both", 30);
        COUPONS.put(id, 1);
        assertThat(ask(client, "/boards/wpay_market/write").statusCode()).as("a coupon pays").isEqualTo(204);
        COUPONS.put(id, 0);
        assertThat(ask(client, "/boards/wpay_market/write").body())
                .contains("글 하나에 쿠폰 한 장이나 포인트 100점이 듭니다.", "지금 쿠폰 0장, 포인트 30점이 있습니다.");
    }

    /** The box of a 한줄 board is closed the same way, and nobody is asked for points where writing gives them. */
    @Test
    void theOneLineBoxIsClosedToo() throws Exception {
        var lines = board(openGroup("wpay_lines", "한줄 그룹"), "wpay_line", "유료한줄", true);
        jdbcTemplate.update("UPDATE boards SET skin = 'oneline' WHERE id = ?", lines.getId());
        grantDefaults("BOARD", lines.getId());
        var rules = new BoardPointSettings(lines.getId());
        rules.change(true, -1500, 0, 0, 0, 0, 0);
        boardPointSettings.save(rules);
        var client = member("wpay-short"); // signing in may give points
        setPoints("wpay-short", 30);
        assertThat(page(client, "/boards/wpay_line")).satisfies(inOrder("write-wait",
                "글 하나에 포인트 1,500점이 듭니다.", "지금 30점이", "있습니다.", "id=\"line-form\""));
        setPoints("wpay-short", 1500);
        assertThat(page(client, "/boards/wpay_line")).contains("line-form").doesNotContain("write-wait");
    }

    /** As the page's script asks when the button is pressed. */
    private HttpResponse<String> ask(HttpClient client, String path) throws Exception {
        return client.send(request(path + "?refusal").build(), HttpResponse.BodyHandlers.ofString());
    }

    private void setPoints(String username, long points) {
        jdbcTemplate.update("UPDATE users SET points = ? WHERE username = ?", points, username);
    }

    @Test
    void theSitesWordStandsInTheMenuOfMyPage() throws Exception {
        assertThat(page(member("wpay-holder"), "/my")).satisfies(inOrder("id=\"my-points-link\"", "id=\"my-coupons-link\"",
                "data-word=\"쿠폰\"", "id=\"my-info-link\""));
        assertThat(page(member("wpay-other"), "/my")).contains("my-info-link").doesNotContain("my-coupons-link");
    }

    /** The group's name in the profile card and on 내 정보 leads to its page; on 마이페이지 the whole box is one link already. */
    @Test
    void aGroupWithAPageLinksToIt() throws Exception {
        var client = member("wpay-holder");
        var link = "<a href=\"/coupon-sellers\" class=\"hover:text-indigo-700\">쿠폰 판매자</a>";
        assertThat(get(client, "/my").body()).contains("<li>" + link + "</li>", "<li>쿠폰 이웃</li>", "class=\"my-who-group\">쿠폰 판매자<");
        assertThat(get(client, "/my/profile").body()).contains("<li>" + link + "</li>", "class=\"my-who-group\">" + link,
                "class=\"my-who-group\">쿠폰 이웃<");
    }
}
