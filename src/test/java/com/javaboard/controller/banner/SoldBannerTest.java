package com.javaboard.controller.banner;

import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclPolicy;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.repository.banner.BannerGroupRepository;
import com.javaboard.repository.security.AclPolicyRepository;
import com.javaboard.security.menu.AdminMenuAccess;
import com.javaboard.service.banner.BannerGroupHandover;
import com.javaboard.service.banner.BannerRooms;
import com.javaboard.service.banner.BannerSales;
import com.javaboard.service.banner.BannerStatsQueryService;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

import static com.javaboard.support.TextOrder.inOrder;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * A site that sells its banner places (BannerSales): the banners paid for are not changed on the banner screens, the groups
 * on sale say so, and a place or group they run in tells of them. BannerRooms tells the seller where a banner would be seen.
 */
class SoldBannerTest extends BannerTestSupport {

    private static final Set<Long> SOLD = ConcurrentHashMap.newKeySet();
    private static final Map<Long, String> OFFERS = new ConcurrentHashMap<>();
    private static final String STOPPED = "멈춤";

    /** Sells on a menu of the core, as the tests have no controller of a site's own. */
    @TestConfiguration
    static class Seller {
        @Bean
        BannerSales placesOnSale() {
            return new BannerSales() {
                @Override
                public String menu() {
                    return BannerStatsQueryService.MENU;
                }

                @Override
                public Collection<Long> soldBanners() {
                    return SOLD;
                }

                @Override
                public Collection<Offer> offers() {
                    return OFFERS.entrySet().stream().map(each -> each.getValue().equals(STOPPED)
                            ? new Offer(each.getKey(), STOPPED, "입금 받을 계좌가 없습니다.", new Fix("계좌 적으러 가기", "/admin/settings#setting-account"))
                            : new Offer(each.getKey(), each.getValue())).toList();
                }

                @Override
                public boolean moveTo(Long from, Long to) {
                    var offer = OFFERS.remove(from);
                    if (offer != null) {
                        OFFERS.put(to, offer);
                    }
                    return true;
                }
            };
        }
    }

    @Autowired
    private BannerRooms rooms;
    @Autowired
    private BannerGroupHandover handover;
    @Autowired
    private BannerGroupRepository groups;
    @Autowired
    private AclPolicyRepository rules;

    @Override
    protected String admin() {
        return "sold-banner-admin";
    }

    @AfterEach
    void sellNothing() {
        SOLD.clear();
        OFFERS.clear();
    }

    private String admin(String path) throws Exception {
        return send(request(path, admin(), PASSWORD).header("Accept", "text/html")).body();
    }

    private int slot(String slot, String what, String value) throws Exception {
        return call("PUT", "/api/admin/banner-slots/" + slot + "/" + what, "{\"" + what + "\":" + value + "}").statusCode();
    }

    @Test
    void oneSoldIsChangedWhereItWasSoldOnly() throws Exception {
        long group = createGroup("sold_lock", "BOARD_TOP");
        var image = uploadPng();
        long sold = createBanner(imageBanner(group, "판 배너", image, null, ",\"endsAt\":\"2999-01-14T00:00\""));
        long own = createBanner(imageBanner(group, "우리 배너", image, null, ""));
        SOLD.add(sold);

        var page = admin("/admin/banners");
        assertThat(page.split("class=\"banner-sold ", -1)).as("the sold one only").hasSize(2);
        assertThat(page.split("row-on admin-switch", -1)).as("no switch for it").hasSize(2);
        assertThat(page.split("class=\"copy-banner ", -1)).hasSize(2);
        assertThat(page.split("class=\"delete-banner ", -1)).hasSize(2);
        assertThat(page).satisfies(inOrder("판 배너", "href=\"/admin/banner-stats\" target=\"_blank\" rel=\"noopener\" class=\"admin-row-button\">배너 통계에서 보기<", "우리 배너"))
                .as("its values are there for the form of the others").contains("class=\"banner-values\" data-id=\"" + sold + "\"");

        for (var answer : List.of(call("PUT", BANNERS + "/" + sold, imageBanner(group, "바꿈", image, null, "")),
                call("PUT", BANNERS + "/" + sold + "/on", "{\"on\":false}"), call("DELETE", BANNERS + "/" + sold, ""))) {
            assertThat(answer.statusCode()).as(answer.body()).isEqualTo(409);
            assertThat(answer.body()).contains("돈을 받은 광고입니다. '배너 통계'에서만");
        }
        assertThat(call("PUT", BANNERS + "/" + own + "/on", "{\"on\":false}").statusCode()).isEqualTo(204);

        // Over, or taken down by who sold it: a banner like any other.
        SOLD.clear();
        assertThat(call("DELETE", BANNERS + "/" + sold, "").statusCode()).isEqualTo(204);
    }

