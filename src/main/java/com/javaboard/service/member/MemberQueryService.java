package com.javaboard.service.member;

import com.javaboard.security.menu.AdminMenuAccess;
import com.javaboard.domain.member.MemberStatus;
import com.javaboard.dto.common.KeyedPage;
import com.javaboard.dto.member.MemberGroupView;
import com.javaboard.dto.member.MemberView;
import com.javaboard.dto.member.WithdrawnMemberView;
import com.javaboard.repository.member.MemberListFilter;
import com.javaboard.repository.member.UserRepository;
import org.springframework.data.jpa.domain.Specification;
import com.javaboard.domain.member.User;
import com.javaboard.repository.member.UserGroupRepository;
import com.javaboard.service.common.RecentCache;
import com.javaboard.service.settings.AdminListSettings;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

/**
 * Member lists for the admin screens. Members are {@code users} rows without an {@code admin_users} row; rows per
 * page come from {@code admin.page_size}, and {@code page} is 1-based. Changes are {@link MemberAdminService}.
 */
@Service
@Transactional(readOnly = true)
public class MemberQueryService {

    public static final String MENU = "members";
    private static final Sort NEWEST_FIRST = Sort.by(Sort.Direction.DESC, "id");

    private final UserRepository userRepository;
    private final UserGroupRepository groupRepository;
    private final AdminListSettings listSettings;
    private final MemberViews views;
    private final AdminMenuAccess menus;
    private final RecentCache<String, Long> totals;
    private final boolean keepsTotals;

    public MemberQueryService(UserRepository userRepository, UserGroupRepository groupRepository,
                              AdminListSettings listSettings, MemberViews views, AdminMenuAccess menus,
                              @Value("${javaboard.admin.audit-total-cache-ttl:30s}") Duration totalCacheTtl) {
        this.totals = new RecentCache<>(64, totalCacheTtl.isZero() ? Duration.ofNanos(1) : totalCacheTtl);
        this.keepsTotals = !totalCacheTtl.isZero();
        this.userRepository = userRepository;
        this.groupRepository = groupRepository;
        this.listSettings = listSettings;
        this.views = views;
        this.menus = menus;
    }

    /**
     * Members that are not withdrawn, newest first, only those at {@code level} when it is given. Withdrawn members
     * are listed by {@link #findWithdrawnPage}. {@code older}/{@code newer} read the next/previous page from the last
     * page's ids ({@link #keyed}).
     */
    public KeyedPage<MemberView> findPage(int page, Integer level, Long older, Long newer) {
        return findPage(page, new MemberSearch(level, null, null), older, newer);
    }

    /**
     * Like {@link #findPage(int, Integer, Long, Long)}, narrowed by {@code search}: a status (active or blocked) and
     * part of a username, nickname or email. The list masks usernames and emails, so an administrator who may not open
     * a member's information (MANAGE) finds those only by the whole of them, not letter by letter. A search's total is
     * counted each time (not kept), a status's is kept.
     */
    public KeyedPage<MemberView> findPage(int page, MemberSearch search, Long older, Long newer) {
        var filter = new MemberListFilter(MemberStatus.WITHDRAWN, false, search.level(), search.status(), search.text(),
                !menus.canManage(MENU));
        String key = search.text() != null ? null
                : "members" + (search.level() == null ? "" : "-level-" + search.level())
                + (search.status() == null ? "" : "-" + search.status());
        var rows = keyed(filter, page, older, newer, key);
        return new KeyedPage<>(views.members(rows.page()), rows.older(), rows.newer());
    }

    /** Withdrawn members, newest sign-up first (same order as the member list). */
    public KeyedPage<WithdrawnMemberView> findWithdrawnPage(int page, Long older, Long newer) {
        var rows = keyed(new MemberListFilter(MemberStatus.WITHDRAWN, true, null), page, older, newer, "withdrawn");
        return new KeyedPage<>(views.withdrawn(rows.page()), rows.older(), rows.newer());
    }

