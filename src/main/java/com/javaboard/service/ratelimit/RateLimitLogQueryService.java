package com.javaboard.service.ratelimit;

import com.javaboard.dto.common.PageNavigation;
import com.javaboard.repository.ratelimit.RateLimitLogRepository;
import com.javaboard.service.member.MemberDisplayNames;
import com.javaboard.service.settings.AdminListSettings;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;

/**
 * The throttling records for administrators (menu {@value #MENU}): each time an address went over a request limit,
 * newest first, all or one address's. A page costs a fixed number of queries.
 */
@Service
public class RateLimitLogQueryService {

    public static final String MENU = "rate-limits";

    /** One record: when, which limit, the address and the member (or "-" for a visitor). */
    public record Row(String time, String area, String ipAddress, String member) {
    }

    private final RateLimitLogRepository logs;
    private final MemberDisplayNames names;
    private final DisplayTime displayTime;
    private final AdminListSettings listSettings;

    public RateLimitLogQueryService(RateLimitLogRepository logs, MemberDisplayNames names, DisplayTime displayTime,
                                    AdminListSettings listSettings) {
        this.logs = logs;
        this.names = names;
        this.displayTime = displayTime;
        this.listSettings = listSettings;
    }

    /** One page (1-based), of {@code ipAddress} only when given. */
    @Transactional(readOnly = true)
    public Page<Row> page(String ipAddress, int page) {
        var request = PageRequest.of(PageNavigation.index(page), listSettings.pageSize());
        var rows = ipAddress == null ? logs.findAllByOrderByCreatedAtDescIdDesc(request)
                : logs.findByIpAddressOrderByCreatedAtDescIdDesc(ipAddress, request);
        var people = names.of(rows.getContent().stream().map(row -> row.getUserId()).filter(Objects::nonNull).toList());
        return rows.map(row -> new Row(displayTime.format(row.getCreatedAt()), row.getArea().label(), row.getIpAddress(),
                row.getUserId() == null ? "-" : MemberDisplayNames.nameOf(people, row.getUserId())));
    }
}
