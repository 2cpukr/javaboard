package com.javaboard.service.banner;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.banner.Banner;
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
import com.javaboard.service.common.ShowingPeriod;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * Banner groups ({@code banner_groups}), on the admin menu {@value #MENU}: where on the site a set of banners is
 * shown, and when. The code is fixed once created; a group with banners cannot be deleted. A place on a kind of screen is one
 * group's alone at a time ({@link BannerGroupPlaces}). A group can be made as a copy of another, to be changed and then put in
 * its place ({@link BannerGroupHandover}): it has the same banners, not new ones. Every change is audited in the same
 * transaction and refreshes the banners of the site pages. Places pressed on the home page are written into the home
 * page's layout with it ({@link HomeBannerPlaces}), and taken off it when the group leaves them or is deleted.
 */
@Service
public class BannerGroupAdminService {

    public static final String MENU = "banner-groups";

    private static final List<BannerScreen> COLUMN_SCREENS = BannerSlot.HOME_COLUMN.screens();

    private static final String IN_USE = "같은 때에 다른 그룹이 쓰는 자리입니다. 그 그룹을 끄거나 거기서 먼저 빼 주세요: ";

    private final BannerGroupRepository groups;
    private final BannerRepository banners;
    private final AuditRecorder auditRecorder;
    private final DisplayTime displayTime;
    private final ApplicationEventPublisher events;
    private final HomeBannerPlaces homePlaces;
    private final BannerDailyStatRepository stats;
    private final BannerGroupPlaces places;
    private final BannerGroupHandover handover;

    public BannerGroupAdminService(BannerGroupRepository groups, BannerRepository banners, AuditRecorder auditRecorder,
                                   DisplayTime displayTime, ApplicationEventPublisher events, HomeBannerPlaces homePlaces,
                                   BannerDailyStatRepository stats, BannerGroupPlaces places, BannerGroupHandover handover) {
        this.groups = groups;
        this.banners = banners;
        this.auditRecorder = auditRecorder;
        this.displayTime = displayTime;
        this.events = events;
        this.homePlaces = homePlaces;
        this.stats = stats;
        this.places = places;
        this.handover = handover;
    }

    /** Every group by its first slot (as {@link BannerSlot} lists them), the oldest first, with its number of banners. */
    @Transactional(readOnly = true)
    public List<BannerGroupAdminView> findAll() {
        var counts = counts();
        var now = Instant.now();
        return groups.findAllByOrderByIdAsc().stream()
                .sorted(BannerGroup.BY_PLACE)
                .map(group -> toView(group, counts.getOrDefault(group.getId(), 0L), now)).toList();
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
        var original = request.copyOf() == null ? null : find(request.copyOf());
        var group = new BannerGroup(code, request.name(), request.description(), request.slots(), request.active());
        showFrom(group, request);
        places.refuseTaken(group, group.getSpots(), IN_USE);
        if (original != null) {
            group.replace(original.getId());
        }
        groups.saveAndFlush(group);
        var shared = original == null ? List.<Banner>of() : banners.findInGroup(original.getId());
        shared.forEach(banner -> banner.join(group));
        auditRecorder.recordAdminAction(AuditAction.BANNER_GROUP_CREATE, String.valueOf(group.getId()),
                original == null ? null : "from=" + original.getId() + ", banners=" + shared.size());
        placeOnHome(group, request);
        changed();
        return toView(group, shared.size());
    }

    @Transactional
    public BannerGroupAdminView update(Long id, BannerGroupRequest request) {
        var group = find(id);
        if (request.revision() != null && !request.revision().equals(toView(group, 0).revision())) {
            throw new BusinessException(HttpStatus.CONFLICT,
                    "그사이 다른 창에서 이 그룹이 바뀌었습니다. 이 창을 닫고 다시 열면 지금 값이 보입니다.");
        }
        if (!group.getName().equals(request.name())) {
            stats.renameGroup(id, request.name());
        }
        group = find(id);
        var added = added(group, request.slots());
        boolean wasOn = group.isActive();
        var wasFrom = group.getStartsAt();
        var wasUntil = group.getEndsAt();
        group.change(request.name(), request.description(), request.slots(), request.active());
        showFrom(group, request);
        // Groups put in one place together before that was refused may stay there while they are on as they were.
        boolean same = wasOn && Objects.equals(wasFrom, group.getStartsAt()) && Objects.equals(wasUntil, group.getEndsAt());
        places.refuseTaken(group, same ? added : group.getSpots(), IN_USE);
        auditRecorder.recordAdminAction(AuditAction.BANNER_GROUP_UPDATE, String.valueOf(id));
        placeOnHome(group, request);
        changed();
        return toView(group, counts().getOrDefault(id, 0L));
    }

    /**
     * Switches a group on or off (the list's switch); nothing happens when it is so already. Refused (409) while another group
     * shows in one of its places.
     */
    @Transactional
    public void turn(Long id, boolean on) {
        var group = find(id);
        if (group.turn(on)) {
            places.refuseTaken(group, group.getSpots(), "같은 자리를 쓰는 그룹이 켜져 있습니다. 그 그룹을 먼저 꺼 주세요: ");
            auditRecorder.recordAdminAction(AuditAction.BANNER_GROUP_UPDATE, String.valueOf(id), "active=" + on);
            changed();
        }
    }

    /** Puts the group in one more place (pressed beside the banner form); nothing changes when it is there. */
    @Transactional
    public BannerGroupAdminView addPlace(Long id, BannerSpot place) {
        var group = find(id);
        var added = added(group, List.of(place));
        if (!added.isEmpty()) {
            places.refuseTaken(group, added, IN_USE);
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

    /** A code for a group made without one: its first slot's name, with a number when that is taken. */
    private String freeCode(BannerSlot first) {
        String name = first.name().toLowerCase(Locale.ROOT);
        return Stream.iterate(1, number -> number + 1).map(number -> number == 1 ? name : name + "_" + number)
                .filter(code -> !groups.existsByCode(code)).findFirst().orElseThrow();
    }

    private void showFrom(BannerGroup group, BannerGroupRequest request) {
        var period = new ShowingPeriod(displayTime.toInstant(request.startsAt()), displayTime.toInstant(request.endsAt()));
        group.showFrom(period.startsAt(), period.endsAt());
    }

    /** Which groups show may have changed: the site's pages learn of it, and a copy may take over now. */
    private void changed() {
        handover.run();
        events.publishEvent(new BannersChangedEvent());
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
        if (banners.existsByGroups_Id(id)) {
            throw new BusinessException(HttpStatus.CONFLICT,
                    "배너가 있는 그룹은 삭제할 수 없습니다. 배너 수정에서 이 그룹의 체크를 풀거나, 그룹을 꺼 두세요.");
        }
        groups.delete(group);
        homePlaces.remove(group.getCode(), COLUMN_SCREENS);
        auditRecorder.recordAdminAction(AuditAction.BANNER_GROUP_DELETE, String.valueOf(id));
        events.publishEvent(new BannersChangedEvent());
    }

    /** The group with this id, or 404 (also for the banner form, field {@code groupIds}). */
    BannerGroup find(Long id) {
        return groups.findById(id)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "groupIds", "배너 그룹을 찾을 수 없습니다."));
    }

    private Map<Long, Long> counts() {
        return IdCounts.of(banners.countByGroup());
    }

    private BannerGroupAdminView toView(BannerGroup group, long bannerCount) {
        return toView(group, bannerCount, Instant.now());
    }

    private BannerGroupAdminView toView(BannerGroup group, long bannerCount, Instant now) {
        var columns = new EnumMap<BannerScreen, Integer>(BannerScreen.class);
        COLUMN_SCREENS.stream().filter(screen -> group.showsIn(BannerSlot.HOME_COLUMN, screen))
                .forEach(screen -> columns.put(screen, homePlaces.count(group.getCode(), screen)));
        return new BannerGroupAdminView(group.getId(), group.getCode(), group.getName(), group.getDescription(),
                group.getSpots(), group.isActive(),
                group.statusAt(now).name(),
                displayTime.periodStart(group.getStartsAt()), displayTime.periodEnd(group.getEndsAt()),
                displayTime.toInput(group.getStartsAt()), displayTime.toInput(group.getEndsAt()), group.getReplaces(), columns, bannerCount,
                displayTime.format(group.getCreatedAt()));
    }
}
