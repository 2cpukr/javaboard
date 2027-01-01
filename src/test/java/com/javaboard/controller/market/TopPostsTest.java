package com.javaboard.controller.market;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.member.UserGroup;
import com.javaboard.domain.member.UserGroupMember;
import com.javaboard.repository.member.UserGroupMemberRepository;
import com.javaboard.repository.member.UserGroupRepository;
import com.javaboard.service.board.TopPosts;
import com.javaboard.service.market.TradeLinks;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static com.javaboard.support.TextOrder.inOrder;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * A site shows some posts first for a price (TopPosts) and adds links for a trade's seller (TradeLinks) with beans only:
 * "광고" below the notices on the first page of the web's and the app's list. Usernames start with "top-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class TopPostsTest extends BoardWebTest {

    private static final String LIST = "/boards/top_market";
    /** What the site shows first, by board code. */
    private static final Map<String, List<Long>> SHOWN = new ConcurrentHashMap<>();

    @TestConfiguration
    static class SiteConfig {
        @Bean
        TopPosts paidPosts() {
            return board -> SHOWN.getOrDefault(board.getCode(), List.of());
        }

        @Bean
        TradeLinks paidLinks() {
            return (board, article) -> board.getCode().equals("top_market")
                    ? List.of(new TradeLinks.TradeLink("맨 위로", "/pay?post=" + article.getId(), "곧 끝남")) : List.of();
        }
    }

    @Autowired
    private UserGroupRepository userGroups;
    @Autowired
    private UserGroupMemberRepository memberships;

    private Board market;
    private long first;
    private long second;

    @BeforeAll
    void seed() throws Exception {
        members(Map.of("top-seller", "맨위판매자", "top-buyer", "맨위구매자"));
        var group = userGroups.save(new UserGroup("TOP_SELLERS", "맨위 판매자들", null));
        memberships.save(new UserGroupMember(userRepository.findById(Long.valueOf(userId("top-seller"))).orElseThrow(), group));
        market = board(openGroup("top_group", "맨위 그룹"), "top_market", "맨위장터", true);
        jdbcTemplate.update("UPDATE boards SET skin = 'market', skin_options = ?, page_rows = 5 WHERE id = ?",
                "relistGroup=" + group.getId(), market.getId());
        grantDefaults("BOARD", market.getId());
        var seller = member("top-seller");
        first = write(seller, market, "먼저 올린 서버장비", "내용");
        second = write(seller, market, "다음 올린 서버장비", "내용");
        var buyer = member("top-buyer");
        for (int i = 1; i <= 5; i++) {
            write(buyer, market, "보통 글 " + i, "내용");
        }
    }

    @AfterEach
    void nothingShown() {
        SHOWN.clear();
    }

    @Test
    void theyStandFirstOnTheFirstPageAndInTheirPlace() throws Exception {
        var buyer = member("top-buyer");
        assertThat(page(buyer, LIST)).doesNotContain("paid-mark", "먼저 올린 서버장비");
        SHOWN.put("top_market", List.of(second, first));
        var page = page(buyer, LIST);
        assertThat(page).satisfies(inOrder("id=\"top-" + second + "\"", "paid-mark\">광고", "paid-mark md:hidden\">광고", "다음 올린 서버장비",
                "id=\"top-" + first + "\"", "먼저 올린 서버장비", "보통 글 5")).doesNotContain("notice-row");
        assertThat(page(buyer, LIST + "?page=2")).contains("먼저 올린 서버장비", "id=\"post-" + first + "\"").doesNotContain("paid-mark");
        assertThat(page(buyer, LIST + "?field=ALL&q=" + java.net.URLEncoder.encode("서버장비", java.nio.charset.StandardCharsets.UTF_8))).contains("먼저 올린 서버장비").doesNotContain("paid-mark");
        assertThat(page(browser(), LIST)).as("a visitor").contains("id=\"top-" + second + "\"");
        assertThat(page(buyer, LIST + "?general=true")).as("일반판매 leaves only the seller's own places out")
                .contains("id=\"top-" + second + "\"").doesNotContain("id=\"post-" + second + "\"");
    }

    @Test
    void theAppGetsThemApart() throws Exception {
        SHOWN.put("top_market", List.of(first));
        var body = appCall("GET", "/api/v1/boards/top_market/articles", appToken("top-buyer", PASSWORD), null).body();
        assertThat((List<?>) JsonPath.read(body, "$.top[*].id")).hasSize(1);
        assertThat(((Number) JsonPath.read(body, "$.top[0].id")).longValue()).isEqualTo(first);
        assertThat((List<?>) JsonPath.read(body, "$.notices")).isEmpty();
        assertThat((List<?>) JsonPath.read(body, "$.rows")).hasSize(5);
    }

    @Test
    void oneThatIsSecretOrElsewhereIsLeftOut() throws Exception {
        var seller = member("top-seller");
        long closed = write(seller, market, "곧 팔릴 서버", "내용");
        var path = LIST + "/" + closed;
        assertThat(page(seller, path)).satisfies(inOrder("끌어 올리기", "href=\"/pay?post=" + closed + "\"", "맨 위로", "곧 끝남"));
        assertThat(page(member("top-buyer"), path)).as("only its seller").doesNotContain("/pay?post=");
        submitForm(seller, path, path + "/market-status", Map.of("status", "SOLD"));
        assertThat(page(seller, path)).as("nothing more to do once it is over").doesNotContain("/pay?post=");
        SHOWN.put("top_market", List.of(closed, 999_999_999L));
        assertThat(page(seller, LIST)).contains("곧 팔릴 서버").doesNotContain("paid-mark");
    }

    @Test
    void theRulesSayWhatTheMarkIs() throws Exception {
        var buyer = member("top-buyer");
        assertThat(page(buyer, LIST + "/" + first)).doesNotContain("값을 내고 올린 글");
        SHOWN.put("top_market", List.of(first));
        assertThat(page(buyer, LIST + "/" + first)).contains("값을 내고 올린 글");
    }
}
