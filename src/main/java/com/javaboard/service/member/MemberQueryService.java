package com.javaboard.service.member;

import com.javaboard.domain.member.MemberStatus;
import com.javaboard.dto.member.MemberGroupView;
import com.javaboard.dto.member.MemberView;
import com.javaboard.dto.member.WithdrawnMemberView;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.domain.member.User;
import com.javaboard.repository.member.UserGroupRepository;
import com.javaboard.service.common.RecentCache;
import com.javaboard.service.settings.AdminListSettings;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Slice;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.function.LongSupplier;

/**
 * Member lists for the admin screens. Members are {@code users} rows without an {@code admin_users} row; rows per
 * page come from {@code admin.page_size}, and {@code page} is 1-based. Changes are {@link MemberAdminService}.
 */
@Service
@Transactional(readOnly = true)
public class MemberQueryService {

    private static final Sort NEWEST_FIRST = Sort.by(Sort.Direction.DESC, "id");

    private final UserRepository userRepository;
    private final UserGroupRepository groupRepository;
    private final AdminListSettings listSettings;
    private final MemberViews views;
    private final RecentCache<String, Long> totals;
    private final boolean keepsTotals;

    public MemberQueryService(UserRepository userRepository, UserGroupRepository groupRepository,
                              AdminListSettings listSettings, MemberViews views,
                              @Value("${javaboard.admin.audit-total-cache-ttl:30s}") Duration totalCacheTtl) {
        this.totals = new RecentCache<>(64, totalCacheTtl.isZero() ? Duration.ofNanos(1) : totalCacheTtl);
        this.keepsTotals = !totalCacheTtl.isZero();
        this.userRepository = userRepository;
        this.groupRepository = groupRepository;
        this.listSettings = listSettings;
        this.views = views;
    }

    /**
     * Members that are not withdrawn, newest first, only those at {@code level} when it is given. Withdrawn members
     * are listed by {@link #findWithdrawnPage}.
     */
    public Page<MemberView> findPage(int page, Integer level) {
        var request = pageRequest(page);
        return views.members(level == null
                ? page(userRepository.findMembersWithStatusNot(MemberStatus.WITHDRAWN, request), "members",
                        () -> userRepository.countMembersWithStatusNot(MemberStatus.WITHDRAWN))
                : page(userRepository.findMembersWithStatusNotAndLevel(MemberStatus.WITHDRAWN, level, request),
                        "members-level-" + level,
                        () -> userRepository.countMembersWithStatusNotAndLevel(MemberStatus.WITHDRAWN, level)));
    }

    /** Withdrawn members, newest sign-up first (same order as the member list). */
    public Page<WithdrawnMemberView> findWithdrawnPage(int page) {
        return views.withdrawn(page(userRepository.findMembersWithStatus(MemberStatus.WITHDRAWN, pageRequest(page)),
                "withdrawn", () -> userRepository.countMembersWithStatus(MemberStatus.WITHDRAWN)));
    }

    /**
     * The page with its total. Counting every member is the slow part of a large site's list, so the total is kept
     * for {@code javaboard.admin.audit-total-cache-ttl} (30 s, like the audit logs): the rows are always current, the
     * page numbers may lag that long. A page that is not full and is the first one needs no count at all.
     */
    private Page<User> page(Slice<User> rows, String totalKey, LongSupplier count) {
        long total;
        if (rows.isFirst() && !rows.hasNext()) {
            total = rows.getNumberOfElements();
        } else {
            total = (keepsTotals ? totals.get(totalKey) : Optional.<Long>empty()).orElseGet(() -> {
                long counted = count.getAsLong();
                if (keepsTotals) {
                    totals.put(totalKey, counted);
                }
                return counted;
            });
        }
        return new PageImpl<>(rows.getContent(), rows.getPageable(), total);
    }

    /** Active member groups, for the create and edit forms. */
    public List<MemberGroupView> findGroups() {
        return groupRepository.findAllByIsActiveTrueOrderByIdAsc().stream().map(MemberViews::group).toList();
    }

    private PageRequest pageRequest(int page) {
        return PageRequest.of(Math.max(page, 1) - 1, listSettings.pageSize(), NEWEST_FIRST);
    }
}
