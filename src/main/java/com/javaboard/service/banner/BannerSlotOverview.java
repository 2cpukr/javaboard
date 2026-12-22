package com.javaboard.service.banner;

import com.javaboard.domain.banner.BannerSlot;
import com.javaboard.domain.common.ShowingStatus;
import com.javaboard.dto.banner.BannerSlotView;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

/**
 * The admin list of banner slots ({@code /admin/banner-slots}): every {@link BannerSlot}, also an empty one, with
 * its groups and how many of their banners are showing now. Read only; groups and banners are changed on their own
 * screens.
 */
@Service
public class BannerSlotOverview {

    private final BannerGroupAdminService groups;
    private final BannerAdminService banners;
    private final BannerHoverSettings hovers;

    public BannerSlotOverview(BannerGroupAdminService groups, BannerAdminService banners, BannerHoverSettings hovers) {
        this.groups = groups;
        this.banners = banners;
        this.hovers = hovers;
    }

    @Transactional(readOnly = true)
    public List<BannerSlotView> slots() {
        var live = banners.findAll().stream()
                .filter(banner -> ShowingStatus.LIVE.name().equals(banner.status()))
                .collect(Collectors.groupingBy(banner -> banner.groupId(), Collectors.counting()));
        var bySlot = groups.findAll().stream().collect(Collectors.groupingBy(group -> group.slot()));
        var slots = new ArrayList<BannerSlotView>();
        for (var slot : Arrays.asList(BannerSlot.values())) {
            var inSlot = bySlot.getOrDefault(slot.name(), List.of()).stream()
                    .map(group -> new BannerSlotView.Group(group.id(), group.code(), group.name(), group.active(),
                            live.getOrDefault(group.id(), 0L), group.bannerCount()))
                    .toList();
            slots.add(new BannerSlotView(slot.name(), slot.label(), slot.where(), slot.siteHeaderOnly(),
                    hovers.of(slot).id(), inSlot,
                    inSlot.stream().mapToLong(BannerSlotView.Group::live).sum(),
                    inSlot.stream().mapToLong(BannerSlotView.Group::total).sum()));
        }
        return slots;
    }
}
