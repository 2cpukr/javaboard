package com.javaboard.service.banner;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.banner.Banner;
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
 * ({@link DeletedBanner}). Every change is audited in the same transaction and refreshes the banners of the site pages.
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
    private final ApplicationEventPublisher events;

    public BannerAdminService(BannerRepository banners, DeletedBannerRepository deletedBanners, BannerGroupAdminService groups,
                              BannerImageStore images, AuditRecorder auditRecorder, DisplayTime displayTime,
                              BannerStandings standings, ApplicationEventPublisher events) {
        this.banners = banners;
        this.deletedBanners = deletedBanners;
        this.groups = groups;
        this.images = images;
        this.auditRecorder = auditRecorder;
        this.displayTime = displayTime;
        this.standings = standings;
        this.events = events;
    }

    /** Every banner in display order (slot as {@link com.javaboard.domain.banner.BannerSlot} lists them, group, banner). */
    @Transactional(readOnly = true)
    public List<BannerAdminView> findAll() {
        var now = Instant.now();
        var inOrder = banners.findAllInOrder().stream()
                .sorted(Comparator.comparing((Banner banner) -> banner.getGroup().getSlot())).toList();
        var seen = standings.of(inOrder, now);
        return inOrder.stream().map(banner -> toView(banner, now, seen.getOrDefault(banner.getId(), BannerStanding.PLAIN))).toList();
    }

    @Transactional
    public BannerAdminView create(BannerRequest request) {
        var banner = new Banner(groups.find(request.groupId()), request.name());
        apply(banner, request);
        banner = banners.saveAndFlush(banner);
        auditRecorder.recordAdminAction(AuditAction.BANNER_CREATE, String.valueOf(banner.getId()),
                "type=" + banner.getType());
        events.publishEvent(new BannersChangedEvent());
        return toView(banner, Instant.now(), null);
    }

    @Transactional
    public BannerAdminView update(Long id, BannerRequest request) {
        var banner = find(id);
        String previousImage = banner.getImageFile();
        apply(banner, request);
        if (previousImage != null && !previousImage.equals(banner.getImageFile())) {
            images.deleteAfterCommit(previousImage);
        }
        auditRecorder.recordAdminAction(AuditAction.BANNER_UPDATE, String.valueOf(id), "type=" + banner.getType());
        events.publishEvent(new BannersChangedEvent());
        return toView(banner, Instant.now(), null);
    }

    @Transactional
    public void delete(Long id) {
        var banner = find(id);
        deletedBanners.save(new DeletedBanner(banner, Instant.now()));
        banners.delete(banner);
        images.deleteAfterCommit(banner.getImageFile());
        auditRecorder.recordAdminAction(AuditAction.BANNER_DELETE, String.valueOf(id));
        events.publishEvent(new BannersChangedEvent());
    }

    private Banner find(Long id) {
        return banners.findById(id)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "배너를 찾을 수 없습니다."));
    }

    private void apply(Banner banner, BannerRequest request) {
        var startsAt = displayTime.toInstant(request.startsAt());
        var endsAt = displayTime.toInstant(request.endsAt());
        if (startsAt != null && endsAt != null && !endsAt.isAfter(startsAt)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "endsAt", "게시 종료는 게시 시작보다 뒤여야 합니다.");
        }
        banner.place(groups.find(request.groupId()), request.name(), request.device(), startsAt, endsAt,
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

    private BannerAdminView toView(Banner banner, Instant now, BannerStanding standing) {
        var group = banner.getGroup();
        String status = ShowingStatus.of(banner.isActive() && group.isActive(), banner.getStartsAt(),
                banner.getEndsAt(), now).name();
        return new BannerAdminView(banner.getId(), group.getId(), group.getName(), group.getSlot().name(), group.getSlot().label(),
                banner.getName(), banner.getType().name(), banner.getType().label(), banner.getImageFile(),
                BannerImageStore.url(banner.getImageFile()), Objects.toString(banner.getImageAlt(), ""),
                Objects.toString(banner.getLinkUrl(), ""), banner.isOpenInNewWindow(),
                Objects.toString(banner.getAdsenseClient(), ""), Objects.toString(banner.getAdsenseSlot(), ""),
                banner.getDevice().name(), banner.getDevice().label(),
                banner.getStartsAt() == null ? null : displayTime.format(banner.getStartsAt()),
                banner.getEndsAt() == null ? null : displayTime.format(banner.getEndsAt()),
                displayTime.toInput(banner.getStartsAt()), displayTime.toInput(banner.getEndsAt()), banner.getSortOrder(),
                banner.getShare(), banner.isActive(), status, standing);
    }
}
