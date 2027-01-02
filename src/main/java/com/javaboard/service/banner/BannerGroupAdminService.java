package com.javaboard.service.banner;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.banner.BannerGroup;
import com.javaboard.domain.banner.BannerScreen;
import com.javaboard.domain.banner.BannerSlot;
import com.javaboard.domain.banner.BannerSpot;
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

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Banner groups ({@code banner_groups}), on the admin menu {@value #MENU}: where on the site a set of banners is
 * shown. The code is fixed once created; a group with banners cannot be deleted. A place on a kind of screen is one
 * group's alone: another is refused it until an administrator takes the first one off. Every change is audited in the same
 * transaction and refreshes the banners of the site pages. Places pressed on the home page are written into the home
 * page's layout with it ({@link HomeBannerPlaces}), and taken off it when the group leaves them or is deleted.
 */
@Service
public class BannerGroupAdminService {

    public static final String MENU = "banner-groups";

    private static final List<BannerScreen> COLUMN_SCREENS = BannerSlot.HOME_COLUMN.screens();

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

    /** Every group by its first slot (as {@link BannerSlot} lists them), the oldest first, with its number of banners. */
    @Transactional(readOnly = true)
    public List<BannerGroupAdminView> findAll() {
        var counts = counts();
        return groups.findAllByOrderByIdAsc().stream()
                .sorted(BannerGroup.BY_PLACE)
                .map(group -> toView(group, counts.getOrDefault(group.getId(), 0L))).toList();
    }

    @Transactional
    public BannerGroupAdminView create(BannerGroupRequest request) {
        if (request.slots().isEmpty()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "slots", "표시 위치를 하나 이상 고르세요.");
        }
        String code = request.code() == null ? freeCode(BannerSpot.each(request.slots()).getFirst().slot()) : request.code();
        if (groups.existsByCode(code)) {
            throw new BusinessException(HttpStatus.CONFLICT, "code", "이미 사용 중인 그룹 코드입니다.");
        }
        refuseTaken(BannerSpot.each(request.slots()), null);
        var group = groups.saveAndFlush(new BannerGroup(code, request.name(), request.description(), request.slots(), request.active()));
        auditRecorder.recordAdminAction(AuditAction.BANNER_GROUP_CREATE, String.valueOf(group.getId()));
        placeOnHome(group, request);
        events.publishEvent(new BannersChangedEvent());
        return toView(group, 0);
    }

    @Transactional
    public BannerGroupAdminView update(Long id, BannerGroupRequest request) {
        var before = find(id);
        if (request.revision() != null && !request.revision().equals(toView(before, 0).revision())) {
            throw new BusinessException(HttpStatus.CONFLICT,
                    "그사이 다른 창에서 이 그룹이 바뀌었습니다. 이 창을 닫고 다시 열면 지금 값이 보입니다.");
        }
        refuseTaken(added(before, request.slots()), id);
        if (!before.getName().equals(request.name())) {
            stats.renameGroup(id, request.name());
        }
        var group = find(id);
        group.change(request.name(), request.description(), request.slots(), request.active());
        auditRecorder.recordAdminAction(AuditAction.BANNER_GROUP_UPDATE, String.valueOf(id));
        placeOnHome(group, request);
        events.publishEvent(new BannersChangedEvent());
        return toView(group, counts().getOrDefault(id, 0L));
    }

    /** Switches a group on or off (the list's switch); nothing happens when it is so already. */
    @Transactional
    public void turn(Long id, boolean on) {
        if (find(id).turn(on)) {
            auditRecorder.recordAdminAction(AuditAction.BANNER_GROUP_UPDATE, String.valueOf(id), "active=" + on);
            events.publishEvent(new BannersChangedEvent());
        }
    }

    /** Puts the group in one more place (pressed beside the banner form); nothing changes when it is there. */
    @Transactional
    public BannerGroupAdminView addPlace(Long id, BannerSpot place) {
        var group = find(id);
        var added = added(group, List.of(place));
        if (!added.isEmpty()) {
            refuseTaken(added, id);
            group.change(group.getName(), group.getDescription(), Stream.concat(group.getSpots().stream(), added.stream()).toList(),
                    group.isActive());
            auditRecorder.recordAdminAction(AuditAction.BANNER_GROUP_UPDATE, String.valueOf(id));
            events.publishEvent(new BannersChangedEvent());
        }
        return toView(group, counts().getOrDefault(id, 0L));
    }

    /** The places among {@code wanted} the group is not in yet. */
    private static List<BannerSpot> added(BannerGroup group, Collection<BannerSpot> wanted) {
        var spots = group.getSpots();
        return BannerSpot.each(wanted).stream().filter(spot -> !spots.contains(spot)).toList();
    }

    /**
     * Refuses {@code group} (its id, {@code null} for a new one) the places another group is in, also one that is switched
     * off; between the home page's boxes each group has places of its own. Groups put in one together before this was so may
     * stay there, so only places being added are asked for.
     */
    private void refuseTaken(List<BannerSpot> added, Long group) {
        var taken = new ArrayList<String>();
        for (var other : groups.findAllByOrderByIdAsc()) {
            var spots = other.getSpots().stream().filter(spot -> spot.slot() != BannerSlot.HOME_COLUMN && added.contains(spot)).toList();
            if (!spots.isEmpty() && !other.getId().equals(group)) {
                taken.add("'" + other.getName() + "' 그룹의 " + BannerSpot.labels(spots));
            }
        }
        if (!taken.isEmpty()) {
            throw new BusinessException(HttpStatus.CONFLICT, "slots",
                    "다른 그룹이 쓰는 자리입니다. 그 그룹에서 먼저 빼 주세요: " + String.join(", ", taken));
        }
    }

    /** A code for a group made without one: its first slot's name, with a number when that is taken. */
    private String freeCode(BannerSlot first) {
        String name = first.name().toLowerCase(Locale.ROOT);
        return Stream.iterate(1, number -> number + 1).map(number -> number == 1 ? name : name + "_" + number)
                .filter(code -> !groups.existsByCode(code)).findFirst().orElseThrow();
    }

    private void placeOnHome(BannerGroup group, BannerGroupRequest request) {
        if (group.showsIn(BannerSlot.HOME_COLUMN) && request.homePlaces() != null) {
            homePlaces.change(group.getCode(), request.homePlaces());
        }
        homePlaces.remove(group.getCode(), COLUMN_SCREENS.stream().filter(screen -> !group.showsIn(BannerSlot.HOME_COLUMN, screen)).toList());
    }

    @Transactional
    public void delete(Long id) {
        var group = find(id);
        if (banners.existsByGroup_Id(id)) {
            throw new BusinessException(HttpStatus.CONFLICT,
                    "배너가 있는 그룹은 삭제할 수 없습니다. 배너를 다른 그룹으로 옮기거나 먼저 삭제하세요.");
        }
        groups.delete(group);
        homePlaces.remove(group.getCode(), COLUMN_SCREENS);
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
        var places = new EnumMap<BannerScreen, Integer>(BannerScreen.class);
        COLUMN_SCREENS.stream().filter(screen -> group.showsIn(BannerSlot.HOME_COLUMN, screen))
                .forEach(screen -> places.put(screen, homePlaces.count(group.getCode(), screen)));
        return new BannerGroupAdminView(group.getId(), group.getCode(), group.getName(), group.getDescription(),
                group.getSpots(), group.isActive(), places, bannerCount,
                displayTime.format(group.getCreatedAt()));
    }
}
