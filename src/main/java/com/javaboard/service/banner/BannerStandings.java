package com.javaboard.service.banner;

import com.javaboard.domain.banner.Banner;
import com.javaboard.domain.banner.BannerSlot;
import com.javaboard.domain.banner.BannerType;
import com.javaboard.dto.banner.BannerStanding;
import com.javaboard.service.board.home.HomeBannerPlaces;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * For the admin lists: which of the banners inside their period visitors really see ({@link BannerStanding}). A place
 * shows one banner at a time ({@link SiteBanners}), so in a slot that keeps its first one the others wait behind it.
 */
@Component
public class BannerStandings {

    private final BannerSlotSettings slots;
    private final HomeBannerPlaces home;

    public BannerStandings(BannerSlotSettings slots, HomeBannerPlaces home) {
        this.slots = slots;
        this.home = home;
    }

    /** By banner id, of those showing at {@code now}; {@code banners} are in the order their places show them. */
    Map<Long, BannerStanding> of(List<Banner> banners, Instant now) {
        var standings = new HashMap<Long, BannerStanding>();
        var places = new LinkedHashMap<String, List<Banner>>();
        for (var banner : banners) {
            if (!banner.getGroup().isActive() || !banner.isShowingAt(now)) {
                continue;
            }
            String hidden = hidden(banner);
            if (hidden == null) {
                places.computeIfAbsent(SiteBanners.place(banner.getGroup()), place -> new ArrayList<>()).add(banner);
            } else {
                standings.put(banner.getId(), new BannerStanding(hidden, null));
            }
        }
        var fixed = slots.fixed();
        for (var place : places.values()) {
            boolean first = fixed.contains(place.getFirst().getGroup().getSlot());
            for (int at = 0; at < place.size(); at++) {
                var banner = place.get(at);
                standings.put(banner.getId(), first ? new BannerStanding(covered(banner, place.subList(0, at)) ? "앞 배너에 가려짐" : null, null)
                        : new BannerStanding(null, percent(banner, place)));
            }
        }
        return standings;
    }

    private String hidden(Banner banner) {
        var group = banner.getGroup();
        if (slots.off().contains(group.getSlot())) {
            return "위치 꺼짐";
        }
        if (group.getSlot() == BannerSlot.HOME_COLUMN && !home.placed(group.getCode())) {
            return "자리 없음";
        }
        return phones(banner).findAny().isEmpty() ? "휴대폰엔 없는 위치" : null;
    }

    /** The devices that show it: computers ({@code false}), phones ({@code true}). */
    private static Stream<Boolean> phones(Banner banner) {
        return Stream.of(false, true).filter(phone -> showsOn(banner, phone));
    }

    private static boolean showsOn(Banner banner, boolean phone) {
        return banner.getDevice().shows(phone) && (!phone || banner.getGroup().getSlot().onPhones());
    }

    /** Whether one before it shows wherever it would. An AdSense unit leaves members' pages and the app to the next image. */
    private static boolean covered(Banner banner, List<Banner> before) {
        return phones(banner).allMatch(phone -> before.stream().anyMatch(one -> showsOn(one, phone)
                && (one.getType() == BannerType.IMAGE || banner.getType() == BannerType.ADSENSE)));
    }

    /** Its part of the shares on the devices that show it; both named when they differ. */
    private static String percent(Banner banner, List<Banner> place) {
        var parts = phones(banner).map(phone -> percent(banner, place, phone)).toList();
        return parts.stream().distinct().count() == 1 ? parts.getFirst() : "PC " + parts.get(0) + ", 휴대폰 " + parts.get(1);
    }

    private static String percent(Banner banner, List<Banner> place, boolean phone) {
        int all = place.stream().filter(one -> showsOn(one, phone)).mapToInt(Banner::getShare).sum();
        return Math.round(100.0 * banner.getShare() / all) + "%";
    }
}
