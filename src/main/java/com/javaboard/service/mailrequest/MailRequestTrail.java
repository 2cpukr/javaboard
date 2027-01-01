package com.javaboard.service.mailrequest;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.domain.maillog.MailRequest;
import com.javaboard.domain.maillog.MailRequestKind;
import com.javaboard.dto.member.LogPersonal;
import com.javaboard.service.address.AddressRows;
import com.javaboard.service.address.AddressTrail;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/** The mails an address had sent (a new password, a sign-up check). Whose they are is not whether they signed in. */
@Component
@Order(80)
public class MailRequestTrail implements AddressTrail {

    private final MailRequestQueryService requests;
    private final AddressRows rows;
    private final StorageTimeZone storageTimeZone;

    public MailRequestTrail(MailRequestQueryService requests, AddressRows rows, StorageTimeZone storageTimeZone) {
        this.requests = requests;
        this.rows = rows;
        this.storageTimeZone = storageTimeZone;
    }

    @Override
    public String log() {
        return MailRequestQueryService.MENU;
    }

    @Override
    public String menu() {
        return MailRequestQueryService.MENU;
    }

    @Override
    public Optional<String> address(long id) {
        return requests.personal(id).map(LogPersonal::ip);
    }

    @Override
    public List<Part> parts(String address, Instant since) {
        var totals = rows.totals(MailRequest.class, address, since);
        if (totals.count() == 0) {
            return List.of();
        }
        var summary = rows.counts(MailRequest.class, "kind", address, since).entrySet().stream()
                .map(entry -> String.format("%s %,d", MailRequestKind.valueOf(entry.getKey()).label(), entry.getValue()))
                .collect(Collectors.joining(", "));
        return List.of(new Part("메일 요청", totals.count(), totals.first(), totals.last(), summary,
                "/admin/" + MailRequestQueryService.MENU + "?from=" + LocalDate.ofInstant(since, storageTimeZone.zone())
                        + "&result=" + MailRequestQueryService.ALL + "&field=ip&same=" + totals.newest(), List.of(), List.of(), Set.of()));
    }
}