    @Test
    void itsPlaceAndGroupTellOfItAndTheGroupsOnSaleSaySo() throws Exception {
        long group = createGroup("sold_told", "BOARD_TOP,HOME_TOP");
        createGroup("sold_other", "SIDEBAR_BOTTOM");
        SOLD.add(createBanner(imageBanner(group, "판 배너", uploadPng(), null, ",\"endsAt\":\"2999-01-14T00:00\"")));
        OFFERS.put(group, "파는 중, 1주 80,000원");

        var telling = "data-sold=\"돈 받은 광고 1개가 이 위치에 나오고 있습니다(01-13까지).\"";
        var slots = admin("/admin/banner-slots");
        assertThat(slots.split(Pattern.quote(telling), -1)).as("the switch and the turns of both places").hasSize(5);
        assertThat(slots.split("class=\"on-sale ", -1)).hasSize(3);
        assertThat(slots).contains("파는 중, 1주 80,000원");
        assertThat(admin("/admin/banner-groups")).contains("파는 중, 1주 80,000원", "data-sold=\"돈 받은 광고 1개가 이 그룹에 나오고 있습니다(01-13까지).\"")
                .satisfies(page -> assertThat(page.split("class=\"on-sale ", -1)).hasSize(2));

        SOLD.clear();
        SOLD.add(createBanner(imageBanner(group, "예약 배너", uploadPng(), null, ",\"startsAt\":\"2999-01-01T00:00\",\"endsAt\":\"2999-01-08T00:00\"")));
        assertThat(admin("/admin/banner-groups")).contains("돈 받은 광고 1개가 이 그룹에 나올 예정입니다(01-07까지).");
    }

    /**
     * What is for sale in a group goes over to its copy once that one shows in its stead, by the switch or by the days, and back.
     * The banners sold are in both: those there were when the copy was made, and those sold since from then on.
     */
    @Test
    void oneSoldGoesOnInTheCopyThatTakesItsGroupsPlace() throws Exception {
        long old = createGroup("sold_old", "BOARD_TOP");
        long sold = createBanner(imageBanner(old, "판 배너", uploadPng(), null, ",\"endsAt\":\"2999-01-14T00:00\""));
        createBanner(imageBanner(old, "우리 배너", uploadPng(), null, ""));
        SOLD.add(sold);
        OFFERS.put(old, "파는 중");
        var made = call("POST", GROUPS, """
                {"name":"새 그룹","slots":["BOARD_TOP"],"active":false,"copyOf":%d}""".formatted(old));
        assertThat(made.statusCode()).as(made.body()).isEqualTo(201);
        long copy = JsonPath.parse(made.body()).read("$.id", Long.class);
        assertThat(JsonPath.parse(made.body()).read("$.bannerCount", Long.class)).as("the sold one too").isEqualTo(2);
        assertThat(groupsOf(sold)).containsExactly(old, copy);
        long later = createBanner(imageBanner(old, "나중에 판 배너", uploadPng(), null, ""));
        SOLD.add(later);

        // Both groups say which they hold, the one that is off too: what its copy leaves out is asked about as it goes on.
        assertThat(admin("/admin/banner-groups")).contains(
                "data-id=\"%d\" data-paid=\"%d %d\">".formatted(old, sold, later),
                "data-id=\"%d\" data-paid=\"%d\" data-paid-until=\"2999-01-14T00:00\"".formatted(copy, sold));

        turn(old, false);
        handover.run();
        assertThat(OFFERS).as("nobody took over yet").containsOnlyKeys(old);
        assertThat(rooms.hidden(List.of(sold))).containsEntry(sold, "그룹 꺼짐");
        turn(copy, true);
        assertThat(rooms.hidden(List.of(sold, later))).isEmpty();
        assertThat(groupsOf(later)).containsExactly(old, copy);
        assertThat(admin("/admin/banner-groups")).as("told at the one that shows them only")
                .satisfies(page -> assertThat(page.split("data-sold=\"돈 받은 광고 2개가 이 그룹에 나오고 있습니다", -1)).hasSize(2));
        assertThat(OFFERS).containsOnlyKeys(copy);

        turn(copy, false);
        turn(old, true);
        assertThat(OFFERS).as("and back").containsOnlyKeys(old);

        // By the days: the first is over, and the other's time has come since it was saved.
        set(old, null, Instant.now().minusSeconds(60));
        set(copy, Instant.now().plusSeconds(600), null);
        handover.run();
        assertThat(OFFERS).as("not begun").containsOnlyKeys(old);
        set(copy, Instant.now().minusSeconds(60), null);
        handover.run();
        assertThat(OFFERS).containsOnlyKeys(copy);
    }

    private void turn(long group, boolean on) throws Exception {
        assertThat(call("PUT", GROUPS + "/" + group + "/on", "{\"on\":" + on + "}").statusCode()).isEqualTo(204);
    }

    private void set(long id, Instant startsAt, Instant endsAt) {
        var group = groups.findAllByOrderByIdAsc().stream().filter(one -> one.getId() == id).findFirst().orElseThrow();
        group.turn(true);
        group.showFrom(startsAt, endsAt);
        groups.save(group);
    }

    private List<Long> groupsOf(long banner) {
        return jdbcTemplate.queryForList("SELECT banner_group_id FROM banner_group_banners WHERE banner_id = ? ORDER BY banner_group_id", Long.class, banner);
    }

