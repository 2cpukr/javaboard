package com.javaboard.service.mailrequest;

import com.javaboard.domain.maillog.MailRequestKind;
import com.javaboard.domain.maillog.MailRequestResult;
import com.javaboard.dto.common.DateRange;
import jakarta.persistence.Query;

import java.time.Instant;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * The mail request records a screen reads: those of the period, of the kind if chosen, that ended in one of
 * {@code results} (empty: any), and by the searched {@code value} if there is a {@code field}.
 */
record MailRequestFilter(Instant start, Instant end, MailRequestKind kind, Set<MailRequestResult> results,
                         Field field, Object value) {

    /** What a search looks for (a member by nickname or username): the parameter value, its name and what it compares. */
    enum Field {
        DOMAIN("domain", "도메인", "r.emailDomain like :value"),
        USERNAME("username", "닉네임·아이디", "r.userId in :value"),
        IP("ip", "IP", "r.ipAddress in :value"),
        EMAIL("email", "이메일", "r.emailHash in :value");

        private final String param;
        private final String label;
        private final String condition;

        Field(String param, String label, String condition) {
            this.param = param;
            this.label = label;
            this.condition = condition;
        }

        String param() { return param; }
        String label() { return label; }
        String condition() { return condition; }

        static Field of(String param) {
            return Arrays.stream(values()).filter(field -> field.param.equals(param)).findFirst().orElse(null);
        }
    }

    /** The records of the days of the range, in the time zone they are stored in. */
    static MailRequestFilter of(DateRange range, ZoneId zone, MailRequestKind kind) {
        return new MailRequestFilter(range.from().atStartOfDay(zone).toInstant(),
                range.to().plusDays(1).atStartOfDay(zone).toInstant(), kind, Set.of(), null, null);
    }

    String where() {
        return "r.createdAt >= :start and r.createdAt < :end" + (kind == null ? "" : " and r.kind = :kind")
                + (results.isEmpty() ? "" : " and r.result in :results") + (field == null ? "" : " and " + field.condition);
    }

    <T extends Query> T bind(T query) {
        query.setParameter("start", start).setParameter("end", end);
        if (kind != null) {
            query.setParameter("kind", kind);
        }
        if (!results.isEmpty()) {
            query.setParameter("results", results);
        }
        if (field != null) {
            query.setParameter("value", value);
        }
        return query;
    }

    /** The kind of a parameter value, null for none (any kind). */
    static MailRequestKind kind(String param) {
        return Arrays.stream(MailRequestKind.values()).filter(each -> each.name().equalsIgnoreCase(param)).findFirst().orElse(null);
    }

    static String param(MailRequestKind kind) {
        return kind == null ? "" : kind.name().toLowerCase(Locale.ROOT);
    }

    /** The kinds to choose from. */
    static List<MailRequestChoice> kinds() {
        return Arrays.stream(MailRequestKind.values()).map(kind -> new MailRequestChoice(param(kind), kind.label())).toList();
    }
}
