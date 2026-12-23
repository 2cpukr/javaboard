package com.javaboard.service.ratelimit;

import com.javaboard.domain.ratelimit.RateLimitLog;
import com.javaboard.dto.common.PageNavigation;
import com.javaboard.dto.member.LogPersonal;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.ratelimit.RateLimitLogRepository;
import com.javaboard.service.member.MemberDisplayNames;
import com.javaboard.service.member.MemberMask;
import com.javaboard.service.settings.AdminListSettings;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;
import java.util.Optional;

/**
 * The throttling records for administrators (menu {@value #MENU}): each time an address went over a request limit,
 * newest first, all or one address's. A page costs a fixed number of queries.
 */
@Service
public class RateLimitLogQueryService {

    public static final String MENU = "rate-limits";

    /** One record: when, which limit, the address and the member's nickname (or "-" for a visitor), both masked. */
    public record Row(Long id, String time, String area, String ipAddress, String member) {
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

    /** Whose request record {@code id} was and from where, whole; empty when there is no such record. */
    @Transactional(readOnly = true)
    public Optional<LogPersonal> personal(long id) {
        return logs.findById(id).map(row -> LogPersonal.named(row.getUserId(), names.known(row.getUserId()),
                row.getIpAddress()));
    }

    /** The address of record {@code id}, for showing its other records; 404 when there is no such record. */
    @Transactional(readOnly = true)
    public String address(long id) {
        return logs.findById(id).map(RateLimitLog::getIpAddress)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "기록을 찾을 수 없습니다."));
    }

    /** One page (1-based), of {@code ipAddress} only when given. */
    @Transactional(readOnly = true)
    public Page<Row> page(String ipAddress, int page) {
        var request = PageRequest.of(PageNavigation.index(page), listSettings.pageSize());
        var rows = ipAddress == null ? logs.findAllByOrderByCreatedAtDescIdDesc(request)
                : logs.findByIpAddressOrderByCreatedAtDescIdDesc(ipAddress, request);
        var people = names.of(rows.getContent().stream().map(row -> row.getUserId()).filter(Objects::nonNull).toList());
        return rows.map(row -> new Row(row.getId(), displayTime.format(row.getCreatedAt()), row.getArea().label(),
                MemberMask.ip(row.getIpAddress()),
                row.getUserId() == null ? "-" : MemberDisplayNames.maskedNameOf(people, row.getUserId())));
    }
}