    /** The way to the seller's screen is not shown to who may not open it. */
    @Test
    void whoMayNotOpenTheSellersScreenHasNoWayThere() throws Exception {
        long group = createGroup("sold_closed", "BOARD_TOP");
        SOLD.add(createBanner(imageBanner(group, "판 배너", uploadPng(), null, "")));
        OFFERS.put(group, "파는 중");
        var narrow = members().admin("sold-banner-narrow", PASSWORD, AdminRole.ADMIN);
        for (var menu : List.of("banners", "banner-groups")) {
            rules.save(AclPolicy.allow(AdminMenuAccess.RESOURCE_TYPE, menu, AclPermission.READ, AclSubjectType.ADMIN, String.valueOf(narrow.getId())));
        }

        var banners = send(request("/admin/banners", "sold-banner-narrow", PASSWORD).header("Accept", "text/html")).body();
        assertThat(banners).contains("팔린 광고").doesNotContain("에서 보기");
        assertThat(send(request("/admin/banner-groups", "sold-banner-narrow", PASSWORD).header("Accept", "text/html")).body())
                .contains("광고 판매").doesNotContain("/admin/" + BannerStatsQueryService.MENU + "\" target");
    }

    /** A sale that stands still says why and where to put it right, under the group's own switch. */
    @Test
    void aStoppedSaleSaysWhyAndWhereToGo() throws Exception {
        long stopped = createGroup("sold_stopped", "BOARD_TOP");
        OFFERS.put(stopped, STOPPED);
        createGroup("sold_never", "HOME_TOP");
        assertThat(admin("/admin/banner-groups")).satisfies(inOrder("그룹 sold_stopped<", "class=\"row-on", ">게시 중<", "광고 판매", ">멈춤<",
                        ">입금 받을 계좌가 없습니다.<", "/admin/settings#setting-account\"", "계좌 적으러 가기"))
                .satisfies(page -> assertThat(page.split("class=\"on-sale ", -1)).as("only the group on sale").hasSize(2));
        assertThat(admin("/admin/banner-slots")).contains(">광고 판매 멈춤</a>");
    }

    @Test
    void aSellerLearnsWhereABannerWouldBeSeenAndBesideWhich() throws Exception {
        long top = createGroup("room_top", "HOME_TOP");
        long column = createGroup("room_column", "HOME_COLUMN");
        var image = uploadPng();
        long sold = createBanner(imageBanner(top, "판 배너", image, null, ""));
        long own = createBanner(imageBanner(top, "우리 배너", image, null, ",\"share\":30,\"endsAt\":\"2999-01-08T00:00\""));
        createBanner(imageBanner(top, "꺼 둔 배너", image, null, "").replace("\"active\":true", "\"active\":false"));
        createBanner(imageBanner(top, "끝난 배너", image, null, ",\"endsAt\":\"2026-01-01T00:00\""));
        try {
            var found = rooms.of(List.of(top, column, 0L), List.of(sold));
            assertThat(found).containsOnlyKeys(top, column);
            assertThat(found.get(top).hidden()).isNull();
            assertThat(found.get(top).fixed()).isFalse();
            assertThat(found.get(top).others()).singleElement().satisfies(other -> {
                assertThat(other.share()).isEqualTo(30);
                assertThat(other.startsAt()).isNull();
                assertThat(other.endsAt()).isAfter(Instant.now());
            });
            assertThat(found.get(column).hidden()).isEqualTo("나올 곳 없음");
            assertThat(rooms.hidden(List.of(sold, own))).isEmpty();
            assertThat(rooms.hidden(List.of(0L))).containsEntry(0L, "지운 배너");

            // Kept to its first one: the sold banner is that, and one more would wait behind ours.
            assertThat(slot("HOME_TOP", "turns", "false")).isEqualTo(204);
            assertThat(rooms.of(List.of(top), List.of(sold)).get(top)).satisfies(room -> {
                assertThat(room.fixed()).isTrue();
                assertThat(room.hidden()).isEqualTo("앞 배너에 가려짐");
            });
            assertThat(rooms.of(List.of(top), List.of(sold, own)).get(top).hidden()).isNull();
            assertThat(rooms.hidden(List.of(sold, own))).containsOnly(Map.entry(own, "앞 배너에 가려짐"));

            assertThat(slot("HOME_TOP", "on", "false")).isEqualTo(204);
            assertThat(rooms.of(List.of(top), List.of()).get(top).hidden()).isEqualTo("위치 꺼짐");
            assertThat(rooms.hidden(List.of(sold))).containsEntry(sold, "위치 꺼짐");
            assertThat(call("PUT", BANNERS + "/" + sold + "/on", "{\"on\":false}").statusCode()).isEqualTo(204);
            assertThat(rooms.hidden(List.of(sold))).containsEntry(sold, "배너 꺼짐");
        } finally {
            assertThat(slot("HOME_TOP", "on", "true")).isEqualTo(204);
            assertThat(slot("HOME_TOP", "turns", "true")).isEqualTo(204);
        }
    }
}
