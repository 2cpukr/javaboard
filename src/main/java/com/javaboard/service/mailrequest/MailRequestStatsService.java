package com.javaboard.service.mailrequest;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.domain.maillog.MailRequestKind;
import com.javaboard.domain.maillog.MailRequestResult;
import com.javaboard.dto.common.DateRange;
import com.javaboard.service.member.EmailTokens;
import com.javaboard.service.member.MemberRecords;
import com.javaboard.service.member.OpenedPersonal;
import com.javaboard.service.partition.LogRetention;
import com.javaboard.service.system.AdminAlertLink;
import com.javaboard.service.system.AdminAlertLinkSource;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * Counts the mail request records for the menu {@value #MENU}: per day and kind, and the IPs and usernames that asked
 * most. Every query counts rows of the period only. The records themselves are on {@link MailRequestQueryService}.
 */
@Service
public class MailRequestStatsService implements AdminAlertLinkSource {

    public static final String MENU = "mail-request-stats";
    static final int TOP = 10;
    /** The mail server took the mail, whatever came of it. */
    private static final Set<MailRequestResult> TAKEN = Set.of(MailRequestResult.SENT, MailRequestResult.BOUNCED);

    private final EntityManager entityManager;
    private final MemberRecords members;
    private final LogRetention retention;
    private final StorageTimeZone storageTimeZone;
    private final OpenedPersonal opened;

    public MailRequestStatsService(EntityManager entityManager, MemberRecords members, LogRetention retention,
                                   StorageTimeZone storageTimeZone, OpenedPersonal opened) {
        this.entityManager = entityManager;
        this.members = members;
        this.retention = retention;
        this.storageTimeZone = storageTimeZone;
        this.opened = opened;
    }

    /** {@code from}/{@code to} as {@link MailRequestRetention#range}; {@code kind} may be empty. */
    @Transactional(readOnly = true)
    public MailRequestStatsView view(LocalDate from, LocalDate to, String kind) {
        var range = MailRequestRetention.range(retention, storageTimeZone, from, to);
        var chosen = MailRequestFilter.kind(kind);
        var filter = MailRequestFilter.of(range, storageTimeZone.zone(), chosen);
        var topUsers = top(filter, "r.userId");
        var usernames = members.usernames(topUsers.stream().map(row -> (Long) row[0]).toList());
        return new MailRequestStatsView(range.from(), range.to(), MailRequestFilter.param(chosen), MailRequestFilter.kinds(),
                days(range, daily(filter)), tops(top(filter, "r.ipAddress"), row -> opened.ip((String) row[0])),
                tops(topUsers, row -> MailRequestQueryService.shownName(opened, usernames, (Long) row[0])),
                retention.months(MailRequestRetention.KEY));
    }

    /** Rows of {day, kind, result, count}. */
    private List<Object[]> daily(MailRequestFilter filter) {
        return filter.bind(entityManager.createQuery("select cast(r.createdAt as LocalDate), r.kind, r.result, count(r) "
                + "from MailRequest r where " + filter.where()
                + " group by cast(r.createdAt as LocalDate), r.kind, r.result", Object[].class)).getResultList();
    }

    /** Rows of {value, requests, sent, one of its records}, most requests first. */
    private List<Object[]> top(MailRequestFilter filter, String column) {
        return filter.bind(entityManager.createQuery("select " + column + ", count(r), "
                        + "sum(case when r.result in :sent then 1 else 0 end), max(r.id) from MailRequest r where " + filter.where()
                        + " and " + column + " is not null group by " + column + " order by count(r) desc, " + column,
                        Object[].class)).setParameter("sent", TAKEN).setMaxResults(TOP).getResultList();
    }

    /** Every day of the period, newest first, with a cell per kind. */
    private static List<MailRequestStatsView.Day> days(DateRange range, List<Object[]> counts) {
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
        var days = new ArrayList<MailRequestStatsView.Day>();
        for (var day = range.to(); !day.isBefore(range.from()); day = day.minusDays(1)) {
            var kinds = byDay.getOrDefault(day, Map.of());
            var cells = new ArrayList<MailRequestStatsView.Cell>();
            long requests = 0;
            long sent = 0;
            for (var kind : MailRequestKind.values()) {
                var cell = kinds.getOrDefault(kind, new long[2]);
                cells.add(new MailRequestStatsView.Cell(cell[0], cell[1]));
                requests += cell[0];
                sent += cell[1];
            }
            days.add(new MailRequestStatsView.Day(day, cells, new MailRequestStatsView.Cell(requests, sent)));
        }
        return days;
    }

    private static List<MailRequestStatsView.Top> tops(List<Object[]> rows, Function<Object[], String> name) {
        return rows.stream().map(row -> new MailRequestStatsView.Top((Long) row[3], name.apply(row), ((Number) row[1]).longValue(),
                row[2] == null ? 0 : ((Number) row[2]).longValue())).toList();
    }

    @Override
    public List<AdminAlertLink> adminAlertLinks() {
        return List.of(new AdminAlertLink(EmailTokens.DAILY_ALERT, MENU, "/admin/" + MENU, "메일 요청 통계 보기"));
    }
}
