package com.javaboard.service.mailrequest;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.domain.maillog.MailRequest;
import com.javaboard.domain.maillog.MailRequestKind;
import com.javaboard.domain.maillog.MailRequestResult;
import com.javaboard.dto.common.DateRange;
import com.javaboard.dto.member.LogPersonal;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.member.FormerMemberAlias;
import com.javaboard.service.member.OpenedPersonal;
import com.javaboard.service.member.MemberRecords;
import com.javaboard.service.partition.LogRetention;
import com.javaboard.service.settings.DisplayTime;
import com.javaboard.service.member.EmailTokens;
import com.javaboard.service.system.AdminAlertLink;
import com.javaboard.service.system.AdminAlertLinkSource;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Reads the mail request records for the admin screen: per day and kind, the IPs and usernames that asked most, the
 * latest requests, and the same for one IP, username or address (compared by its hash, {@link MailRequests#emailHash}).
 * Every query counts rows of the period only, with the indexes on (ip, created_at), (user_id, created_at) and
 * (email_hash, created_at).
 */
@Service
public class MailRequestQueryService implements AdminAlertLinkSource {

    public static final String MENU = "mail-requests";
    static final int DEFAULT_DAYS = 7;
    static final int TOP = 10;
    static final int RECENT = 50;
    /** The mail server took the mail, whatever came of it. */
    private static final Set<MailRequestResult> TAKEN = Set.of(MailRequestResult.SENT, MailRequestResult.BOUNCED);

    /** What a search looks for (a member by nickname or username): the parameter value and the column it compares. */
    enum Field {
        IP("ip", "r.ipAddress"), USERNAME("username", "r.userId"), EMAIL("email", "r.emailHash");

        private final String param;
        private final String column;

        Field(String param, String column) {
            this.param = param;
            this.column = column;
        }

        static Field of(String param) {
            return Arrays.stream(values()).filter(field -> field.param.equals(param)).findFirst().orElse(null);
        }
    }

    private final EntityManager entityManager;
    private final MemberRecords members;
    private final LogRetention retention;
    private final StorageTimeZone storageTimeZone;
    private final DisplayTime displayTime;
    private final OpenedPersonal opened;

    public MailRequestQueryService(EntityManager entityManager, MemberRecords members, LogRetention retention,
                                   StorageTimeZone storageTimeZone, DisplayTime displayTime, OpenedPersonal opened) {
        this.entityManager = entityManager;
        this.members = members;
        this.retention = retention;
        this.storageTimeZone = storageTimeZone;
        this.displayTime = displayTime;
        this.opened = opened;
    }

    /**
     * {@code from}/{@code to} as {@link DateRange#within} (last 7 days by default, up to all that is kept); {@code kind}, {@code field}, {@code value} may
     * be empty; without a {@code value}, {@code same} is a record whose IP or member ({@code field}) is meant (404 for none).
     */
    @Transactional(readOnly = true)
    public MailRequestsView view(LocalDate from, LocalDate to, String kind, String field, String value, Long same) {
        var zone = storageTimeZone.zone();
        var today = LocalDate.now(zone);
        var range = DateRange.within(retention.oldestKept(MailRequestRetention.KEY, today), today, from, to, DEFAULT_DAYS);
        var chosenKind = Arrays.stream(MailRequestKind.values()).filter(each -> each.name().equalsIgnoreCase(kind))
                .findFirst().orElse(null);
        var search = Field.of(field);
        var typed = value == null ? "" : value.strip();
        Object meant = null;
        String shown = typed;
        Long linked = null;
        if (typed.isEmpty() && same != null && (search == Field.IP || search == Field.USERNAME)) {
            var record = record(same);
            meant = search == Field.IP ? record.getIpAddress() : idOf(record);
            shown = search == Field.IP ? opened.ip(record.getIpAddress()) : username(record.getUserId());
            linked = same;
        } else if (typed.isEmpty()) {
            search = null;
        } else {
            meant = searched(search, typed);
        }
        var filter = new Filter(range.from().atStartOfDay(zone).toInstant(), range.to().plusDays(1).atStartOfDay(zone).toInstant(),
                chosenKind, search, meant);
        String notice = null;
        if (search == Field.USERNAME && nobody(filter)) {
            notice = "그런 닉네임이나 아이디의 회원이 없습니다. 없는 아이디로 한 요청은 회원이 없어 여기서는 셀 수 없습니다.";
        }
        var kinds = Arrays.stream(MailRequestKind.values())
                .map(each -> new MailRequestsView.Choice(each.name().toLowerCase(Locale.ROOT), each.label())).toList();
        var kindLabels = Arrays.stream(MailRequestKind.values()).map(MailRequestKind::label).toList();
        boolean empty = search != null && (filter.value() == null || nobody(filter));
        var counts = empty ? List.<Object[]>of() : daily(filter);
        var days = days(range, counts);
        var total = new MailRequestsView.Cell(days.stream().mapToLong(day -> day.total().requests()).sum(),
                days.stream().mapToLong(day -> day.total().sent()).sum());
        var recent = empty ? List.<MailRequest>of() : recent(filter);
        var topIps = search == null ? top(filter, "r.ipAddress") : List.<Object[]>of();
        var topUsers = search == null ? top(filter, "r.userId") : List.<Object[]>of();
        var ids = new HashSet<Long>();
        recent.stream().map(MailRequest::getUserId).filter(Objects::nonNull).forEach(ids::add);
        topUsers.forEach(row -> ids.add((Long) row[0]));
        var usernames = members.usernames(ids);
        return new MailRequestsView(range.from(), range.to(), chosenKind == null ? "" : chosenKind.name().toLowerCase(Locale.ROOT),
                search == null ? "" : search.param, search == null ? "" : typed, linked,
                search == null ? "" : shown, kinds, kindLabels, days, total,
                results(counts), tops(topIps, row -> opened.ip((String) row[0])),
                tops(topUsers, row -> shown(usernames, (Long) row[0])),
                recent.stream().map(row -> row(row, usernames)).toList(), notice,
                retention.months(MailRequestRetention.KEY));
    }

    /** The member of the record as {@link Field#USERNAME} compares it. */
    private static Set<Long> idOf(MailRequest record) {
        return record.getUserId() == null ? Set.of() : Set.of(record.getUserId());
    }

    /** A member was asked for and nobody is meant. */
    private static boolean nobody(Filter filter) {
        return filter.field() == Field.USERNAME && ((Set<?>) filter.value()).isEmpty();
    }

    private MailRequest record(Long id) {
        var record = entityManager.find(MailRequest.class, id);
        if (record == null) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "기록을 찾을 수 없습니다.");
        }
        return record;
    }

    /** Whose request {@code id} was and from where, whole; empty when there is no such record. */
    @Transactional(readOnly = true)
    public Optional<LogPersonal> personal(long id) {
        return Optional.ofNullable(entityManager.find(MailRequest.class, id)).map(row -> LogPersonal.signedIn(
                row.getUserId(), row.getUserId() == null ? null : members.usernames(List.of(row.getUserId())).get(row.getUserId()),
                row.getIpAddress()));
    }

    private String username(Long userId) {
        return userId == null ? "" : shown(members.usernames(List.of(userId)), userId);
    }

    /** A member's username as the screen shows it, masked. */
    private static String shown(Map<Long, String> usernames, Long userId) {
        var username = usernames.get(userId);
        return username == null ? "#" + userId : FormerMemberAlias.masked(username);
    }

    private Object searched(Field field, String typed) {
        return switch (field) {
            case IP -> typed;
            case USERNAME -> members.idsNamed(typed);
            case EMAIL -> MailRequests.emailHash(typed);
        };
    }

    /** The rows a screen counts: the period, the kind if chosen, the searched value if any. */
    private record Filter(Instant start, Instant end, MailRequestKind kind, Field field, Object value) {

        String where() {
            return "r.createdAt >= :start and r.createdAt < :end" + (kind == null ? "" : " and r.kind = :kind")
                    + (field == null ? "" : " and " + field.column + (field == Field.USERNAME ? " in :value" : " = :value"));
        }

        <T> TypedQuery<T> bind(TypedQuery<T> query) {
            query.setParameter("start", start).setParameter("end", end);
            if (kind != null) {
                query.setParameter("kind", kind);
            }
            if (field != null) {
                query.setParameter("value", value);
            }
            return query;
        }
    }

    /** Rows of {day, kind, result, count}. */
    private List<Object[]> daily(Filter filter) {
        return filter.bind(entityManager.createQuery("select cast(r.createdAt as LocalDate), r.kind, r.result, count(r) "
                + "from MailRequest r where " + filter.where()
                + " group by cast(r.createdAt as LocalDate), r.kind, r.result", Object[].class)).getResultList();
    }

    /** Rows of {value, requests, sent, one of its records}, most requests first. */
    private List<Object[]> top(Filter filter, String column) {
        return filter.bind(entityManager.createQuery("select " + column + ", count(r), "
                        + "sum(case when r.result in :sent then 1 else 0 end), max(r.id) from MailRequest r where " + filter.where()
                        + " and " + column + " is not null group by " + column + " order by count(r) desc, " + column,
                        Object[].class)).setParameter("sent", TAKEN).setMaxResults(TOP).getResultList();
    }

    private List<MailRequest> recent(Filter filter) {
        return filter.bind(entityManager.createQuery("select r from MailRequest r where " + filter.where()
                + " order by r.createdAt desc, r.id desc", MailRequest.class)).setMaxResults(RECENT).getResultList();
    }

    /** Every day of the period, newest first, with a cell per kind. */
    private static List<MailRequestsView.Day> days(DateRange range, List<Object[]> counts) {
        var byDay = new HashMap<LocalDate, Map<MailRequestKind, long[]>>();
        for (var row : counts) {
            var cell = byDay.computeIfAbsent((LocalDate) row[0], day -> new EnumMap<>(MailRequestKind.class))
                    .computeIfAbsent((MailRequestKind) row[1], kind -> new long[2]);
            long count = ((Number) row[3]).longValue();
            cell[0] += count;
            if (TAKEN.contains((MailRequestResult) row[2])) {
                cell[1] += count;
            }
        }
        var days = new ArrayList<MailRequestsView.Day>();
        for (var day = range.to(); !day.isBefore(range.from()); day = day.minusDays(1)) {
            var kinds = byDay.getOrDefault(day, Map.of());
            var cells = new ArrayList<MailRequestsView.Cell>();
            long requests = 0;
            long sent = 0;
            for (var kind : MailRequestKind.values()) {
                var cell = kinds.getOrDefault(kind, new long[2]);
                cells.add(new MailRequestsView.Cell(cell[0], cell[1]));
                requests += cell[0];
                sent += cell[1];
            }
            days.add(new MailRequestsView.Day(day, cells, new MailRequestsView.Cell(requests, sent)));
        }
        return days;
    }

    /** Requests per result, in the order of {@link MailRequestResult}, leaving out results none ended in. */
    private static List<MailRequestsView.Count> results(List<Object[]> counts) {
        var byResult = new EnumMap<MailRequestResult, Long>(MailRequestResult.class);
        counts.forEach(row -> byResult.merge((MailRequestResult) row[2], ((Number) row[3]).longValue(), Long::sum));
        return byResult.entrySet().stream().map(entry -> new MailRequestsView.Count(entry.getKey().label(), entry.getValue()))
                .toList();
    }

    private static List<MailRequestsView.Top> tops(List<Object[]> rows, java.util.function.Function<Object[], String> name) {
        return rows.stream().map(row -> new MailRequestsView.Top((Long) row[3], name.apply(row), ((Number) row[1]).longValue(),
                row[2] == null ? 0 : ((Number) row[2]).longValue())).toList();
    }

    private MailRequestsView.Row row(MailRequest row, Map<Long, String> usernames) {
        var result = row.getResult();
        var retrying = result == MailRequestResult.SENDING && row.getFailure() != null;
        String reason = null;
        if (row.getFailure() != null && result != MailRequestResult.SENT) {
            reason = row.getFailure().label() + (row.getReplyCode() == null ? "" : " (응답 " + row.getReplyCode() + ")")
                    + (row.getAttempts() > 1 && result != MailRequestResult.BOUNCED ? " · " + row.getAttempts() + "번 시도" : "");
        }
        var tone = switch (result) {
            case SENT -> "sent";
            case SENDING -> "sending";
            case FAILED, BOUNCED -> "failed";
            case LIMITED -> "limited";
            case NO_MEMBER -> "none";
        };
        return new MailRequestsView.Row(row.getId(), displayTime.format(row.getCreatedAt()), row.getKind().label(),
                retrying ? "다시 보내는 중" : result.label(), tone, reason,
                row.getUserId() == null ? null : shown(usernames, row.getUserId()),
                opened.ip(row.getIpAddress()));
    }

    @Override
    public List<AdminAlertLink> adminAlertLinks() {
        return List.of(new AdminAlertLink(EmailTokens.DAILY_ALERT, MENU, "/admin/mail-requests", "메일 요청 기록 보기"));
    }
}
