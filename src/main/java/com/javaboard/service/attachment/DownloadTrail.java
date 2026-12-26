package com.javaboard.service.attachment;

import com.javaboard.domain.attachment.AccessType;
import com.javaboard.domain.attachment.AttachmentDownload;
import com.javaboard.dto.member.LogPersonal;
import com.javaboard.service.address.AddressRows;
import com.javaboard.service.address.AddressTrail;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/** The attachments an address downloaded or opened. */
@Component
@Order(60)
public class DownloadTrail implements AddressTrail {

    private static final String PLACE = "다운로드";
    private static final int TOP = 10;

    private final DownloadLogQueryService downloads;
    private final AddressRows rows;

    public DownloadTrail(DownloadLogQueryService downloads, AddressRows rows) {
        this.downloads = downloads;
        this.rows = rows;
    }

    @Override
    public String log() {
        return DownloadLogQueryService.MENU;
    }

    @Override
    public String menu() {
        return DownloadLogQueryService.MENU;
    }

    @Override
    public Optional<String> address(long id) {
        return downloads.personal(id).map(LogPersonal::ip);
    }

    @Override
    public List<Part> parts(String address, Instant since) {
        var totals = rows.totals(AttachmentDownload.class, address, since);
        if (totals.count() == 0) {
            return List.of(Part.none(PLACE, "받은 것 없음"));
        }
        var summary = rows.counts(AttachmentDownload.class, "accessType", address, since).entrySet().stream()
                .map(entry -> String.format("%s %,d", AccessType.valueOf(entry.getKey()).label(), entry.getValue()))
                .collect(Collectors.joining(", "));
        return List.of(new Part(PLACE, totals.count(), totals.first(), totals.last(), summary,
                "/admin/" + DownloadLogQueryService.MENU + "?same=" + totals.newest(),
                rows.top(AttachmentDownload.class, "userAgent", address, since, TOP), List.of(),
                rows.members(AttachmentDownload.class, "userId", address, since)));
    }
}
