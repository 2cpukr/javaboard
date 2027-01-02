package com.javaboard.domain.common;

import java.time.Instant;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Something administrators keep several of, of which the site shows one at a time: the one switched on whose period it is
 * (로고 관리, 명절 장식). Of two at once the one that started later shows, so a holiday inside a season needs no order.
 */
public interface ShownForPeriod {

    Long getId();

    /** {@code null}: it has always been there. */
    Instant getStartsAt();

    /** {@code null}: until it is switched off. */
    Instant getEndsAt();

    boolean isActive();

    default ShowingStatus statusAt(Instant now) {
        return ShowingStatus.of(isActive(), getStartsAt(), getEndsAt(), now);
    }

    /** The one of these that shows at {@code now}. */
    static <T extends ShownForPeriod> Optional<T> shown(Collection<T> all, Instant now) {
        return all.stream().filter(one -> one.statusAt(now) == ShowingStatus.LIVE).max(byStart());
    }

    /** For an admin list: what shows or will show by its start, then what ended, the latest first. */
    static <T extends ShownForPeriod> List<T> listed(Collection<T> all, Instant now) {
        Comparator<T> order = Comparator.comparing(one -> ended(one, now));
        return all.stream().sorted(order.thenComparing((a, b) -> ended(a, now)
                ? b.getEndsAt().compareTo(a.getEndsAt()) : ShownForPeriod.<T>byStart().compare(a, b))).toList();
    }

    private static boolean ended(ShownForPeriod one, Instant now) {
        return one.statusAt(now) == ShowingStatus.ENDED;
    }

    private static <T extends ShownForPeriod> Comparator<T> byStart() {
        return Comparator.<T, Instant>comparing(ShownForPeriod::getStartsAt, Comparator.nullsFirst(Comparator.naturalOrder()))
                .thenComparing(ShownForPeriod::getId);
    }
}
