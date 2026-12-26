package com.javaboard.service.banner;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.banner.BannerGroup;
import com.javaboard.domain.banner.BannerSlot;
import com.javaboard.dto.banner.BannerGroupAdminView;
import com.javaboard.dto.banner.BannerGroupRequest;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.banner.BannerDailyStatRepository;
import com.javaboard.repository.banner.BannerGroupRepository;
import com.javaboard.repository.banner.BannerRepository;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.board.home.HomeBannerPlaces;
import com.javaboard.service.settings.DisplayTime;
import com.javaboard.service.common.IdCounts;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Banner groups ({@code banner_groups}), on the admin menu {@value #MENU}: where on the site a set of banners is
 * shown. The code is fixed once created; a group with banners cannot be deleted. Every change is audited in the same
 * transaction and refreshes the banners of the site pages. A place pressed on the home page is written into the home
 * page's layout with it ({@link HomeBannerPlaces}), and taken off it when the group moves elsewhere or is deleted.
 */
@Service
public class BannerGroupAdminService {

    public static final String MENU = "banner-groups";

    private final BannerGroupRepository groups;
    private final BannerRepository banners;
    private final AuditRecorder auditRecorder;
    private final DisplayTime displayTime;
    private final ApplicationEventPublisher events;
    private final HomeBannerPlaces homePlaces;
    private final BannerDailyStatRepository stats;

    public BannerGroupAdminService(BannerGroupRepository groups, BannerRepository banners, AuditRecorder auditRecorder,
                                   DisplayTime displayTime, ApplicationEventPublisher events, HomeBannerPlaces homePlaces,
                                   BannerDailyStatRepository stats) {
        this.groups = groups;
        this.banners = banners;
        this.auditRecorder = auditRecorder;
        this.displayTime = displayTime;
        this.events = events;
        this.homePlaces = homePlaces;
        this.stats = stats;
    }

    /** Every group by slot (as {@link BannerSlot} lists them) and sort order, with its number of banners. */
    @Transactional(readOnly = true)
    public List<BannerGroupAdminView> findAll() {
        var counts = counts();
        return groups.findAllByOrderBySortOrderAscIdAsc().stream()
                .sorted(Comparator.comparing(BannerGroup::getSlot))
                .map(group -> toView(group, counts.getOrDefault(group.getId(), 0L))).toList();
    }

    @Transactional
    public BannerGroupAdminView create(BannerGroupRequest request) {
        if (request.code() == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "code", "그룹 코드를 입력하세요.");
        }
        if (groups.existsByCode(request.code())) {
            throw new BusinessException(HttpStatus.CONFLICT, "code", "이미 사용 중인 그룹 코드입니다.");
        }
        var group = groups.saveAndFlush(new BannerGroup(request.code(), request.name(), request.description(),
                request.slot(), request.sortOrder(), request.active()));
        auditRecorder.recordAdminAction(AuditAction.BANNER_GROUP_CREATE, String.valueOf(group.getId()));
        placeOnHome(group, request);
        events.publishEvent(new BannersChangedEvent());
        return toView(group, 0);
    }

    @Transactional
    public BannerGroupAdminView update(Long id, BannerGroupRequest request) {
        if (!find(id).getName().equals(request.name())) {
            stats.renameGroup(id, request.name());
        }
        var group = find(id);
        group.change(request.name(), request.description(), request.slot(), request.sortOrder(), request.active());
        auditRecorder.recordAdminAction(AuditAction.BANNER_GROUP_UPDATE, String.valueOf(id));
        placeOnHome(group, request);
        events.publishEvent(new BannersChangedEvent());
        return toView(group, counts().getOrDefault(id, 0L));
    }

    private void placeOnHome(BannerGroup group, BannerGroupRequest request) {
        if (group.getSlot() != BannerSlot.HOME_COLUMN) {
            homePlaces.remove(group.getCode());
        } else if (request.homePlace() != null) {
            homePlaces.place(group.getCode(), request.homePlace());
        }
    }

    @Transactional
    public void delete(Long id) {
        var group = find(id);
        if (banners.existsByGroup_Id(id)) {
            throw new BusinessException(HttpStatus.CONFLICT,
                    "배너가 있는 그룹은 삭제할 수 없습니다. 배너를 다른 그룹으로 옮기거나 먼저 삭제하세요.");
        }
        groups.delete(group);
        homePlaces.remove(group.getCode());
        auditRecorder.recordAdminAction(AuditAction.BANNER_GROUP_DELETE, String.valueOf(id));
        events.publishEvent(new BannersChangedEvent());
    }

    /** The group with this id, or 404 (also for the banner form, field {@code groupId}). */
    BannerGroup find(Long id) {
        return groups.findById(id)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "groupId", "배너 그룹을 찾을 수 없습니다."));
    }

    private Map<Long, Long> counts() {
        return IdCounts.of(banners.countByGroup());
    }

    private BannerGroupAdminView toView(BannerGroup group, long bannerCount) {
        return new BannerGroupAdminView(group.getId(), group.getCode(), group.getName(), group.getDescription(),
                group.getSlot().name(), group.getSlot().label(), group.getSortOrder(), group.isActive(),
                group.getSlot() != BannerSlot.HOME_COLUMN || homePlaces.placed(group.getCode()), bannerCount,
                displayTime.format(group.getCreatedAt()));
    }
}
