package com.javaboard.service.auditlog;

import com.javaboard.domain.audit.AuditLogEntry;
import com.javaboard.dto.audit.AuditLogDetail;
import com.javaboard.dto.audit.AuditLogFilter;
import com.javaboard.dto.audit.AuditLogView;
import com.javaboard.dto.common.PageNavigation;
import com.javaboard.dto.common.SearchWords;
import com.javaboard.dto.member.LogPersonal;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.audit.AuditLogRepository;
import com.javaboard.repository.common.TextMatch;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.block.AddressSearch;
import com.javaboard.service.common.KeptValue;
import com.javaboard.service.member.FormerMemberAlias;
import com.javaboard.service.member.OpenedPersonal;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads one audit table for its admin screen and the dashboard: pages newest first, narrowed by an
 * {@link AuditLogFilter} (words in the account, IP, action and the table's own text, days, outcome), the most recent
 * rows, and the total (reused for a short while when nothing narrows the page). A word that is a whole nickname, username or IP
 * address finds that account's or address's rows by index instead of reading the whole table ({@link #wordIn}).
 * Usernames and IP addresses are masked unless the table is the administrators' own ({@link #masked}); one row's are
 * read whole with {@link #personal}. One subclass per table says how its rows are shown. Writing is {@link AuditRecorder}.
 */
public abstract class AuditLogReader<E extends AuditLogEntry> {

    private static final Sort NEWEST_FIRST = Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));

    /** A whole action name ({@code LOGIN_FAILURE}). */
    private static final Pattern ACTION_NAME = Pattern.compile("[A-Z]+(_[A-Z]+)+");

    /** The actor's username at the start of the details ({@code AuditRecorder}). */
    private static final Pattern ACTOR = Pattern.compile("^username=([^,]*)");

    private final AuditLogRepository<E> repository;
    private final AuditLogPaging paging;
    private final KeptValue<Long> total;

    protected AuditLogReader(AuditLogRepository<E> repository, AuditLogPaging paging) {
        this.repository = repository;
        this.paging = paging;
        this.total = new KeptValue<>(paging.totalCacheTtl);
    }

    /** One page (1-based, below 1 means 1) newest first; rows per page come from {@code admin.page_size}. */
    @Transactional(readOnly = true)
    public Page<AuditLogView> findPage(int page) {
        return findPage(AuditLogFilter.NONE, page);
    }

    /**
     * One page (1-based) newest first of the rows the filter keeps. Unfiltered, the rows are always current and the
     * total (page numbers) may lag by up to the cache TTL; filtered, the total is counted.
     */
    @Transactional(readOnly = true)
    public Page<AuditLogView> findPage(AuditLogFilter filter, int page) {
        var pageable = PageRequest.of(PageNavigation.index(page), paging.listSettings.pageSize(), NEWEST_FIRST);
        if (filter.isEmpty()) {
            var rows = repository.findPageContentBy(pageable);
            return new PageImpl<>(named(views(rows), rows), pageable, countAll());
        }
        var rows = repository.findAll(matching(filter), pageable);
        return new PageImpl<>(named(views(rows.getContent()), rows.getContent()), pageable, rows.getTotalElements());
    }

    /** The {@code limit} most recent rows, newest first. */
    @Transactional(readOnly = true)
    public List<AuditLogView> findRecent(int limit) {
        var rows = repository.findPageContentBy(PageRequest.of(0, limit, NEWEST_FIRST));
        return named(views(rows), rows);
    }

    /** Number of rows, reused for {@code audit-total-cache-ttl}. */
    @Transactional(readOnly = true)
    public long countAll() {
        return total.get(repository::count);
    }

    /**
     * What the list leaves out of one row, for its "더보기": this table's own lines ({@link #details(AuditLogEntry, List)}),
     * the action's code and address, then the User-Agent and the details text. 404 when there is no such row.
     */
    @Transactional(readOnly = true)
    public List<AuditLogDetail> details(Long id) {
        var log = row(id);
        var lines = new ArrayList<AuditLogDetail>();
        details(log, lines);
        lines.add(new AuditLogDetail("작업 코드", log.getAction()));
        addressLine(log).ifPresent(lines::add);
        lines.add(new AuditLogDetail("User-Agent", shown(log.getUserAgent())));
        lines.add(new AuditLogDetail("상세", shown(detail(log))));
        return lines;
    }

    /** The details text, its actor masked where the list masks usernames. */
    private String detail(E log) {
        if (!masked() || log.getDetail() == null) {
            return log.getDetail();
        }
        return ACTOR.matcher(log.getDetail()).replaceFirst(actor ->
                Matcher.quoteReplacement("username=" + FormerMemberAlias.masked(actor.group(1))));
    }

    /**
     * Whether the screen shows usernames and IP addresses masked and finds them only when typed whole; the
     * administrators' own log does not.
     */
    protected boolean masked() {
        return true;
    }

    /** Whose row {@code id} is and where it came from, whole; empty when there is no such row. */
    @Transactional(readOnly = true)
    public Optional<LogPersonal> personal(long id) {
        return repository.findById(id).map(log -> {
            var userId = userId(log);
            return LogPersonal.signedIn(userId, userId == null ? null : paging.users.usernames(List.of(userId)).get(userId),
                    log.getIpAddress());
        });
    }

    /** The username of the member a filter narrows the rows to, as the rows show it; {@code null} for none. */
    @Transactional(readOnly = true)
    public String memberName(AuditLogFilter filter) {
        return filter.member() == null ? null
                : shownName(paging.users.usernames(List.of(filter.member())).get(filter.member()));
    }

    /** The address a filter narrows the rows to, as the rows show it; {@code null} for none. */
    @Transactional(readOnly = true)
    public String addressName(AuditLogFilter filter) {
        return filter.same() == null ? null : shownAddress(row(filter.same()));
    }

    private E row(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "기록을 찾을 수 없습니다."));
    }

    private String shownName(String username) {
        return masked() ? FormerMemberAlias.masked(username) : username;
    }

    private String shownAddress(E log) {
        return masked() ? paging.opened.ip(log.getIpAddress()) : log.getIpAddress();
    }

    private Optional<AuditLogDetail> addressLine(E log) {
        return Optional.ofNullable(address(log)).map(address -> new AuditLogDetail("주소", address));
    }

    /** The address the action was asked at, for "더보기"; {@code null} where the table keeps none. */
    protected String address(E log) {
        return null;
    }

    /** What the changed record is called: its kind and number. */
    protected String target(String type, String id) {
        return paging.names.target(type, id);
    }

    /** The same with the record's own name, for "더보기" (one row at a time: it is read). */
    protected String namedTarget(String type, String id) {
        return type == null ? "—" : paging.names.namedTarget(type, id);
    }

    /** Adds this table's own "더보기" lines (e.g. what was changed); none by default. */
    protected void details(E log, List<AuditLogDetail> lines) {
    }

    /** A stored value as shown, a dash when it is empty. */
    protected static String shown(String value) {
        return value == null || value.isBlank() ? "—" : value;
    }

    /** The table's own text attributes the words may be found in besides account, IP and action (e.g. a path). */
    protected List<String> searchedAttributes() {
        return List.of();
    }

    /** Adds this table's own conditions for the filter (e.g. the outcome); none by default. */
    protected void narrow(AuditLogFilter filter, Root<E> root, CriteriaBuilder cb, List<Predicate> conditions) {
    }

    /** The rows as shown; a table that shows names of other rows (e.g. boards) reads them once per page here. */
    protected List<AuditLogView> views(List<E> logs) {
        return logs.stream().map(this::toView).toList();
    }

    /** The row as shown, through one of the {@code view} methods with the parts this table has. */
    protected abstract AuditLogView toView(E log);

    /** A row of a table whose rows are all done changes (no outcome column). */
    protected AuditLogView view(E log, String target) {
        return new AuditLogView(log.getId(), username(log), log.getAction(), target, shownAddress(log), null, null,
                createdAt(log));
    }

    /** A row with an outcome: a refused one shows its reason code. */
    protected AuditLogView view(E log, String target, boolean success) {
        return new AuditLogView(log.getId(), username(log), log.getAction(), target, shownAddress(log), success,
                success ? null : log.getDetail(), createdAt(log));
    }

    private Specification<E> matching(AuditLogFilter filter) {
        var zone = paging.serviceTimeZone.zone();
        // A nickname may have spaces, and its capitals count.
        var whole = filter.query().isEmpty() ? Set.<Long>of() : accountsNamed(filter.query());
        var words = whole.isEmpty() ? filter.words() : new SearchWords(List.of(filter.query()));
        var address = filter.same() == null ? null : row(filter.same()).getIpAddress();
        var accounts = new HashMap<String, Set<Long>>();
        if (whole.isEmpty() && words.words().size() > 1) {
            Arrays.stream(filter.query().strip().split("\\s+")).distinct().limit(SearchWords.MAX_WORDS)
                    .forEach(typed -> accounts.put(typed.toLowerCase(Locale.ROOT), accountsNamed(typed)));
        } else {
            accounts.put(filter.query(), whole);
        }
        return (root, query, cb) -> {
            var conditions = new ArrayList<Predicate>();
            if (filter.from() != null) {
                conditions.add(cb.greaterThanOrEqualTo(root.get("createdAt"), filter.from().atStartOfDay(zone).toInstant()));
            }
            if (filter.to() != null) {
                conditions.add(cb.lessThan(root.get("createdAt"), filter.to().plusDays(1).atStartOfDay(zone).toInstant()));
            }
            if (!filter.action().isEmpty()) {
                conditions.add(cb.equal(root.get("action"), filter.action()));
            }
            if (filter.member() != null) {
                conditions.add(cb.equal(root.get("user").get("id"), filter.member()));
            }
            if (filter.same() != null) {
                conditions.add(cb.equal(root.get("ipAddress"), address));
            }
            if (filter.hours() != null) {
                conditions.add(cb.greaterThanOrEqualTo(root.get("createdAt"),
                        Instant.now().minus(Duration.ofHours(filter.hours()))));
            }
            words.words().forEach(word -> conditions.add(wordIn(word, accounts.getOrDefault(word, Set.of()), root, query, cb)));
            narrow(filter, root, cb, conditions);
            return cb.and(conditions.toArray(Predicate[]::new));
        };
    }

    /** The accounts the word names; an IP address or an action stays one, also when a member took it as a nickname. */
    private Set<Long> accountsNamed(String word) {
        return AddressSearch.isWhole(word) || ACTION_NAME.matcher(word).matches() ? Set.of()
                : paging.users.idsNamed(word);
    }

    /**
     * Rows of the word: a whole nickname or username ({@code accountIds}) finds what that account did and a whole IPv4 address what
     * came from it, both compared as they are so an index answers; any other word is looked for anywhere in the
     * username, IP, action (its name too) and the table's own text, which reads every row of the days asked for. Where usernames and
     * addresses are {@link #masked}, such a word is not looked for in them (or they could be found out letter by
     * letter), only whole leading numbers of an address ({@code 203.0.113}).
     */
    private Predicate wordIn(String word, Set<Long> accountIds, Root<E> root, CriteriaQuery<?> query, CriteriaBuilder cb) {
        if (!accountIds.isEmpty()) {
            var id = root.get("user").get("id");
            return accountIds.size() == 1 ? cb.equal(id, accountIds.iterator().next()) : id.in(accountIds);
        }
        if (AddressSearch.isWhole(word)) {
            return cb.equal(root.get("ipAddress"), word);
        }
        var places = new ArrayList<TextMatch.Place<E>>();
        if (!masked()) {
            var user = userOf(root);
            places.add((r, q, builder, pattern) -> builder.like(builder.lower(user.get("username")), pattern, '\\'));
            places.add(TextMatch.attribute("ipAddress"));
        } else {
            AddressSearch.startPattern(word).ifPresent(start ->
                    places.add((r, q, builder, pattern) -> builder.like(r.get("ipAddress"), start)));
        }
        places.add(TextMatch.attribute("action"));
        var named = paging.names.actionsNamed(word);
        if (!named.isEmpty()) {
            places.add((r, q, builder, pattern) -> r.get("action").in(named));
        }
        searchedAttributes().forEach(name -> places.add(TextMatch.attribute(name)));
        return TextMatch.everyWord(new SearchWords(List.of(word)), places).toPredicate(root, query, cb);
    }

    /** The acting account, joined (once) only to search its username (the rows' accounts are not read with them). */
    private static <E> Join<E, ?> userOf(Root<E> root) {
        return root.getJoins().stream().findFirst().<Join<E, ?>>map(join -> join)
                .orElseGet(() -> root.join("user", JoinType.LEFT));
    }

    /** Filled in by {@link #named}, so a row never loads its whole account. */
    private static String username(AuditLogEntry log) {
        return null;
    }

    /**
     * The views with the acting accounts' usernames, read for the whole page in one query of ids and usernames
     * (the views are in the rows' order).
     */
    private List<AuditLogView> named(List<AuditLogView> views, List<E> logs) {
        var ids = logs.stream().map(AuditLogReader::userId).filter(Objects::nonNull).distinct().toList();
        var names = paging.users.usernames(ids);
        var named = new ArrayList<AuditLogView>(views.size());
        for (int i = 0; i < views.size(); i++) {
            var view = views.get(i);
            var userId = userId(logs.get(i));
            named.add(userId == null ? view : new AuditLogView(view.id(), shownName(names.get(userId)), view.action(),
                    view.target(), view.ipAddress(), view.success(), view.failureReason(), view.createdAt()));
        }
        return named;
    }

    /** The account's id without loading it (the reference holds it). */
    private static Long userId(AuditLogEntry log) {
        return log.getUser() == null ? null : log.getUser().getId();
    }

    private String createdAt(AuditLogEntry log) {
        return paging.displayTime.format(log.getCreatedAt());
    }
}
