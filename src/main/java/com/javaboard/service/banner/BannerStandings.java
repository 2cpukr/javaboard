package com.javaboard.service.banner;

import com.javaboard.domain.banner.Banner;
import com.javaboard.domain.banner.BannerDevice;
import com.javaboard.domain.banner.BannerInGroup;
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
 * For the admin lists: which of the banners that are switched on visitors really see, in each place of their groups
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

    /** By banner id, of every banner; {@code banners} are in the order of their numbers. */
    Map<Long, BannerStanding> of(List<Banner> banners, Instant now) {
        var live = BannerInGroup.inOrder(banners).stream().filter(one -> one.isOnSiteAt(now)).toList();
        var liveOf = live.stream().collect(Collectors.groupingBy(BannerInGroup::banner));
        var standings = new HashMap<Long, BannerStanding>();
        for (var banner : banners) {
            var goesBy = new BannerInGroup(banner.groupAt(now), banner);
            String waiting = waiting(goesBy, now);
            var places = liveOf.containsKey(banner)
                    ? liveOf.get(banner).stream().flatMap(one -> one.group().getSlots().stream().map(slot -> place(slot, one, live)))
                    : goesBy.group().getSlots().stream().map(slot -> place(slot, goesBy, waiting, null));
            standings.put(banner.getId(), new BannerStanding(places.toList(), waiting));
        }
        return standings;
    }

    /** Why its group alone keeps it off the site, now or once its period begins; {@code null} when that does not. */
    private static String waiting(BannerInGroup one, Instant now) {
        var banner = one.banner();
        var alone = ShowingStatus.of(banner.isActive(), banner.getStartsAt(), banner.getEndsAt(), now);
        if (alone != ShowingStatus.LIVE && alone != ShowingStatus.SCHEDULED) {
            return null;
        }
        var group = one.group();
        return switch (group.statusAt(now)) {
            case OFF -> "그룹 꺼짐";
            case ENDED -> group.isActive() ? "그룹 기간 끝남" : "그룹 꺼짐";
            case SCHEDULED -> "그룹 시작 전";
            case LIVE -> group.getSlots().isEmpty() ? "나올 곳 없음" : null;
        };
    }

    /** The screens its group is put there for, when the slot is on others too. */
    private static String only(BannerSlot slot, BannerInGroup banner) {
        var screens = slot.screens().stream().filter(screen -> banner.group().showsIn(slot, screen)).toList();
        return screens.equals(slot.screens()) ? null : BannerScreen.labels(screens);
    }

    private static BannerStanding.Place place(BannerSlot slot, BannerInGroup banner, String hidden, String percent) {
        return new BannerStanding.Place(banner.group().getId(), slot, only(slot, banner), hidden, percent);
    }

    private BannerStanding.Place place(BannerSlot slot, BannerInGroup banner, List<BannerInGroup> live) {
        String hidden = hidden(slot, banner);
        if (hidden != null) {
            return place(slot, banner, hidden, null);
        }
        // Between the home page's boxes a group has places of its own; elsewhere every group of the slot shares one.
        var together = live.stream().filter(one -> slot == BannerSlot.HOME_COLUMN
                ? one.group().getCode().equals(banner.group().getCode()) : one.group().showsIn(slot)).toList();
        boolean fixed = slots.fixed().contains(slot);
        return place(slot, banner,
                fixed && covered(slot, banner, together.subList(0, together.indexOf(banner))) ? "앞 배너에 가려짐" : null,
                fixed ? null : percent(slot, banner, together));
    }

    /** Why no screen shows the slot's banners of this device and group; {@code null} when one does. */
    private String hidden(BannerSlot slot, BannerInGroup banner) {
        if (slots.off().contains(slot)) {
            return "위치 꺼짐";
        }
        if (!screens(slot, banner).isEmpty()) {
            return null;
        }
        if (slot.screens().stream().noneMatch(screen -> put(slot, banner, screen))) {
            return !slot.onPhones() ? "휴대폰엔 없는 위치" : banner.banner().getDevice() == BannerDevice.PC ? "PC 자리 없음" : "모바일 자리 없음";
        }
        return slot == BannerSlot.HOME_COLUMN ? "나올 곳 없음" : "앱엔 애드센스 안 나옴";
    }

    /** The kinds of screens that show it in the slot; the app has no AdSense units. */
    private List<BannerScreen> screens(BannerSlot slot, BannerInGroup banner) {
        return slot.screens().stream().filter(screen -> showsOn(slot, banner, screen)).toList();
    }

    private boolean showsOn(BannerSlot slot, BannerInGroup banner, BannerScreen screen) {
        return put(slot, banner, screen) && (screen != BannerScreen.APP || banner.banner().getType() == BannerType.IMAGE)
                && (slot != BannerSlot.HOME_COLUMN || home.count(banner.group().getCode(), screen) > 0);
    }

    /** Whether its group is put there for such a screen and the banner is for the device. */
    private static boolean put(BannerSlot slot, BannerInGroup banner, BannerScreen screen) {
        return banner.group().showsIn(slot, screen) && banner.banner().getDevice().shows(screen != BannerScreen.PC);
    }

    /** Whether one before it shows wherever it would. An AdSense unit leaves members' pages to the next image. */
    private boolean covered(BannerSlot slot, BannerInGroup banner, List<BannerInGroup> before) {
        return screens(slot, banner).stream().allMatch(screen -> before.stream().anyMatch(one -> showsOn(slot, one, screen)
                && (one.banner().getType() == BannerType.IMAGE || banner.banner().getType() == BannerType.ADSENSE)));
    }

    /** Its part of the shares on the screens that show it, with their names when they differ. */
    private String percent(BannerSlot slot, BannerInGroup banner, List<BannerInGroup> together) {
        var parts = screens(slot, banner).stream()
                .collect(Collectors.groupingBy(screen -> percent(slot, banner, together, screen), LinkedHashMap::new, Collectors.toList()));
        return parts.size() == 1 ? parts.keySet().iterator().next()
                : parts.entrySet().stream().map(part -> BannerScreen.labels(part.getValue()) + " " + part.getKey()).collect(Collectors.joining(", "));
    }

    private String percent(BannerSlot slot, BannerInGroup banner, List<BannerInGroup> together, BannerScreen screen) {
        int all = together.stream().filter(one -> showsOn(slot, one, screen)).mapToInt(one -> one.banner().getShare()).sum();
        return Math.round(100.0 * banner.banner().getShare() / all) + "%";
    }
}
