package com.javaboard.service.errorlog;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.domain.errorlog.ServerError;
import com.javaboard.dto.member.LogPersonal;
import com.javaboard.service.address.AddressRows;
import com.javaboard.service.address.AddressTrail;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/** The server errors (500) an address ran into. */
@Component
@Order(30)
public class ServerErrorTrail implements AddressTrail {

    private static final int TOP = 10;

    private final ErrorLogQueryService errorLogs;
    private final AddressRows rows;
    private final StorageTimeZone storageTimeZone;

    public ServerErrorTrail(ErrorLogQueryService errorLogs, AddressRows rows, StorageTimeZone storageTimeZone) {
        this.errorLogs = errorLogs;
        this.rows = rows;
        this.storageTimeZone = storageTimeZone;
    }

    @Override
    public String log() {
        return ErrorLogQueryService.MENU;
    }

    @Override
    public String menu() {
        return ErrorLogQueryService.MENU;
    }

    @Override
    public Optional<String> address(long id) {
        return errorLogs.personal(id).map(LogPersonal::ip);
    }

    @Override
    public List<Part> parts(String address, Instant since) {
        var totals = rows.totals(ServerError.class, address, since);
        if (totals.count() == 0) {
            return List.of();
        }
        var paths = rows.top(ServerError.class, "path", address, since, TOP);
        return List.of(new Part("서버 오류 (500)", totals.count(), totals.first(), totals.last(),
                paths.isEmpty() ? "" : paths.getFirst().value(), "/admin/error-logs?from="
                + LocalDate.ofInstant(since, storageTimeZone.zone()) + "&same=" + totals.newest(),
                rows.top(ServerError.class, "userAgent", address, since, TOP), paths,
                rows.members(ServerError.class, "userId", address, since)));
    }
}
