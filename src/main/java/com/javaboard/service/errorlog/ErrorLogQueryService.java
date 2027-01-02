package com.javaboard.service.errorlog;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.domain.errorlog.NotFoundLog;
import com.javaboard.dto.common.DateRange;
import com.javaboard.dto.common.PageNavigation;
import com.javaboard.dto.errorlog.NotFoundView;
import com.javaboard.dto.errorlog.ServerErrorView;
import com.javaboard.dto.member.LogPersonal;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.errorlog.NotFoundLogRepository;
import com.javaboard.repository.errorlog.NotFoundTotal;
import com.javaboard.repository.errorlog.ServerErrorRepository;
import com.javaboard.repository.errorlog.ServerErrorSummary;
import com.javaboard.service.block.BlockedAddresses;
import com.javaboard.service.member.MemberDisplayNames;
import com.javaboard.service.member.OpenedPersonal;
import com.javaboard.service.settings.AdminListSettings;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The error records for administrators (menu {@value #MENU}): over a period of days, the server errors newest
 * first, or the client addresses of one of the {@link RefusedKind lists} (404, 403, the admin area's apart), most
 * requests first, with whether an IP block covers them. A page costs a fixed number of queries.
 */
@Service
public class ErrorLogQueryService {

    public static final String MENU = "error-logs";
    /** The rows of the 404 and 403 lists in links and in the audit log of looked-up addresses. */
    public static final String NOT_FOUND = "not-found";
    static final int DEFAULT_DAYS = 7;
    static final int MAX_DAYS = 366;

    private final ServerErrorRepository errors;
    private final NotFoundLogRepository notFound;
    private final MemberDisplayNames names;
    private final DisplayTime displayTime;
    private final OpenedPersonal opened;
    private final AdminListSettings listSettings;
    private final BlockedAddresses blockedAddresses;
    private final StorageTimeZone storageTimeZone;

    public ErrorLogQueryService(ServerErrorRepository errors, NotFoundLogRepository notFound, MemberDisplayNames names,
                                DisplayTime displayTime, OpenedPersonal opened, AdminListSettings listSettings,
                                BlockedAddresses blockedAddresses, StorageTimeZone storageTimeZone) {
        this.errors = errors;
        this.notFound = notFound;
        this.names = names;
        this.displayTime = displayTime;
        this.opened = opened;
        this.listSettings = listSettings;
        this.blockedAddresses = blockedAddresses;
        this.storageTimeZone = storageTimeZone;
    }

    /** The period asked for, as {@link DateRange#of}: the last {@value #DEFAULT_DAYS} days unless given. */
    public DateRange period(LocalDate from, LocalDate to) {
        return DateRange.of(from, to, LocalDate.now(storageTimeZone.zone()), DEFAULT_DAYS, MAX_DAYS);
    }

    /**
     * The address of row {@code same} of the list shown ({@code kind}, {@code null}: the server errors), to narrow the list
     * to; {@code null} for no row, 404 when it does not exist.
     */
    @Transactional(readOnly = true)
    public String addressOf(RefusedKind kind, Long same) {
        return same == null ? null : (kind == null ? personal(same) : notFoundPersonal(same)).map(LogPersonal::ip)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "기록을 찾을 수 없습니다."));
    }

    /** An address as the screen shows it, masked unless this administrator opened it. */
    public String shown(String address) {
        return opened.ip(address);
    }

    /** One page (1-based) of the period's server errors, only of {@code address} unless null, without their stack traces ({@link #stackTrace}). */
    @Transactional(readOnly = true)
    public Page<ServerErrorView> serverErrors(DateRange period, String address, int page) {
        var zone = storageTimeZone.zone();
        var rows = errors.findSummaries(period.from().atStartOfDay(zone).toInstant(),
                period.to().plusDays(1).atStartOfDay(zone).toInstant(), address, request(page));
        var people = names.of(rows.getContent().stream().map(ServerErrorSummary::userId).filter(Objects::nonNull).toList());
        return rows.map(row -> new ServerErrorView(row.id(), displayTime.format(row.createdAt()), row.status(),
                row.method(), row.path(), simpleName(row.exceptionType()), row.exceptionType(),
                row.message(), row.hasStackTrace(),
                row.userId() == null ? ServerErrorView.VISITOR : names.shownNameOf(people, row.userId()),
                names.masks(people, row.userId()),
                opened.ip(row.ipAddress()), row.userAgent()));
    }

    /** The stack trace of one server error ("" when none is kept); 404 when there is no such error. */
    @Transactional(readOnly = true)
    public String stackTrace(Long id) {
        if (!errors.existsById(id)) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "오류 기록을 찾을 수 없습니다.");
        }
        return errors.findStackTrace(id).orElse("");
    }

    /** Whose request server error {@code id} was and from where, whole; empty when there is no such error. */
    @Transactional(readOnly = true)
    public Optional<LogPersonal> personal(long id) {
        return errors.findById(id).map(row -> LogPersonal.named(row.getUserId(), names.known(row.getUserId()),
                row.getIpAddress()));
    }

    /** The whole address of row {@code id} of the 404s and 403s; empty when there is no such row. */
    @Transactional(readOnly = true)
    public Optional<LogPersonal> notFoundPersonal(long id) {
        return notFound.findById(id).map(row -> LogPersonal.named(null, null, row.getIpAddress()));
    }

    /** The list row {@code id} of the 404s and 403s is in; empty when there is no such row. */
    @Transactional(readOnly = true)
    public Optional<RefusedKind> kindOf(long id) {
        return notFound.findById(id).map(row -> RefusedKind.of(row.getStatus(), row.isAdminArea()));
    }

    /** One page (1-based) of the client addresses of a list in the period, their days added up; one unless {@code address} is null. */
    @Transactional(readOnly = true)
    public Page<NotFoundView> addresses(RefusedKind kind, DateRange period, String address, int page) {
        var totals = notFound.findTotals(kind.status(), kind.adminArea(), period.from(), period.to(), address, request(page));
        var newest = notFound.findAllById(totals.map(NotFoundTotal::newestId)).stream()
                .collect(Collectors.toMap(NotFoundLog::getId, Function.identity()));
        return totals.map(total -> {
            var last = newest.get(total.newestId());
            return new NotFoundView(total.newestId(), opened.ip(total.ipAddress()), total.hits(), last.getLastPath(),
                    last.getUserAgent(), displayTime.format(total.firstSeenAt()), displayTime.format(total.lastSeenAt()),
                    blockedAddresses.isBlocked(total.ipAddress()));
        });
    }

    private PageRequest request(int page) {
        return PageRequest.of(PageNavigation.index(page), listSettings.pageSize());
    }

    private static String simpleName(String className) {
        return className.substring(className.lastIndexOf('.') + 1);
    }
}
