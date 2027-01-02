package com.javaboard.service.banner;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.banner.Banner;
import com.javaboard.domain.banner.BannerGroup;
import com.javaboard.domain.banner.BannerType;
import com.javaboard.repository.banner.BannerRepository;
import com.javaboard.service.audit.AuditRecorder;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.HashSet;

/**
 * Copies the banners of a group into one made as its copy, each with a picture file of its own. Left out are those that are
 * over, those without their picture, and those somebody paid for: these move to the copy when it takes over
 * ({@link BannerGroupHandover}).
 */
@Component
class BannerGroupCopies {

    private final BannerRepository banners;
    private final BannerImageStore images;
    private final ObjectProvider<PaidBanners> paid;
    private final ObjectProvider<BannerSales> sales;
    private final AuditRecorder auditRecorder;

    /** The sellers are looked up when needed: they know the groups themselves. */
    BannerGroupCopies(BannerRepository banners, BannerImageStore images, ObjectProvider<PaidBanners> paid, ObjectProvider<BannerSales> sales,
                      AuditRecorder auditRecorder) {
        this.banners = banners;
        this.images = images;
        this.paid = paid;
        this.sales = sales;
        this.auditRecorder = auditRecorder;
    }

    /** How many were copied. */
    @Transactional(propagation = Propagation.MANDATORY)
    public long copy(BannerGroup from, BannerGroup to) {
        var now = Instant.now();
        var sold = new HashSet<Long>();
        paid.forEach(each -> sold.addAll(each.paidBanners()));
        sales.forEach(each -> sold.addAll(each.soldBanners()));
        var copied = banners.findByGroup_IdOrderBySortOrderAscIdAsc(from.getId()).stream()
                .filter(banner -> (banner.getEndsAt() == null || now.isBefore(banner.getEndsAt())) && !sold.contains(banner.getId())
                        && (banner.getType() != BannerType.IMAGE || images.exists(banner.getImageFile())))
                .map(banner -> copy(banner, to)).toList();
        banners.saveAllAndFlush(copied).forEach(banner -> auditRecorder.recordAdminAction(AuditAction.BANNER_CREATE,
                String.valueOf(banner.getId()), "type=" + banner.getType()));
        return copied.size();
    }

    private Banner copy(Banner banner, BannerGroup to) {
        return banner.copyTo(to, banner.getType() == BannerType.IMAGE ? images.copy(banner.getImageFile()) : null);
    }
}
