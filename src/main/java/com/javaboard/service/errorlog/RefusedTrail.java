package com.javaboard.service.errorlog;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.domain.errorlog.NotFoundLog;
import com.javaboard.dto.member.LogPersonal;
import com.javaboard.repository.errorlog.NotFoundLogRepository;
import com.javaboard.service.address.AddressTrail;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** The addresses without a page (404) and the refused pages (403) an address asked for, a row a day in the database. */
@Component
@Order(20)
public class RefusedTrail implements AddressTrail {

    private final ErrorLogQueryService errorLogs;
    private final NotFoundLogRepository notFound;
    private final StorageTimeZone storageTimeZone;

    public RefusedTrail(ErrorLogQueryService errorLogs, NotFoundLogRepository notFound, StorageTimeZone storageTimeZone) {
        this.errorLogs = errorLogs;
        this.notFound = notFound;
        this.storageTimeZone = storageTimeZone;
    }

    @Override
    public String log() {
        return ErrorLogQueryService.NOT_FOUND;
    }

    @Override
    public String menu() {
        return ErrorLogQueryService.MENU;
    }

    @Override
    public Optional<String> address(long id) {
        return errorLogs.notFoundPersonal(id).map(LogPersonal::ip);
    }

    @Override
    public List<Part> parts(String address, Instant since) {
        var from = LocalDate.ofInstant(since, storageTimeZone.zone());
        var days = notFound.findByIpAddressAndSeenOnGreaterThanEqual(address, from);
        var parts = new ArrayList<Part>();
        for (var kind : RefusedKind.values()) {
            var ofKind = days.stream().filter(day -> RefusedKind.of(day.getStatus(), day.isAdminArea()) == kind)
                    .sorted(Comparator.comparing(NotFoundLog::getLastSeenAt).reversed()).toList();
            if (!ofKind.isEmpty()) {
                parts.add(part(kind, ofKind, from));
            } else if (!kind.adminArea()) {
                parts.add(Part.none(kind.tab(), "없음"));
            }
        }
        return parts;
    }

    /** Only the last path and User-Agent of each day are kept, so how often each came is not known. */
    private static Part part(RefusedKind kind, List<NotFoundLog> days, LocalDate from) {
        var newest = days.getFirst();
        return new Part(kind.tab(), days.stream().mapToLong(NotFoundLog::getHitCount).sum(),
                days.stream().map(NotFoundLog::getFirstSeenAt).min(Comparator.naturalOrder()).orElseThrow(), newest.getLastSeenAt(),
                newest.getLastPath(), "/admin/error-logs?view=" + kind.view() + "&from=" + from + "&same=" + newest.getId(),
                days.stream().map(NotFoundLog::getUserAgent).distinct().map(value -> new Seen(value, null)).toList(),
                days.stream().map(NotFoundLog::getLastPath).distinct().map(value -> new Seen(value, null)).toList(), Set.of());
    }
}
