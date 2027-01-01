package com.javaboard.service.errorlog;

import com.javaboard.dto.member.LogPersonal;
import com.javaboard.service.block.RecordedAddress;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/** Blocking an address of the 404 and 403 lists, by its row. */
@Component
public class NotFoundAddress implements RecordedAddress {

    private final ErrorLogQueryService errorLogs;

    public NotFoundAddress(ErrorLogQueryService errorLogs) {
        this.errorLogs = errorLogs;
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
    public String reason(long id) {
        return errorLogs.kindOf(id).map(RefusedKind::blockReason).orElse(null);
    }

    @Override
    public List<String> reasons() {
        return Arrays.stream(RefusedKind.values()).map(RefusedKind::blockReason).toList();
    }
}
