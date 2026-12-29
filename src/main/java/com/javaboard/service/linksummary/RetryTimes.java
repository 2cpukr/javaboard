package com.javaboard.service.linksummary;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * When a site that did not answer is tried again, each counted from the first try, as an administrator writes it
 * ("10분, 30분, 1시간"). Nothing written: never by itself.
 */
record RetryTimes(List<Duration> times) {

    static final String FIRST = "10분, 30분, 1시간, 6시간, 24시간";
    static final int MAX_TIMES = 10;
    private static final Duration LONGEST = Duration.ofDays(7);
    private static final Pattern TIME = Pattern.compile("(\\d{1,5})\\s*(분|시간)");

    /** Empty when it is not such a list, or a time is not later than the one before it. */
    static Optional<RetryTimes> parse(String value) {
        var times = new ArrayList<Duration>();
        if (value.isBlank()) {
            return Optional.of(new RetryTimes(times));
        }
        var before = Duration.ZERO;
        for (var written : value.strip().split("\\s*,\\s*", -1)) {
            var time = TIME.matcher(written);
            if (!time.matches()) {
                return Optional.empty();
            }
            long number = Long.parseLong(time.group(1));
            var next = time.group(2).equals("분") ? Duration.ofMinutes(number) : Duration.ofHours(number);
            if (next.compareTo(before) <= 0 || next.compareTo(LONGEST) > 0 || times.size() == MAX_TIMES) {
                return Optional.empty();
            }
            times.add(next);
            before = next;
        }
        return Optional.of(new RetryTimes(List.copyOf(times)));
    }

    /** How long to wait after the try that was put off this many times before; empty when it is given up. */
    Optional<Duration> after(int putOff) {
        return putOff >= times.size() ? Optional.empty()
                : Optional.of(putOff == 0 ? times.getFirst() : times.get(putOff).minus(times.get(putOff - 1)));
    }

    @Override
    public String toString() {
        return times.stream().map(time -> time.toMinutes() % 60 == 0 ? time.toHours() + "시간" : time.toMinutes() + "분")
                .collect(Collectors.joining(", "));
    }
}
