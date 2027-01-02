package com.javaboard.service.member;

import com.javaboard.dto.member.LogPersonal;
import com.javaboard.security.DatabaseUserPrincipal;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * What each administrator opened with "개인정보 보기" ({@link LogPersonalViewService}) within the last hour: that
 * administrator sees such an IP address ({@link #ip}, user decision 2026-12-26) and such a member ({@link #member},
 * {@link #username}, {@link MemberDisplayNames#shownNameOf}, user decision 2027-01-02) whole on every log screen, and
 * opening the same again is neither audited nor counted again. Only in memory (each server its own): after a restart
 * everything is masked again and the next look is audited.
 */
@Component
public class OpenedPersonal {

    static final Duration OPEN = Duration.ofHours(1);

    /** One value an administrator ({@code admin_users.id}) opened. */
    private record Opened(Long adminUserId, String value) {
    }

    private final Map<Opened, Instant> until = new ConcurrentHashMap<>();

    /** The address as the log screens show it to the signed-in administrator: whole when they opened it, masked otherwise. */
    public String ip(String ipAddress) {
        return ipAddress != null && isOpen(currentAdmin(), address(ipAddress)) ? ipAddress : MemberMask.ip(ipAddress);
    }

    /** Whether the signed-in administrator opened this member, so the log screens name them whole. */
    public boolean member(Long userId) {
        return userId != null && isOpen(currentAdmin(), member(userId.longValue()));
    }

    /** The username of {@code userId} as the log screens show it: whole when they opened the member, masked otherwise. */
    public String username(Long userId, String username) {
        return member(userId) ? username : FormerMemberAlias.masked(username);
    }

    /** Whether the administrator opened everything {@code row} shows. */
    boolean covers(Long adminUserId, LogPersonal row) {
        var values = values(row);
        return !values.isEmpty() && values.stream().allMatch(value -> isOpen(adminUserId, value));
    }

    /** The administrator just saw {@code row}; what is open already keeps its end. */
    void open(Long adminUserId, LogPersonal row) {
        var now = Instant.now();
        until.values().removeIf(end -> !end.isAfter(now));
        values(row).forEach(value -> until.putIfAbsent(new Opened(adminUserId, value), now.plus(OPEN)));
    }

    /** Masks everything again. */
    public void clear() {
        until.clear();
    }

    private boolean isOpen(Long adminUserId, String value) {
        var end = adminUserId == null ? null : until.get(new Opened(adminUserId, value));
        return end != null && end.isAfter(Instant.now());
    }

    private static List<String> values(LogPersonal row) {
        var values = new ArrayList<String>();
        if (row.memberId() != null) {
            values.add(member(row.memberId().longValue()));
        }
        if (row.ip() != null) {
            values.add(address(row.ip()));
        }
        return values;
    }

    private static String member(long userId) {
        return "member:" + userId;
    }

    private static String address(String ipAddress) {
        return "ip:" + ipAddress;
    }

    private static Long currentAdmin() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null && authentication.getPrincipal() instanceof DatabaseUserPrincipal principal
                ? principal.getAdminUserId() : null;
    }
}
