package com.javaboard.service.ratelimit;

import com.javaboard.domain.ratelimit.RateLimitLog;
import com.javaboard.dto.member.LogPersonal;
import com.javaboard.repository.ratelimit.RateLimitLogRepository;
import com.javaboard.service.address.AddressRows;
import com.javaboard.service.address.AddressTrail;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/** The throttling records of an address: the limits it went over, what it was refused and what it asked for meanwhile. */
@Component
@Order(10)
public class RateLimitTrail implements AddressTrail {

    private static final String PLACE = "스로틀링";
    /** Records whose User-Agents and paths are added up, the newest. */
    private static final int MAX_READ = 200;

    private final RateLimitLogQueryService records;
    private final RateLimitLogRepository logs;
    private final AddressRows rows;

    public RateLimitTrail(RateLimitLogQueryService records, RateLimitLogRepository logs, AddressRows rows) {
        this.records = records;
        this.logs = logs;
        this.rows = rows;
    }

    @Override
    public String log() {
        return RateLimitLogQueryService.MENU;
    }

    @Override
    public String menu() {
        return RateLimitLogQueryService.MENU;
    }

    @Override
    public Optional<String> address(long id) {
        return records.personal(id).map(LogPersonal::ip);
    }

    @Override
    public List<Part> parts(String address, Instant since) {
        records.writePending();
        var totals = rows.totals(RateLimitLog.class, address, since);
        if (totals.count() == 0) {
            return List.of(Part.none(PLACE, "걸린 적 없음"));
        }
        var limits = rows.counts(RateLimitLog.class, "area", address, since).entrySet().stream()
                .map(entry -> RateLimitLogFilter.area(entry.getKey()).label() + " " + entry.getValue() + "번")
                .collect(Collectors.joining(", "));
        var agents = new HashMap<String, Long>();
        var paths = new HashMap<String, Long>();
        logs.samples(address, since, MAX_READ).forEach(sample -> {
            RequestTally.parse(sample.userAgents()).forEach((value, times) -> agents.merge(value, times, Long::sum));
            RequestTally.parse(sample.paths()).forEach((value, times) -> paths.merge(value, times, Long::sum));
        });
        return List.of(new Part(PLACE, totals.count(), totals.first(), totals.last(),
                limits + String.format(", 거절한 요청 %,d", logs.refusedOf(address, since)),
                RateLimitLogQueryService.PATH + "?same=" + totals.newest(), seen(agents), seen(paths),
                rows.members(RateLimitLog.class, "userId", address, since)));
    }

    private static List<Seen> seen(Map<String, Long> counts) {
        return counts.entrySet().stream().map(entry -> new Seen(entry.getKey(), entry.getValue()))
                .sorted((a, b) -> Long.compare(b.times(), a.times())).toList();
    }
}
