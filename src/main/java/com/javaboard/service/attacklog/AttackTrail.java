package com.javaboard.service.attacklog;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.domain.attacklog.AttackKind;
import com.javaboard.domain.attacklog.AttackLog;
import com.javaboard.dto.member.LogPersonal;
import com.javaboard.repository.attacklog.AttackLogRepository;
import com.javaboard.service.address.AddressTrail;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/** What an address tried that looked like an attack, a row a day and kind in the database. */
@Component
@Order(15)
public class AttackTrail implements AddressTrail {

    private static final String PLACE = "공격 시도";

    private final AttackLogQueryService attacks;
    private final AttackLogRepository logs;
    private final StorageTimeZone storageTimeZone;

    public AttackTrail(AttackLogQueryService attacks, AttackLogRepository logs, StorageTimeZone storageTimeZone) {
        this.attacks = attacks;
        this.logs = logs;
        this.storageTimeZone = storageTimeZone;
    }

    @Override
    public String log() {
        return AttackLogQueryService.MENU;
    }

    @Override
    public String menu() {
        return AttackLogQueryService.MENU;
    }

    @Override
    public Optional<String> address(long id) {
        return attacks.personal(id).map(LogPersonal::ip);
    }

    /** Only the last request and User-Agent of each day and kind are kept, so how often each came is not known. */
    @Override
    public List<Part> parts(String address, Instant since) {
        var from = LocalDate.ofInstant(since, storageTimeZone.zone());
        var rows = logs.findByIpAddressAndSeenOnGreaterThanEqual(address, from).stream()
                .sorted(Comparator.comparing(AttackLog::getLastSeenAt).reversed()).toList();
        if (rows.isEmpty()) {
            return List.of(Part.none(PLACE, "없음"));
        }
        var tried = rows.stream().collect(Collectors.groupingBy(AttackLog::getKind,
                Collectors.summingLong(AttackLog::getHitCount))).entrySet().stream()
                .sorted(Map.Entry.<AttackKind, Long>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
                .map(kind -> String.format("%s %,d번", kind.getKey().label(), kind.getValue())).collect(Collectors.joining(", "));
        return List.of(new Part(PLACE, rows.stream().mapToLong(AttackLog::getHitCount).sum(),
                rows.stream().map(AttackLog::getFirstSeenAt).min(Comparator.naturalOrder()).orElseThrow(),
                rows.getFirst().getLastSeenAt(), tried,
                "/admin/attack-logs?from=" + from + "&same=" + rows.getFirst().getId(),
                rows.stream().map(AttackLog::getUserAgent).distinct().map(value -> new Seen(value, null)).toList(),
                rows.stream().map(AttackLog::getLastRequest).distinct().map(value -> new Seen(value, null)).toList(), Set.of()));
    }
}
