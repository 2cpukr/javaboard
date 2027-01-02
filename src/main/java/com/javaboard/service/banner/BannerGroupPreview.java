package com.javaboard.service.banner;

import com.javaboard.domain.banner.Banner;
import com.javaboard.domain.banner.BannerType;
import com.javaboard.dto.banner.GroupBannerView;
import com.javaboard.repository.banner.BannerRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

/**
 * What a banner group shows now, for the preview in the list of groups: its active banners inside their period in the order
 * of their places, also of a group that is switched off (it shows them once it is on). Nothing is counted.
 */
@Service
public class BannerGroupPreview {

    private final BannerGroupAdminService groups;
    private final BannerRepository banners;
    private final BannerImageStore images;
    private final List<PaidBanners> paid;

    public BannerGroupPreview(BannerGroupAdminService groups, BannerRepository banners, BannerImageStore images, List<PaidBanners> paid) {
        this.groups = groups;
        this.banners = banners;
        this.images = images;
        this.paid = paid;
    }

    @Transactional(readOnly = true)
    public List<GroupBannerView> banners(Long group) {
        groups.find(group);
        var now = Instant.now();
        var sold = paid.stream().flatMap(each -> each.paidBanners().stream()).toList();
        return banners.findByGroup_IdOrderBySortOrderAscIdAsc(group).stream().filter(banner -> banner.isShowingAt(now))
                .map(banner -> toView(banner, sold.contains(banner.getId()))).toList();
    }

    private GroupBannerView toView(Banner banner, boolean paid) {
        boolean image = banner.getType() == BannerType.IMAGE;
        boolean mobile = banner.getDevice().shows(true);
        return new GroupBannerView(banner.getName(), image ? images.shownUrl(banner.getImageFile()) : null,
                banner.getDevice().shows(false), mobile, mobile && image, paid);
    }
}
