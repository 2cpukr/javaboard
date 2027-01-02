package com.javaboard.service.banner;

import com.javaboard.domain.banner.Banner;
import com.javaboard.domain.banner.BannerDevice;
import com.javaboard.domain.banner.BannerScreen;
import com.javaboard.domain.banner.BannerSlot;
import com.javaboard.domain.banner.BannerType;
import com.javaboard.domain.common.ShowingStatus;
import com.javaboard.dto.banner.BannerStanding;
import com.javaboard.service.board.home.HomeBannerPlaces;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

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
        var live = banners.stream().filter(banner -> banner.isOnSiteAt(now)).toList();
        var standings = new HashMap<Long, BannerStanding>();
        for (var banner : banners) {
            boolean showing = live.contains(banner);
            String waiting = waiting(banner, now);
            standings.put(banner.getId(), new BannerStanding(banner.getGroup().getSlots().stream()
                    .map(slot -> showing ? place(slot, banner, live) : new BannerStanding.Place(slot, only(slot, banner), waiting, null)).toList(), waiting));
        }
        return standings;
    }

    /** Why its group alone keeps it off the site, now or once its period begins; {@code null} when that does not. */
    private static String waiting(Banner banner, Instant now) {
        var alone = ShowingStatus.of(banner.isActive(), banner.getStartsAt(), banner.getEndsAt(), now);
        if (alone != ShowingStatus.LIVE && alone != ShowingStatus.SCHEDULED) {
            return null;
        }
        var group = banner.getGroup();
        return switch (ShowingStatus.of(group.isActive(), group.getStartsAt(), group.getEndsAt(), now)) {
            case OFF -> "그룹 꺼짐";
            case ENDED -> group.isActive() ? "그룹 기간 끝남" : "그룹 꺼짐";
            case SCHEDULED -> "그룹 시작 전";
            case LIVE -> group.getSlots().isEmpty() ? "나올 곳 없음" : null;
        };
    }

    /** The screens its group is put there for, when the slot is on others too. */
    private static String only(BannerSlot slot, Banner banner) {
        var screens = slot.screens().stream().filter(screen -> banner.getGroup().showsIn(slot, screen)).toList();
        return screens.equals(slot.screens()) ? null : BannerScreen.labels(screens);
    }

    private BannerStanding.Place place(BannerSlot slot, Banner banner, List<Banner> live) {
        String hidden = hidden(slot, banner);
        if (hidden != null) {
            return new BannerStanding.Place(slot, only(slot, banner), hidden, null);
        }
        // Between the home page's boxes a group has places of its own; elsewhere every group of the slot shares one.
        var together = live.stream().filter(one -> slot == BannerSlot.HOME_COLUMN
                ? one.getGroup().getCode().equals(banner.getGroup().getCode()) : one.getGroup().showsIn(slot)).toList();
        boolean fixed = slots.fixed().contains(slot);
        return new BannerStanding.Place(slot, only(slot, banner),
                fixed && covered(slot, banner, together.subList(0, together.indexOf(banner))) ? "앞 배너에 가려짐" : null,
                fixed ? null : percent(slot, banner, together));
    }

    /** Why no screen shows the slot's banners of this device and group; {@code null} when one does. */
    private String hidden(BannerSlot slot, Banner banner) {
        if (slots.off().contains(slot)) {
            return "위치 꺼짐";
        }
        if (!screens(slot, banner).isEmpty()) {
            return null;
        }
        if (slot.screens().stream().noneMatch(screen -> put(slot, banner, screen))) {
            return !slot.onPhones() ? "휴대폰엔 없는 위치" : banner.getDevice() == BannerDevice.PC ? "PC 자리 없음" : "모바일 자리 없음";
        }
        return slot == BannerSlot.HOME_COLUMN ? "나올 곳 없음" : "앱엔 애드센스 안 나옴";
    }

    /** The kinds of screens that show it in the slot; the app has no AdSense units. */
    private List<BannerScreen> screens(BannerSlot slot, Banner banner) {
        return slot.screens().stream().filter(screen -> showsOn(slot, banner, screen)).toList();
    }

    private boolean showsOn(BannerSlot slot, Banner banner, BannerScreen screen) {
        return put(slot, banner, screen) && (screen != BannerScreen.APP || banner.getType() == BannerType.IMAGE)
                && (slot != BannerSlot.HOME_COLUMN || home.count(banner.getGroup().getCode(), screen) > 0);
    }

    /** Whether its group is put there for such a screen and the banner is for the device. */
    private static boolean put(BannerSlot slot, Banner banner, BannerScreen screen) {
        return banner.getGroup().showsIn(slot, screen) && banner.getDevice().shows(screen != BannerScreen.PC);
    }

    /** Whether one before it shows wherever it would. An AdSense unit leaves members' pages to the next image. */
    private boolean covered(BannerSlot slot, Banner banner, List<Banner> before) {
        return screens(slot, banner).stream().allMatch(screen -> before.stream().anyMatch(one -> showsOn(slot, one, screen)
                && (one.getType() == BannerType.IMAGE || banner.getType() == BannerType.ADSENSE)));
    }

    /** Its part of the shares on the screens that show it, with their names when they differ. */
    private String percent(BannerSlot slot, Banner banner, List<Banner> together) {
        var parts = screens(slot, banner).stream()
                .collect(Collectors.groupingBy(screen -> percent(slot, banner, together, screen), LinkedHashMap::new, Collectors.toList()));
        return parts.size() == 1 ? parts.keySet().iterator().next()
                : parts.entrySet().stream().map(part -> BannerScreen.labels(part.getValue()) + " " + part.getKey()).collect(Collectors.joining(", "));
    }

    private String percent(BannerSlot slot, Banner banner, List<Banner> together, BannerScreen screen) {
        int all = together.stream().filter(one -> showsOn(slot, one, screen)).mapToInt(Banner::getShare).sum();
        return Math.round(100.0 * banner.getShare() / all) + "%";
    }
}
