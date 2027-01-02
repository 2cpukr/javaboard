package com.javaboard.service.banner;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.banner.BannerGroup;
import com.javaboard.repository.banner.BannerGroupRepository;
import com.javaboard.repository.banner.BannerRepository;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.system.JobLabel;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

/**
 * Has what was sold in a banner group ({@link BannerSales}) go on in the copy that follows it, so that the banners
 * somebody paid for stay on the site: the copy has those there were when it was made, and gets those sold since once the
 * copy shows and the group it was made from does not, with a place in common; what is for sale then sells in the copy.
 * Looked at after every change of a group and, for those whose time comes, every minute ({@code
 * javaboard.banner.handover-cron}). The group left behind then waits to take over in its turn: switching back has them
 * go on there.
 */
@Service
public class BannerGroupHandover {

    private final BannerGroupRepository groups;
    private final BannerRepository banners;
    private final ObjectProvider<BannerSales> sales;
    private final AuditRecorder auditRecorder;
    private final ApplicationEventPublisher events;

    /** The sellers are looked up when needed: they know the groups themselves. */
    BannerGroupHandover(BannerGroupRepository groups, BannerRepository banners, ObjectProvider<BannerSales> sales,
                        AuditRecorder auditRecorder, ApplicationEventPublisher events) {
        this.groups = groups;
        this.banners = banners;
        this.sales = sales;
        this.auditRecorder = auditRecorder;
        this.events = events;
    }

    @Scheduled(cron = "${javaboard.banner.handover-cron:45 * * * * *}")
    @JobLabel(value = "배너 그룹 이어받기", frequent = true)
    @Transactional
    public void run() {
        var sellers = sales.stream().toList();
        if (sellers.isEmpty()) {
            return;
        }
        var now = Instant.now();
        for (var group : groups.findByReplacesNotNullAndActiveTrueOrderByIdAsc()) {
            var before = groups.findById(group.getReplaces()).orElseThrow();
            if (group.isShowingAt(now) && !before.isShowingAt(now) && group.getSpots().stream().anyMatch(before.getSpots()::contains)) {
                hand(before, group, sellers);
            }
        }
    }

    private void hand(BannerGroup before, BannerGroup after, List<BannerSales> sellers) {
        int joined = 0;
        for (var seller : sellers) {
            if (!seller.moveTo(before.getId(), after.getId())) {
                continue;
            }
            // Read after the seller moved, which keeps it from putting another one in the group left behind meanwhile.
            for (var banner : banners.findAllWithGroups(seller.soldBanners())) {
                if (banner.getGroups().contains(before) && banner.join(after)) {
                    joined++;
                }
            }
        }
        groups.findByReplaces(before.getId()).forEach(other -> other.replace(after.getId()));
        after.replace(null);
        before.replace(after.getId());
        auditRecorder.recordSystemAction(AuditAction.BANNER_GROUP_UPDATE, String.valueOf(after.getId()),
                "from=" + before.getId() + ", paid=" + joined);
        events.publishEvent(new BannersChangedEvent());
    }
}
