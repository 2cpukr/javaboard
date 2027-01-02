package com.javaboard.domain.banner;

import java.time.Instant;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;

/**
 * A banner in one of its groups, which is how a place shows it: a banner in several groups is in each of their places while
 * that group shows.
 */
public record BannerInGroup(BannerGroup group, Banner banner) {

    /** As one place shows them: the group, then the banner's number in it, the older first; one not saved yet is the last of its number. */
    private static final Comparator<BannerInGroup> IN_ORDER = Comparator.<BannerInGroup, Long>comparing(each -> each.group.getId())
            .thenComparing(each -> each.banner.getSortOrder())
            .thenComparing(each -> each.banner.getId(), Comparator.nullsLast(Comparator.naturalOrder()));

    /** Every banner in each of its groups, in the order one place shows them. */
    public static List<BannerInGroup> inOrder(Collection<Banner> banners) {
        return banners.stream().flatMap(banner -> banner.getGroups().stream().map(group -> new BannerInGroup(group, banner))).sorted(IN_ORDER).toList();
    }

    public boolean isOnSiteAt(Instant now) {
        return group.isShowingAt(now) && banner.isShowingAt(now);
    }
}
