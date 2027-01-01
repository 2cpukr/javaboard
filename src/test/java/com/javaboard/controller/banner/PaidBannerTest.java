package com.javaboard.controller.banner;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.domain.banner.BannerDailyStat;
import com.javaboard.domain.banner.BannerPlace;
import com.javaboard.domain.banner.BannerSlot;
import com.javaboard.repository.banner.BannerDailyStatRepository;
import com.javaboard.repository.banner.BannerGroupRepository;
import com.javaboard.repository.banner.BannerRepository;
import com.javaboard.service.banner.BannerImageStore;
import com.javaboard.service.banner.BannerStatsQueryService;
import com.javaboard.service.banner.PaidBanners;
import com.javaboard.service.banner.PlacedBanners;
import com.javaboard.support.TestPictures;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A site that sells its banner places puts the banners up by itself (PlacedBanners) and names those paid for
 * (PaidBanners): the site and the app mark them "광고".
 */
class PaidBannerTest extends BannerTestSupport {

    private static final Set<Long> PAID = ConcurrentHashMap.newKeySet();

    @TestConfiguration
    static class Seller {
        @Bean
        PaidBanners soldBanners() {
            return () -> PAID;
        }
    }

    @Autowired
    private PlacedBanners placed;
    @Autowired
    private TransactionTemplate transaction;
    @Autowired
    private BannerRepository banners;
    @Autowired
    private BannerGroupRepository groups;
    @Autowired
    private BannerImageStore images;
    @Autowired
    private BannerDailyStatRepository stats;
    @Autowired
    private BannerStatsQueryService statistics;
    @Autowired
    private StorageTimeZone storageTimeZone;

    @Override
    protected String admin() {
        return "paid-banner-admin";
    }

    private Long place(long group, String image, Instant until) {
        return transaction.execute(status -> {
            var id = placed.place(group, "판 배너", new PlacedBanners.Picture(image, "새해 재고 정리", "https://example.com/sale"),
                    Instant.now().minusSeconds(60), until);
            PAID.add(id);
            return id;
        });
    }

    private String home() throws Exception {
        return send(request("/").header("Accept", "text/html")).body();
    }

    @Test
    void oneSoldIsPutUpWithoutAnAdministratorAndMarkedOnTheSiteAndInTheApp() throws Exception {
        long top = createGroup("paid_top", "HOME_TOP");
        long side = createGroup("paid_side", "SIDEBAR_BOTTOM");
        createBanner(imageBanner(side, "우리 배너", uploadPng(), "https://example.com/own", ""));
        var image = uploadPng(TestPictures.png(728, 90));
        long id = place(top, image, Instant.now().plusSeconds(3600));

        var home = home();
        assertThat(home).contains("data-item=\"" + id + "-HOME_TOP\"", "alt=\"새해 재고 정리\"");
        assertThat(home.split("class=\"slot-mark\"", -1)).as("the paid one only").hasSize(2);
        var app = JsonPath.parse(send(request("/api/v1/banners?slot=HOME_TOP")).body());
        assertThat(app.<Boolean>read("$.banners[0].paid")).isTrue();
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM admin_audit_logs WHERE action = 'BANNER_CREATE' AND target_id = ? "
                + "AND detail LIKE 'system=true%'", Integer.class, String.valueOf(id))).isEqualTo(1);

        // Deleted on the admin screen: the module still has its own picture.
        var own = banners.findById(id).orElseThrow().getImageFile();
        assertThat(own).isNotEqualTo(image);
        assertThat(call("DELETE", BANNERS + "/" + id, "").statusCode()).isEqualTo(204);
        assertThat(images.exists(own)).isFalse();
        assertThat(images.exists(image)).isTrue();
        assertThat(transaction.<Boolean>execute(status -> placed.change(id, new PlacedBanners.Picture(image, "다른 그림", null)))).isFalse();
    }

    @Test
    void itsPictureChangesAndItComesDown() throws Exception {
        long top = createGroup("paid_change", "HOME_TOP");
        long id = place(top, uploadPng(), Instant.now().plusSeconds(3600));
        var before = banners.findById(id).orElseThrow().getImageFile();
        var next = uploadPng(TestPictures.png(4, 2));
        assertThat(transaction.<Boolean>execute(status -> placed.change(id, new PlacedBanners.Picture(next, "봄 세일", "https://example.com/spring")))).isTrue();
        assertThat(home()).contains("alt=\"봄 세일\"");
        assertThat(images.exists(before)).isFalse();

        transaction.executeWithoutResult(status -> placed.takeDown(id));
        assertThat(home()).doesNotContain("봄 세일");
    }

    @Test
    void whatOneBannerOfAGroupCountsInADayIsAveraged() throws Exception {
        long top = createGroup("paid_average", "HOME_TOP");
        var group = groups.findById(top).orElseThrow();
        var today = LocalDate.now(storageTimeZone.zone());
        stats.save(new BannerDailyStat(new BannerPlace(9_001L, BannerSlot.HOME_TOP), today.minusDays(1), group, 100, 4));
        stats.save(new BannerDailyStat(new BannerPlace(9_001L, BannerSlot.HOME_TOP), today.minusDays(2), group, 300, 2));
        stats.save(new BannerDailyStat(new BannerPlace(9_002L, BannerSlot.HOME_TOP), today.minusDays(1), group, 200, 0));
        stats.save(new BannerDailyStat(new BannerPlace(9_002L, BannerSlot.HOME_TOP), today, group, 9_999, 99)); // not over yet
        assertThat(statistics.dayOfOne(30)).containsEntry(top, new BannerStatsQueryService.DayOfOne(200, 2));
    }
}