    /**
     * Page {@code page} of the filter's members, newest first. A large site's deep pages are slow to read by position
     * (OFFSET reads and drops every row before them), so the usual moves read by id instead: "다음" the rows below the
     * last one seen ({@code older}), "이전" those above the first one ({@code newer}), the first page the newest and
     * the last page the oldest. Only a page number picked in the middle reads by position. The total (for page
     * numbers) is kept for {@code javaboard.admin.audit-total-cache-ttl}, so page numbers may lag that long.
     */
    private KeyedPage<User> keyed(MemberListFilter filter, int page, Long older, Long newer, String totalKey) {
        int size = listSettings.pageSize();
        if (older == null && newer == null && page <= 1) {
            var rows = newestFirst(filter.between(null, null), size);
            // A first page that is not full is the whole list: nothing to count.
            long total = rows.size() < size ? rows.size() : total(filter, totalKey);
            return keyed(rows, 1, size, total);
        }
        long total = total(filter, totalKey);
        int last = (int) Math.max(1, (total + size - 1) / size);
        int number = Math.clamp(page, 1, last);
        List<User> rows;
        if (older != null) {
            rows = newestFirst(filter.between(null, older), size);
        } else if (newer != null) {
            rows = oldestFirst(filter.between(newer, null), size).reversed();
        } else if (number == 1) {
            rows = newestFirst(filter.between(null, null), size);
        } else if (number == last) {
            rows = oldestFirst(filter.between(null, null), (int) (total - (long) (last - 1) * size)).reversed();
        } else {
            rows = byPosition(filter, PageRequest.of(number - 1, size, NEWEST_FIRST));
        }
        return keyed(rows, number, size, total);
    }

    private static KeyedPage<User> keyed(List<User> rows, int number, int size, long total) {
        var result = new PageImpl<>(rows, PageRequest.of(number - 1, size, NEWEST_FIRST), total);
        return new KeyedPage<>(result, rows.isEmpty() ? null : rows.getLast().getId(),
                rows.isEmpty() ? null : rows.getFirst().getId());
    }

    private List<User> newestFirst(Specification<User> where, int limit) {
        return userRepository.findBy(where, query -> query.sortBy(NEWEST_FIRST).limit(limit).all());
    }

    private List<User> oldestFirst(Specification<User> where, int limit) {
        return userRepository.findBy(where, query -> query.sortBy(NEWEST_FIRST.reverse()).limit(Math.max(limit, 1)).all());
    }

    private List<User> byPosition(MemberListFilter filter, PageRequest request) {
        if (!filter.plain()) {
            return userRepository.findBy(filter.between(null, null), query -> query.page(request)).getContent();
        }
        if (filter.withStatus()) {
            return userRepository.findMembersWithStatus(filter.status(), request).getContent();
        }
        return filter.level() == null ? userRepository.findMembersWithStatusNot(filter.status(), request).getContent()
                : userRepository.findMembersWithStatusNotAndLevel(filter.status(), filter.level(), request).getContent();
    }

    /** How many members the list has, kept for a while (counting every member is the slow part of a large list). */
    private long total(MemberListFilter filter, String key) {
        boolean keeps = keepsTotals && key != null;
        var kept = keeps ? totals.get(key) : Optional.<Long>empty();
        return kept.orElseGet(() -> {
            long counted = !filter.plain() ? userRepository.count(filter.between(null, null))
                    : filter.withStatus() ? userRepository.countMembersWithStatus(filter.status())
                    : filter.level() == null ? userRepository.countMembersWithStatusNot(filter.status())
                    : userRepository.countMembersWithStatusNotAndLevel(filter.status(), filter.level());
            if (keeps) {
                totals.put(key, counted);
            }
            return counted;
        });
    }

    /** Active member groups, for the create and edit forms. */
    public List<MemberGroupView> findGroups() {
        return groupRepository.findAllByIsActiveTrueOrderBySortOrderAscIdAsc().stream().map(MemberViews::group).toList();
    }

}
