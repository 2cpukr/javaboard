package com.javaboard.service.mailrequest;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.domain.maillog.MailRequest;
import com.javaboard.domain.maillog.MailRequestResult;
import com.javaboard.dto.common.PageNavigation;
import com.javaboard.dto.member.LogPersonal;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.block.BlockedEmailDomains;
import com.javaboard.service.block.EmailDomain;
import com.javaboard.service.mailrequest.MailRequestFilter.Field;
import com.javaboard.service.member.MemberRecords;
import com.javaboard.service.member.OpenedPersonal;
import com.javaboard.service.partition.LogRetention;
import com.javaboard.service.settings.AdminListSettings;
import com.javaboard.service.settings.DisplayTime;
import jakarta.persistence.EntityManager;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.support.PageableExecutionUtils;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.UriComponentsBuilder;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * The mail request records for the menu {@value #MENU}, newest first: to begin with only the mails that came back or
 * could not be sent (사용자 결정 2027-01-01), and those of one domain, member, IP or address (compared by its hash,
 * {@link MailRequests#emailHash}). How many there were per day is on {@link MailRequestStatsService}.
 */
@Service
public class MailRequestQueryService {

    public static final String MENU = "mail-requests";
    /** The {@code result} that leaves none out. */
    static final String ALL = "all";

    private enum Results {
        PROBLEM("문제만", Set.of(MailRequestResult.BOUNCED, MailRequestResult.FAILED)),
        BOUNCED(MailRequestResult.BOUNCED.label(), Set.of(MailRequestResult.BOUNCED)),
        FAILED(MailRequestResult.FAILED.label(), Set.of(MailRequestResult.FAILED)),
        ALL("전체", Set.of());

        private final String label;
        private final Set<MailRequestResult> results;

        Results(String label, Set<MailRequestResult> results) {
            this.label = label;
            this.results = results;
        }

        private String param() {
            return name().toLowerCase(Locale.ROOT);
        }

        private static Results of(String param) {
            return Arrays.stream(values()).filter(each -> each.param().equals(param)).findFirst().orElse(PROBLEM);
        }
    }

    private final EntityManager entityManager;
    private final MemberRecords members;
    private final LogRetention retention;
    private final StorageTimeZone storageTimeZone;
    private final DisplayTime displayTime;
    private final OpenedPersonal opened;
    private final AdminListSettings listSettings;
    private final BlockedEmailDomains blockedDomains;

    public MailRequestQueryService(EntityManager entityManager, MemberRecords members, LogRetention retention,
                                   StorageTimeZone storageTimeZone, DisplayTime displayTime, OpenedPersonal opened,
                                   AdminListSettings listSettings, BlockedEmailDomains blockedDomains) {
        this.entityManager = entityManager;
        this.members = members;
        this.retention = retention;
        this.storageTimeZone = storageTimeZone;
        this.displayTime = displayTime;
        this.opened = opened;
        this.listSettings = listSettings;
        this.blockedDomains = blockedDomains;
    }

    /** What the screen was asked for; any part may be null. {@code same} names records instead of a typed {@code value}. */
    public record Asked(LocalDate from, LocalDate to, String result, String kind, String field, String value, List<Long> same) {
    }

    /**
     * {@code from}/{@code to} as {@link MailRequestRetention#range}. A typed domain finds every domain with that in it; a
     * typed username, IP or address the same whole one. 404 when a record of {@code same} does not exist.
     */
    @Transactional(readOnly = true)
    public MailRequestsView view(Asked asked) {
        var range = MailRequestRetention.range(retention, storageTimeZone, asked.from(), asked.to());
        var kind = MailRequestFilter.kind(asked.kind());
        var results = Results.of(asked.result());
        final var field = Optional.ofNullable(Field.of(asked.field())).orElse(Field.DOMAIN);
        var value = asked.value() == null ? "" : asked.value().strip();
        if (field == Field.DOMAIN) {
            value = value.substring(value.lastIndexOf('@') + 1); // Of a whole address, which is for no link, what follows the @.
        }
        var same = value.isEmpty() && field != Field.DOMAIN && asked.same() != null ? asked.same() : List.<Long>of();
        var meant = same.stream().map(this::record).toList();
        var filter = MailRequestFilter.of(range, storageTimeZone.zone(), kind);
        filter = new MailRequestFilter(filter.start(), filter.end(), kind, results.results,
                value.isEmpty() && same.isEmpty() ? null : field,
                value.isEmpty() ? meant.stream().map(row -> compared(field, row)).filter(Objects::nonNull).toList() : typed(field, value));
        var url = UriComponentsBuilder.fromPath("/admin/" + MENU).queryParam("from", range.from()).queryParam("to", range.to())
                .queryParam("result", results.param()).queryParam("kind", MailRequestFilter.param(kind)).queryParam("field", field.param());
        same.forEach(id -> url.queryParam("same", id));
        if (field == Field.DOMAIN && !value.isEmpty()) {
            url.queryParam("domain", "{domain}");
        }
        return new MailRequestsView(range.from(), range.to(), results.param(), MailRequestFilter.param(kind), field.param(), value,
                same, meant.isEmpty() ? "" : shown(field, meant.getFirst()), url.encode().buildAndExpand(value).toUriString(),
                Arrays.stream(Results.values()).map(each -> new MailRequestChoice(each.param(), each.label)).toList(),
                MailRequestFilter.kinds(),
                Arrays.stream(Field.values()).map(each -> new MailRequestChoice(each.param(), each.label())).toList(),
                retention.months(MailRequestRetention.KEY), filter);
    }

    /**
     * The same search by records instead of the typed value, so neither the address of the page nor its page links hold
     * it: the latest record of each member, IP or address meant. Empty when there is none (or a domain is looked for).
     */
    @Transactional(readOnly = true)
    public List<Long> recordsOf(String fieldParam, String value) {
        var field = Field.of(fieldParam);
        if (field == null || field == Field.DOMAIN || value == null || value.isBlank()) {
            return List.of();
        }
        return typed(field, value.strip()) instanceof List<?> values ? values.stream().flatMap(each -> entityManager
                .createQuery("select r.id from MailRequest r where " + field.condition() + " order by r.createdAt desc", Long.class)
                .setParameter("value", List.of(each)).setMaxResults(1).getResultStream()).toList() : List.of();
    }

    /** One page (1-based) of what the view looks for, newest first. */
    @Transactional(readOnly = true)
    public Page<MailRequestsView.Row> rows(MailRequestsView view, int page) {
        var filter = view.filter();
        var pageable = PageRequest.of(PageNavigation.index(page), listSettings.pageSize());
        var found = filter.bind(entityManager.createQuery("select r from MailRequest r where " + filter.where()
                        + " order by r.createdAt desc, r.id desc", MailRequest.class))
                .setFirstResult((int) pageable.getOffset()).setMaxResults(pageable.getPageSize()).getResultList();
        var usernames = members.usernames(found.stream().map(MailRequest::getUserId).filter(Objects::nonNull).distinct().toList());
        return PageableExecutionUtils.getPage(found.stream().map(row -> row(row, usernames)).toList(), pageable,
                () -> filter.bind(entityManager.createQuery("select count(r) from MailRequest r where " + filter.where(), Long.class))
                        .getSingleResult());
    }

    /** What the column of the field is compared with for a typed value. */
    private Object typed(Field field, String value) {
        return switch (field) {
            case DOMAIN -> "%" + domain(value) + "%";
            case USERNAME -> List.copyOf(members.idsNamed(value));
            case IP -> List.of(value);
            case EMAIL -> List.of(MailRequests.emailHash(value));
        };
    }

    /** A domain or a part of one as domains are kept. Nothing else can be in one, also no wildcard. */
    private static String domain(String typed) {
        var name = EmailDomain.parse(typed).map(EmailDomain::name).orElse(typed.toLowerCase(Locale.ROOT));
        return name.matches("[a-z0-9.-]+") ? name : "?";
    }

    private static Object compared(Field field, MailRequest record) {
        return switch (field) {
            case DOMAIN -> record.getEmailDomain();
            case USERNAME -> record.getUserId();
            case IP -> record.getIpAddress();
            case EMAIL -> record.getEmailHash();
        };
    }

    private String shown(Field field, MailRequest record) {
        return switch (field) {
            case USERNAME -> record.getUserId() == null ? "" : shownName(opened, members.usernames(List.of(record.getUserId())), record.getUserId());
            case IP -> opened.ip(record.getIpAddress());
            case DOMAIN, EMAIL -> "찾은 주소";
        };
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

    /** A member's username as the screens show it, masked unless this administrator opened the member. */
    static String shownName(OpenedPersonal opened, Map<Long, String> usernames, Long userId) {
        var username = usernames.get(userId);
        return username == null ? "#" + userId : opened.username(userId, username);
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
        var domain = row.getEmailDomain();
        return new MailRequestsView.Row(row.getId(), displayTime.format(row.getCreatedAt()), row.getKind().label(),
                retrying ? "다시 보내는 중" : result.label(), tone, reason,
                domain == null ? null : new EmailDomain(domain).display(), domain != null && blockedDomains.isBlocked("@" + domain),
                (result == MailRequestResult.BOUNCED ? "되돌아온 메일" : "보내지 못한 메일")
                        + (row.getFailure() == null ? "" : ": " + row.getFailure().label()),
                row.getUserId() == null ? null : shownName(opened, usernames, row.getUserId()),
                row.getUserId() != null && !opened.member(row.getUserId()), opened.ip(row.getIpAddress()));
    }
}
