package com.javaboard.service.banner;

import com.javaboard.domain.banner.Banner;
import com.javaboard.domain.banner.BannerSlot;
import com.javaboard.domain.banner.BannerType;
import com.javaboard.domain.common.ShowingStatus;
import com.javaboard.dto.banner.BannerStanding;
import com.javaboard.service.board.home.HomeBannerPlaces;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * For the admin lists: which of the banners that are switched on visitors really see, in each place of their group
 * ({@link BannerStanding}). A place shows one banner at a time ({@link SiteBanners}), so in a slot that keeps its first
 * one the others wait behind it.
 */
@Component
public class BannerStandings {

    private final BannerSlotSettings slots;
    private final HomeBannerPlaces home;

    public BannerStandings(BannerSlotSettings slots, HomeBannerPlaces home) {
        this.slots = slots;
        this.home = home;
    }

    /** By banner id, of every banner; {@code banners} are in the order a slot shows them. */
    Map<Long, BannerStanding> of(List<Banner> banners, Instant now) {
        var live = banners.stream().filter(banner -> banner.getGroup().isActive() && banner.isShowingAt(now)).toList();
        var placed = live.stream().map(Banner::getGroup).filter(group -> group.showsIn(BannerSlot.HOME_COLUMN))
                .map(group -> group.getCode()).distinct().collect(Collectors.toMap(Function.identity(), home::count));
        var standings = new HashMap<Long, BannerStanding>();
        for (var banner : banners) {
            boolean showing = live.contains(banner);
            String waiting = groupIsOff(banner, now) ? "그룹 꺼짐" : null;
            standings.put(banner.getId(), new BannerStanding(banner.getGroup().getSlots().stream()
                    .map(slot -> showing ? place(slot, banner, live, placed) : new BannerStanding.Place(slot, waiting, null)).toList()));
        }
        return standings;
    }

    /** Whether nothing but its group keeps it off the site, now or once its period begins. */
    private static boolean groupIsOff(Banner banner, Instant now) {
        var alone = ShowingStatus.of(banner.isActive(), banner.getStartsAt(), banner.getEndsAt(), now);
        return !banner.getGroup().isActive() && (alone == ShowingStatus.LIVE || alone == ShowingStatus.SCHEDULED);
    }

    private BannerStanding.Place place(BannerSlot slot, Banner banner, List<Banner> live, Map<String, Integer> placed) {
        String group = banner.getGroup().getCode();
        String hidden = slots.off().contains(slot) ? "위치 꺼짐"
                : slot == BannerSlot.HOME_COLUMN && placed.get(group) == 0 ? "자리 없음"
                : phones(slot, banner).findAny().isEmpty() ? "휴대폰엔 없는 위치" : null;
        if (hidden != null) {
            return new BannerStanding.Place(slot, hidden, null);
        }
        // Between the home page's boxes a group has places of its own; elsewhere every group of the slot shares one.
        var together = live.stream().filter(one -> slot == BannerSlot.HOME_COLUMN ? one.getGroup().getCode().equals(group)
                : one.getGroup().showsIn(slot)).toList();
        if (slots.fixed().contains(slot)) {
            boolean covered = covered(slot, banner, together.subList(0, together.indexOf(banner)));
            return new BannerStanding.Place(slot, covered ? "앞 배너에 가려짐" : null, null);
        }
        return new BannerStanding.Place(slot, null, percent(slot, banner, together));
    }

    /** The devices that show it: computers ({@code false}), phones ({@code true}). */
    private static Stream<Boolean> phones(BannerSlot slot, Banner banner) {
        return Stream.of(false, true).filter(phone -> showsOn(slot, banner, phone));
    }

    private static boolean showsOn(BannerSlot slot, Banner banner, boolean phone) {
        return banner.getDevice().shows(phone) && (!phone || slot.onPhones());
    }

    /** Whether one before it shows wherever it would. An AdSense unit leaves members' pages and the app to the next image. */
    private static boolean covered(BannerSlot slot, Banner banner, List<Banner> before) {
        return phones(slot, banner).allMatch(phone -> before.stream().anyMatch(one -> showsOn(slot, one, phone)
                && (one.getType() == BannerType.IMAGE || banner.getType() == BannerType.ADSENSE)));
    }

    /** Its part of the shares on the devices that show it; both named when they differ. */
    private static String percent(BannerSlot slot, Banner banner, List<Banner> together) {
        var parts = phones(slot, banner).map(phone -> percent(slot, banner, together, phone)).toList();
        return parts.stream().distinct().count() == 1 ? parts.getFirst() : "PC " + parts.get(0) + ", 휴대폰 " + parts.get(1);
    }

    private static String percent(BannerSlot slot, Banner banner, List<Banner> together, boolean phone) {
        int all = together.stream().filter(one -> showsOn(slot, one, phone)).mapToInt(Banner::getShare).sum();
        return Math.round(100.0 * banner.getShare() / all) + "%";
    }
}
