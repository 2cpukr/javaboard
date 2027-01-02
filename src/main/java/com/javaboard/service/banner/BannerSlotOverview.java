package com.javaboard.service.banner;

import com.javaboard.domain.banner.BannerSlot;
import com.javaboard.domain.common.ShowingStatus;
import com.javaboard.dto.banner.BannerSlotView;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Function;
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
    private final BannerSlotSettings switches;
    private final BannerSalesDesk sold;

    public BannerSlotOverview(BannerGroupAdminService groups, BannerAdminService banners, BannerHoverSettings hovers,
                              BannerSlotSettings switches, BannerSalesDesk sold) {
        this.groups = groups;
        this.banners = banners;
        this.hovers = hovers;
        this.switches = switches;
        this.sold = sold;
    }

    @Transactional(readOnly = true)
    public List<BannerSlotView> slots() {
        var shown = banners.findAll().stream().filter(banner -> ShowingStatus.LIVE.name().equals(banner.status())).toList();
        var all = groups.findAll();
        var paid = sold.paid();
        var slots = new ArrayList<BannerSlotView>();
        for (var slot : Arrays.asList(BannerSlot.values())) {
            boolean on = !switches.off().contains(slot);
            var live = shown.stream().flatMap(banner -> banner.standing().seenIn(slot).stream())
                    .collect(Collectors.groupingBy(Function.identity(), Collectors.counting()));
            var inSlot = all.stream().filter(group -> group.slots().contains(slot))
                    .map(group -> new BannerSlotView.Group(group.id(), group.code(), group.name(), group.status(), group.only(slot),
                            slot != BannerSlot.HOME_COLUMN || !group.unplaced(), live.getOrDefault(group.id(), 0L), group.bannerCount()))
                    .toList();
            slots.add(new BannerSlotView(slot.name(), slot.label(), slot.where(), slot.onPhones(), slot.inApp(), on,
                    !switches.fixed().contains(slot), hovers.of(slot).id(), inSlot, inSlot.stream().mapToLong(BannerSlotView.Group::live).sum(),
                    on ? sold.telling(paid.stream().filter(one -> one.group().showsIn(slot)).toList(), "이 위치에") : null));
        }
        return slots;
    }
}
