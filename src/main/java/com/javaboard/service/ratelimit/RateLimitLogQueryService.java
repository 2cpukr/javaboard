package com.javaboard.service.ratelimit;

import com.javaboard.domain.ratelimit.RateLimitArea;
import com.javaboard.domain.ratelimit.RateLimitLog;
import com.javaboard.dto.common.PageNavigation;
import com.javaboard.dto.member.LogPersonal;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.ratelimit.RateLimitLogRepository;
import com.javaboard.service.member.MemberDisplayNames;
import com.javaboard.service.member.MemberMask;
import com.javaboard.service.member.OpenedPersonal;
import com.javaboard.service.settings.AdminListSettings;
import com.javaboard.service.settings.DisplayTime;
import com.javaboard.service.system.AdminAlertSpans;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * The throttling records for administrators (menu {@value #MENU}): each time an address went over a request limit,
 * newest first, narrowed as a {@link RateLimitLogFilter} asks. A page costs a fixed number of queries.
 */
@Service
public class RateLimitLogQueryService {

    public static final String MENU = "rate-limits";
    static final String PATH = "/admin/" + MENU;
    private static final Duration DAY = Duration.ofDays(1);
    private static final Sort NEWEST_FIRST = Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));

    /**
     * One record, for the list; what an older record does not have is {@code null}.
     *
     * @param times   how many times the address went over a limit within the 24 hours up to this one, this one included
     * @param agent   what sent the requests
     * @param caution what to think of before blocking the address
     * @param member  the member's nickname, masked unless opened; {@code null} for a visitor
     * @param named   whether {@code member} is a masked nickname
     * @param refused requests refused while it was held off
     */
    public record Row(Long id, String time, String area, long times, String ipAddress, String agent, String caution,
                      String member, boolean named, Long refused, State state, String until) {

        /** Whether it keeps coming back. */
        public boolean repeated() {
            return times >= RateLimitAlertText.REPEATED;
        }
    }

    /** Until when an address is held off, and from what. */
    public record Holding(State state, String until) {
    }

    /** What the record's address may do now. */
    public enum State { REFUSED, SIGN_IN_REFUSED, ENDED, NOT_REFUSED }

    private final RateLimitLogRepository logs;
    private final RefusedRequests refusals;
    private final AdminAlertSpans alerts;
    private final MemberDisplayNames names;
    private final DisplayTime displayTime;
    private final OpenedPersonal opened;
    private final AdminListSettings listSettings;

    public RateLimitLogQueryService(RateLimitLogRepository logs, RefusedRequests refusals, AdminAlertSpans alerts,
                                    MemberDisplayNames names, DisplayTime displayTime, OpenedPersonal opened,
                                    AdminListSettings listSettings) {
        this.logs = logs;
        this.refusals = refusals;
        this.alerts = alerts;
        this.names = names;
        this.displayTime = displayTime;
        this.opened = opened;
        this.listSettings = listSettings;
    }

    /** Writes the counts still in memory, so the screen shows what just happened. */
    public void writePending() {
        refusals.flush();
    }

    /** Whose request record {@code id} was and from where, whole; empty when there is no such record. */
    @Transactional(readOnly = true)
    public Optional<LogPersonal> personal(long id) {
        return logs.findById(id).map(row -> LogPersonal.named(row.getUserId(), names.known(row.getUserId()),
                row.getIpAddress()));
    }

    /** What was asked for; a record's address sent back as the form shows it still means that record. */
    @Transactional(readOnly = true)
    public RateLimitLogFilter filter(RateLimitArea area, LocalDate from, LocalDate to, String ip, Long same) {
        if (ip != null && same != null) {
            var recorded = recorded(same);
            if (ip.strip().equals(recorded) || ip.strip().equals(MemberMask.ip(recorded))) {
                return new RateLimitLogFilter(area, from, to, null, same, null);
            }
        }
        return new RateLimitLogFilter(area, from, to, ip, same, null);
    }

    /**
     * What caused the admin alert {@code id}: when one address did, that address's records; when several did, the records
     * the alert tells of. Everything when there is no such alert (they are deleted after a while).
     */
    @Transactional(readOnly = true)
    public RateLimitLogFilter causeOf(long id) {
        var filter = alerts.of(RateLimitRecorder.ALERT_KIND, id).map(RateLimitLogFilter::of);
        if (filter.isEmpty()) {
            return new RateLimitLogFilter(null, null, null, null, null, null);
        }
        var latest = logs.findAll(found(filter.get(), null), PageRequest.of(0, 1, NEWEST_FIRST)).stream().findFirst();
        return latest.filter(record -> logs.count(found(filter.get(), null).and((root, query, cb) ->
                        cb.notEqual(root.get("ipAddress"), record.getIpAddress()))) == 0)
                .map(record -> filter.get().ofRecord(record.getId())).orElse(filter.get());
    }

    /**
     * The address the filter looks for, to look for its records: the typed one, or the one of the record meant (404 when
     * there is no such record); {@code null} for every address.
     */
    @Transactional(readOnly = true)
    public String address(RateLimitLogFilter filter) {
        return filter.same() == null ? filter.ip() : recorded(filter.same());
    }

    private String recorded(long id) {
        return logs.findById(id).map(RateLimitLog::getIpAddress)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "기록을 찾을 수 없습니다."));
    }

    /** The address of {@link #address} as the screen shows it: a record's masked unless this administrator opened it. */
    public String shownAddress(RateLimitLogFilter filter, String address) {
        return filter.same() == null ? address : opened.ip(address);
    }

    /** What holds the address off now: a refusal of everything before one of signing in; empty when nothing does. */
    @Transactional(readOnly = true)
    public Optional<Holding> holding(String address) {
        var now = Instant.now();
        var held = logs.holding(address, now.minus(DAY), now);
        return held.stream().filter(row -> state(row, now) == State.REFUSED).findFirst().or(() -> held.stream().findFirst())
                .map(row -> new Holding(state(row, now), until(row.getBlockedUntil(), now)));
    }

    /** How many times each of these addresses went over a limit since then; the others are left out. */
    @Transactional(readOnly = true)
    public Map<String, Long> timesOf(Collection<String> addresses, Instant since) {
        return addresses.isEmpty() ? Map.of() : logs.countByAddress(addresses, since).stream()
                .collect(Collectors.toMap(RateLimitLogRepository.Times::ipAddress, RateLimitLogRepository.Times::times));
    }

    /** How many of these addresses are held off now, from more than signing in. */
    @Transactional(readOnly = true)
    public long heldOff(Collection<String> addresses) {
        var now = Instant.now();
        return addresses.isEmpty() ? 0 : logs.countHeldOff(addresses, now.minus(DAY), now, RateLimitArea.SIGN_IN);
    }

    /** One page (1-based) of the records the filter keeps, of {@code address} ({@link #address}) unless it is null. */
    @Transactional(readOnly = true)
    public Page<Row> page(RateLimitLogFilter filter, String address, int page) {
        var rows = logs.findAll(found(filter, address),
                PageRequest.of(PageNavigation.index(page), listSettings.pageSize(), NEWEST_FIRST));
        var people = names.of(rows.getContent().stream().map(row -> row.getUserId()).filter(Objects::nonNull).toList());
        var times = timesOf(rows.getContent());
        var now = Instant.now();
        return rows.map(row -> new Row(row.getId(), displayTime.format(row.getCreatedAt()), row.getArea().label(),
                timesUntil(row, times.getOrDefault(row.getIpAddress(), List.of())), opened.ip(row.getIpAddress()),
                RequestAgent.text(row.getAgentKind(), row.getAgentName()), RequestAgent.caution(row.getAgentKind(), row.getAgentName()),
                row.getUserId() == null ? null : names.shownNameOf(people, row.getUserId()),
                names.masks(people, row.getUserId()),
                row.getRefusedCount(), state(row, now), until(row.getBlockedUntil(), now)));
    }

    /** When the addresses of these rows went over a limit, by address, as far back as {@link #timesUntil} looks. */
    private Map<String, List<Instant>> timesOf(List<RateLimitLog> rows) {
        if (rows.isEmpty()) {
            return Map.of();
        }
        var addresses = rows.stream().map(RateLimitLog::getIpAddress).collect(Collectors.toSet());
        return logs.times(addresses, rows.getLast().getCreatedAt().minus(DAY), rows.getFirst().getCreatedAt()).stream()
                .collect(Collectors.groupingBy(RateLimitLogRepository.Time::ipAddress,
                        Collectors.mapping(RateLimitLogRepository.Time::createdAt, Collectors.toList())));
    }

    private static long timesUntil(RateLimitLog row, List<Instant> times) {
        var since = row.getCreatedAt().minus(DAY);
        return Math.max(1, times.stream().filter(time -> time.isAfter(since) && !time.isAfter(row.getCreatedAt())).count());
    }

    private static State state(RateLimitLog row, Instant now) {
        var until = row.getBlockedUntil();
        if (until != null && !until.isAfter(row.getCreatedAt())) {
            return State.NOT_REFUSED;
        }
        if (until == null || !until.isAfter(now)) {
            return State.ENDED;
        }
        return row.getArea() == RateLimitArea.SIGN_IN ? State.SIGN_IN_REFUSED : State.REFUSED;
    }

    /** {@code 14:36}, with the day when that is not today. */
    private String until(Instant until, Instant now) {
        return until == null ? null : displayTime.formatDate(until).equals(displayTime.formatDate(now))
                ? displayTime.formatTime(until) : displayTime.formatMinutes(until);
    }

    /** What the filter looks for; one address and the days are read by the indexes of V82. */
    private Specification<RateLimitLog> found(RateLimitLogFilter filter, String address) {
        var conditions = new ArrayList<Specification<RateLimitLog>>();
        if (filter.area() != null) {
            conditions.add((root, query, cb) -> cb.equal(root.get("area"), filter.area()));
        }
        if (filter.from() != null) {
            var start = displayTime.startOf(filter.from());
            conditions.add((root, query, cb) -> cb.greaterThanOrEqualTo(root.get("createdAt"), start));
        }
        if (filter.to() != null) {
            var end = displayTime.endOf(filter.to());
            conditions.add((root, query, cb) -> cb.lessThan(root.get("createdAt"), end));
        }
        if (filter.alert() != null && filter.same() == null) {
            var span = filter.alert();
            conditions.add((root, query, cb) -> cb.greaterThan(root.get("createdAt"), span.after()));
            conditions.add((root, query, cb) -> cb.lessThanOrEqualTo(root.get("createdAt"), span.until()));
        }
        var start = filter.maskedStart();
        if (start.isPresent()) {
            conditions.add((root, query, cb) -> cb.like(root.get("ipAddress"), start.get() + "%"));
        } else if (address != null) {
            conditions.add((root, query, cb) -> cb.equal(root.get("ipAddress"), address));
        }
        return Specification.allOf(conditions);
    }
}
