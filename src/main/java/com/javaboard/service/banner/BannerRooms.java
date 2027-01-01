package com.javaboard.service.banner;

import com.javaboard.domain.banner.Banner;
import com.javaboard.domain.banner.BannerDevice;
import com.javaboard.repository.banner.BannerGroupRepository;
import com.javaboard.repository.banner.BannerRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * For a module that sells banner places ({@link BannerSales}): whether a banner put in a group now would be seen, beside which
 * others, and whether those it put up are.
 */
@Service
public class BannerRooms {

    private final BannerGroupRepository groups;
    private final BannerRepository banners;
    private final BannerStandings standings;
    private final BannerSlotSettings slots;

    public BannerRooms(BannerGroupRepository groups, BannerRepository banners, BannerStandings standings, BannerSlotSettings slots) {
        this.groups = groups;
        this.banners = banners;
        this.standings = standings;
        this.slots = slots;
    }

    /**
     * @param hidden why no visitor would see an image banner in the group, as the banner list says it ({@code 위치 꺼짐}); {@code null} when some would
     * @param fixed  whether one of its places keeps its first banner, so that only one is seen there
     * @param others the group's banners that are switched on and not over, but for those left out
     */
    public record Room(String hidden, boolean fixed, List<Other> others) {
    }

    /** A banner that takes turns with the module's: how often ({@link Banner#EVEN_SHARE}) and when; either end may be open ({@code null}). */
    public record Other(int share, Instant startsAt, Instant endsAt) {
    }

    /** By id, of the groups there are among {@code groupIds}; {@code own} are the module's banners, which are left out. */
    @Transactional(readOnly = true)
    public Map<Long, Room> of(Collection<Long> groupIds, Collection<Long> own) {
        var rooms = new HashMap<Long, Room>();
        var now = Instant.now();
        for (var group : groups.findAllById(groupIds)) {
            var others = banners.findByGroup_IdOrderBySortOrderAscIdAsc(group.getId()).stream()
                    .filter(banner -> banner.isActive() && !own.contains(banner.getId()) && (banner.getEndsAt() == null || now.isBefore(banner.getEndsAt())))
                    .toList();
            var one = new Banner(group, "");
            one.place(group, "", BannerDevice.ALL, null, null, 0, Banner.EVEN_SHARE, true);
            one.showImage(null, null, null, false);
            // Where it would stand: behind those of its number that are there already.
            var all = new ArrayList<>(others);
            all.add((int) others.stream().filter(banner -> banner.getSortOrder() <= 0).count(), one);
            rooms.put(group.getId(), new Room(standings.of(all, now).get(null).hidden(),
                    group.getSlots().stream().anyMatch(slot -> slots.fixed().contains(slot) && !slots.off().contains(slot)),
                    others.stream().map(banner -> new Other(banner.getShare(), banner.getStartsAt(), banner.getEndsAt())).toList()));
        }
        return rooms;
    }

    /** By id: why no visitor sees a banner of {@code bannerIds} that should show now, also one that was deleted. Those seen are left out. */
    @Transactional(readOnly = true)
    public Map<Long, String> hidden(Collection<Long> bannerIds) {
        if (bannerIds.isEmpty()) {
            return Map.of();
        }
        var now = Instant.now();
        var hidden = new HashMap<Long, String>();
        var all = banners.findAllInOrder();
        var seen = standings.of(all, now);
        for (var banner : all) {
            boolean due = (banner.getStartsAt() == null || !now.isBefore(banner.getStartsAt())) && (banner.getEndsAt() == null || now.isBefore(banner.getEndsAt()));
            if (bannerIds.contains(banner.getId()) && due) {
                var why = banner.isActive() ? seen.get(banner.getId()).hidden() : "배너 꺼짐";
                if (why != null) {
                    hidden.put(banner.getId(), why);
                }
            }
        }
        bannerIds.stream().filter(id -> !seen.containsKey(id)).forEach(id -> hidden.put(id, "지운 배너"));
        return hidden;
    }
}
