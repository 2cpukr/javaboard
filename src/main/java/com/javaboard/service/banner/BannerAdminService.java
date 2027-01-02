package com.javaboard.service.banner;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.banner.Banner;
import com.javaboard.domain.banner.BannerGroup;
import com.javaboard.domain.banner.BannerType;
import com.javaboard.domain.banner.DeletedBanner;
import com.javaboard.domain.common.ShowingStatus;
import com.javaboard.dto.banner.BannerAdminView;
import com.javaboard.dto.banner.BannerStanding;
import com.javaboard.dto.banner.BannerRequest;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.banner.DeletedBannerRepository;
import com.javaboard.repository.banner.BannerRepository;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.common.LinkUrls;
import com.javaboard.service.common.ShowingPeriod;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Banners ({@code banners}), on the admin menu {@value #MENU}. An image banner needs an uploaded image
 * ({@link BannerImageStore}) and may link to an http(s) address; an AdSense banner needs its publisher and slot ids.
 * The period is entered in the service time zone. Deleting a banner deletes its image; its statistics stay
 * ({@link DeletedBanner}). A banner somebody paid for is not changed here while it is up or to come ({@link BannerSalesDesk}). Every change is audited in the same transaction and refreshes the banners of the site pages.
 */
@Service
public class BannerAdminService {

    public static final String MENU = "banners";

    private final BannerRepository banners;
    private final DeletedBannerRepository deletedBanners;
    private final BannerGroupAdminService groups;
    private final BannerImageStore images;
    private final AuditRecorder auditRecorder;
    private final DisplayTime displayTime;
    private final BannerStandings standings;
    private final BannerSalesDesk sold;
    private final ApplicationEventPublisher events;

    public BannerAdminService(BannerRepository banners, DeletedBannerRepository deletedBanners, BannerGroupAdminService groups,
                              BannerImageStore images, AuditRecorder auditRecorder, DisplayTime displayTime,
                              BannerStandings standings, BannerSalesDesk sold, ApplicationEventPublisher events) {
        this.banners = banners;
        this.deletedBanners = deletedBanners;
        this.groups = groups;
        this.images = images;
        this.auditRecorder = auditRecorder;
        this.displayTime = displayTime;
        this.standings = standings;
        this.sold = sold;
        this.events = events;
    }

    /** Every banner in display order (by the group it goes by: its first slot, the group, the banner). */
    @Transactional(readOnly = true)
    public List<BannerAdminView> findAll() {
        var now = Instant.now();
        var inOrder = banners.findAllInOrder();
        var seen = standings.of(inOrder, now);
        return inOrder.stream().sorted(Comparator.comparing(banner -> banner.groupAt(now), BannerGroup.BY_PLACE.thenComparing(BannerGroup::getId)))
                .map(banner -> toView(banner, now, seen.get(banner.getId()))).toList();
    }

    @Transactional
    public BannerAdminView create(BannerRequest request) {
        var banner = new Banner(groups.find(request.groupIds().getFirst()), request.name());
        apply(banner, request);
        banner = banners.saveAndFlush(banner);
        auditRecorder.recordAdminAction(AuditAction.BANNER_CREATE, String.valueOf(banner.getId()),
                "type=" + banner.getType());
        events.publishEvent(new BannersChangedEvent());
        return toView(banner, Instant.now(), null);
    }

    @Transactional
    public BannerAdminView update(Long id, BannerRequest request) {
        var banner = findOwn(id);
        String previousImage = banner.getImageFile();
        apply(banner, request);
        if (previousImage != null && !previousImage.equals(banner.getImageFile())) {
            images.deleteAfterCommit(previousImage);
        }
        auditRecorder.recordAdminAction(AuditAction.BANNER_UPDATE, String.valueOf(id), "type=" + banner.getType());
        events.publishEvent(new BannersChangedEvent());
        return toView(banner, Instant.now(), null);
    }

    /** Switches a banner on or off (the list's switch); nothing happens when it is so already. */
    @Transactional
    public void turn(Long id, boolean on) {
        if (findOwn(id).turn(on)) {
            auditRecorder.recordAdminAction(AuditAction.BANNER_UPDATE, String.valueOf(id), "active=" + on);
            events.publishEvent(new BannersChangedEvent());
        }
    }

    @Transactional
    public void delete(Long id) {
        var banner = findOwn(id);
        deletedBanners.save(new DeletedBanner(banner, Instant.now()));
        banners.delete(banner);
        images.deleteAfterCommit(banner.getImageFile());
        auditRecorder.recordAdminAction(AuditAction.BANNER_DELETE, String.valueOf(id));
        events.publishEvent(new BannersChangedEvent());
    }

    /** One an administrator may change here: not a banner somebody paid for ({@link BannerSalesDesk}). */
    private Banner findOwn(Long id) {
        sold.refuse(id);
        return banners.findById(id)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "배너를 찾을 수 없습니다."));
    }

    private void apply(Banner banner, BannerRequest request) {
        var period = new ShowingPeriod(displayTime.toInstant(request.startsAt()), displayTime.toInstant(request.endsAt()));
        banner.place(request.groupIds().stream().distinct().map(groups::find).toList(), request.name(), request.device(), period.startsAt(), period.endsAt(),
                request.sortOrder(), request.share(), request.active());
        if (request.type() == BannerType.IMAGE) {
            if (request.imageFile() == null || !images.exists(request.imageFile())) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, "imageFile", "배너 이미지를 올려 주세요.");
            }
            banner.showImage(request.imageFile(), request.imageAlt(), LinkUrls.checked(request.linkUrl()),
                    request.openInNewWindow());
        } else {
            if (request.adsenseClient() == null) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, "adsenseClient", "게시자 ID를 입력하세요.");
            }
            if (request.adsenseSlot() == null) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, "adsenseSlot", "광고 단위 ID를 입력하세요.");
            }
            banner.showAdSense(request.adsenseClient(), request.adsenseSlot());
        }
    }

    /** Where it stands on the site: the period of the group it goes by is its own too. */
    private static ShowingStatus status(Banner banner, Instant now) {
        var group = banner.groupAt(now);
        var own = ShowingStatus.of(banner.isActive() && group.isActive(), banner.getStartsAt(), banner.getEndsAt(), now);
        var groups = group.statusAt(now);
        return own == ShowingStatus.LIVE || own == ShowingStatus.SCHEDULED && groups == ShowingStatus.ENDED ? groups : own;
    }

    private BannerAdminView toView(Banner banner, Instant now, BannerStanding standing) {
        var goesBy = banner.groupAt(now);
        var inGroups = banner.getGroups().stream()
                .map(group -> new BannerAdminView.InGroup(group.getId(), group.getName(), group.statusAt(now).name(), group == goesBy || group.isShowingAt(now)))
                .sorted(Comparator.comparing(BannerAdminView.InGroup::main).reversed()).toList();
        String status = status(banner, now).name();
        return new BannerAdminView(banner.getId(), inGroups, banner.getName(), banner.getType().name(), banner.getType().label(), banner.getImageFile(),
                BannerImageStore.url(banner.getImageFile()), Objects.toString(banner.getImageAlt(), ""),
                Objects.toString(banner.getLinkUrl(), ""), banner.isOpenInNewWindow(),
                Objects.toString(banner.getAdsenseClient(), ""), Objects.toString(banner.getAdsenseSlot(), ""),
                banner.getDevice().name(), banner.getDevice().label(),
                displayTime.periodStart(banner.getStartsAt()), displayTime.periodEnd(banner.getEndsAt()),
                displayTime.toInput(banner.getStartsAt()), displayTime.toInput(banner.getEndsAt()), banner.getSortOrder(),
                banner.getShare(), banner.isActive(), status, standing);
    }
}
