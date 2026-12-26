package com.javaboard.service.auditlog;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.audit.AuditLogEntry;
import com.javaboard.dto.member.LogPersonal;
import com.javaboard.service.address.AddressRows;
import com.javaboard.service.address.AddressTrail;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/** What an address did by an audit table, its actions counted under a few words. One subclass per table. */
abstract class AuditTrail<E extends AuditLogEntry> implements AddressTrail {

    private static final int TOP = 10;

    private final Class<E> entity;
    private final String menu;
    private final AuditLogReader<E> reader;
    private final AddressRows rows;

    AuditTrail(Class<E> entity, String menu, AuditLogReader<E> reader, AddressRows rows) {
        this.entity = entity;
        this.menu = menu;
        this.reader = reader;
        this.rows = rows;
    }

    /** What the line is called. */
    protected abstract String place();

    /** The words for these actions, in this order; other actions are "{@link #others}". */
    protected abstract Map<String, Set<AuditAction>> words();

    protected String others() {
        return "그 밖";
    }

    /** Whose rows show that the member was at the address. */
    protected Set<Long> members(AddressRows rows, String address, Instant since) {
        return rows.members(entity, "user.id", address, since);
    }

    /** The line of an address without a row; empty: no line. */
    protected abstract Optional<String> none();

    @Override
    public String log() {
        return menu;
    }

    @Override
    public String menu() {
        return menu;
    }

    @Override
    public Optional<String> address(long id) {
        return reader.personal(id).map(LogPersonal::ip);
    }

    @Override
    public List<Part> parts(String address, Instant since) {
        var totals = rows.totals(entity, address, since);
        if (totals.count() == 0) {
            return none().map(text -> Part.none(place(), text)).stream().toList();
        }
        return List.of(new Part(place(), totals.count(), totals.first(), totals.last(),
                summary(rows.counts(entity, "action", address, since)), "/admin/" + menu + "?same=" + totals.newest(),
                rows.top(entity, "userAgent", address, since, TOP), List.of(), members(rows, address, since)));
    }

    /** {@code 로그인 성공 24, 로그인 실패 20}. */
    private String summary(Map<String, Long> actions) {
        var counts = new LinkedHashMap<String, Long>();
        words().keySet().forEach(word -> counts.put(word, 0L));
        actions.forEach((action, times) -> counts.merge(words().entrySet().stream()
                .filter(word -> word.getValue().stream().anyMatch(each -> each.name().equals(action)))
                .map(Map.Entry::getKey).findFirst().orElse(others()), times, Long::sum));
        return counts.entrySet().stream().filter(count -> count.getValue() > 0)
                .map(count -> String.format("%s %,d", count.getKey(), count.getValue())).collect(Collectors.joining(", "));
    }

    /** {@code words} of {word, actions} pairs, in order. */
    static Map<String, Set<AuditAction>> inOrder(List<Map.Entry<String, Set<AuditAction>>> words) {
        var ordered = new LinkedHashMap<String, Set<AuditAction>>();
        words.forEach(word -> ordered.put(word.getKey(), word.getValue()));
        return ordered;
    }
}
