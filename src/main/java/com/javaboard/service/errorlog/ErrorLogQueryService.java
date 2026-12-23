package com.javaboard.service.errorlog;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.dto.common.PageNavigation;
import com.javaboard.dto.common.StatsMonth;
import com.javaboard.dto.errorlog.NotFoundView;
import com.javaboard.dto.errorlog.ServerErrorView;
import com.javaboard.dto.member.LogPersonal;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.errorlog.NotFoundLogRepository;
import com.javaboard.repository.errorlog.ServerErrorRepository;
import com.javaboard.repository.errorlog.ServerErrorSummary;
import com.javaboard.service.block.BlockedAddresses;
import com.javaboard.service.member.MemberDisplayNames;
import com.javaboard.service.member.MemberMask;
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

/**
 * The error records for administrators (menu {@value #MENU}): server errors newest first, and per month the client
 * addresses that asked for addresses without a page, most first, with whether an IP block covers them. A page costs a
 * fixed number of queries.
 */
@Service
public class ErrorLogQueryService {

    public static final String MENU = "error-logs";
    private static final String VISITOR = "-";

    private final ServerErrorRepository errors;
    private final NotFoundLogRepository notFound;
    private final MemberDisplayNames names;
    private final DisplayTime displayTime;
    private final AdminListSettings listSettings;
    private final BlockedAddresses blockedAddresses;
    private final StorageTimeZone storageTimeZone;

    public ErrorLogQueryService(ServerErrorRepository errors, NotFoundLogRepository notFound, MemberDisplayNames names,
                                DisplayTime displayTime, AdminListSettings listSettings,
                                BlockedAddresses blockedAddresses, StorageTimeZone storageTimeZone) {
        this.errors = errors;
        this.notFound = notFound;
        this.names = names;
        this.displayTime = displayTime;
        this.listSettings = listSettings;
        this.blockedAddresses = blockedAddresses;
        this.storageTimeZone = storageTimeZone;
    }

    /** One page (1-based) of server errors, without their stack traces ({@link #stackTrace}). */
    @Transactional(readOnly = true)
    public Page<ServerErrorView> serverErrors(int page) {
        var rows = errors.findSummaries(request(page));
        var people = names.of(rows.getContent().stream().map(ServerErrorSummary::userId).filter(Objects::nonNull).toList());
        return rows.map(row -> new ServerErrorView(row.id(), displayTime.format(row.createdAt()), row.status(),
                row.method(), row.path(), simpleName(row.exceptionType()), row.exceptionType(),
                row.message(), row.hasStackTrace(),
                row.userId() == null ? VISITOR : MemberDisplayNames.maskedNameOf(people, row.userId()),
                MemberMask.ip(row.ipAddress()), row.userAgent()));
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

    /** The whole address of row {@code id} of the addresses without a page; empty when there is no such row. */
    @Transactional(readOnly = true)
    public Optional<LogPersonal> notFoundPersonal(long id) {
        return notFound.findById(id).map(row -> LogPersonal.named(null, null, row.getIpAddress()));
    }

    /** The month shown: {@code yyyy-MM}, or this month when none or unreadable. */
    public StatsMonth month(String requested) {
        return StatsMonth.of(requested, LocalDate.now(storageTimeZone.zone()));
    }

    /** One page (1-based) of the month's client addresses that asked for addresses without a page. */
    @Transactional(readOnly = true)
    public Page<NotFoundView> notFound(StatsMonth month, int page) {
        return notFound.findByMonthStartOrderByHitCountDescLastSeenAtDesc(month.firstDay(), request(page))
                .map(row -> new NotFoundView(row.getId(), MemberMask.ip(row.getIpAddress()), row.getHitCount(), row.getLastPath(),
                        row.getUserAgent(), displayTime.format(row.getFirstSeenAt()),
                        displayTime.format(row.getLastSeenAt()), blockedAddresses.isBlocked(row.getIpAddress())));
    }

    private PageRequest request(int page) {
        return PageRequest.of(PageNavigation.index(page), listSettings.pageSize());
    }

    private static String simpleName(String className) {
        return className.substring(className.lastIndexOf('.') + 1);
    }
}
