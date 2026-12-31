package com.javaboard.service.report;

import com.javaboard.repository.board.BoardEntry;
import com.javaboard.repository.report.BoardReportRepository;
import com.javaboard.service.board.BoardDirectory;
import com.javaboard.service.posting.WritingStop;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Stops a member whose post or comment the AI closed as an advertisement ({@link AiHeldPosts}) from writing for a while,
 * longer each time ({@link AdPauseSettings}, user request 2027-01-01), so that an administrator has time to look. Read
 * from the AI's reports that still keep something closed, and kept nowhere else: one an administrator opens again
 * (조치 불필요) no longer counts, and what it stopped goes on at once.
 */
@Component
public class AdPauses implements WritingStop {

    static final String REASON = "AI가 광고로 본 글이 있어 글쓰기가 정지되었습니다. 광고가 아니면 그 글에서 알려 주세요.";

    /**
     * Where a member stands now.
     *
     * @param times how many times they were caught within the days that count
     * @param pause how long the last one stops writing
     * @param until until when; not in the future once it is over
     */
    public record Standing(int times, Duration pause, Instant until) {

        public boolean paused(Instant now) {
            return until.isAfter(now);
        }
    }

    private final BoardReportRepository reports;
    private final AdPauseSettings settings;

    private final BoardDirectory boards;

    AdPauses(BoardReportRepository reports, AdPauseSettings settings, BoardDirectory boards) {
        this.boards = boards;
        this.reports = reports;
        this.settings = settings;
    }

    /** Whether anybody is stopped at all: not once it is turned off or no board has its posts looked at. */
    private boolean stops() {
        return settings.view().on() && boards.all().stream().anyMatch(BoardEntry::findsAds);
    }

    /** Asked on every post a member opens (the comment box), so without a query on a site that does not use it. */
    @Override
    @Transactional(readOnly = true)
    public Optional<Stop> of(Long memberId) {
        if (!stops()) {
            return Optional.empty();
        }
        var now = Instant.now();
        return Optional.ofNullable(standings(List.of(memberId)).get(memberId)).filter(found -> found.paused(now))
                .map(found -> new Stop(found.until(), REASON));
    }

    /** Of the members who were caught within the days that count. */
    @Transactional(readOnly = true)
    public Map<Long, Standing> standings(Collection<Long> memberIds) {
        if (memberIds.isEmpty()) {
            return Map.of();
        }
        var now = Instant.now();
        var caught = new HashMap<Long, List<Instant>>();
        // Twice the days: the last one's own number needs those before it.
        for (var row : reports.findAdvertisementTimes(memberIds, now.minus(settings.counted().multipliedBy(2)))) {
            caught.computeIfAbsent((Long) row[0], id -> new ArrayList<>()).add((Instant) row[1]);
        }
        var standings = new HashMap<Long, Standing>();
        caught.forEach((member, times) -> standing(times, now).ifPresent(found -> standings.put(member, found)));
        return standings;
    }

    /**
     * Goes through the times in order. What is caught while writing is already stopped was written before that, so several
     * posts put up at once are one time, not several.
     */
    private Optional<Standing> standing(List<Instant> caught, Instant now) {
        var counted = new ArrayList<Instant>();
        boolean stops = stops();
        var last = new Standing(0, Duration.ZERO, Instant.EPOCH);
        for (var at : caught) {
            if (at.isBefore(last.until())) {
                continue;
            }
            counted.removeIf(earlier -> earlier.isBefore(at.minus(settings.counted())));
            counted.add(at);
            var pause = stops ? settings.pauseOf(counted.size()) : Duration.ZERO;
            last = new Standing(counted.size(), pause, at.plus(pause));
        }
        counted.removeIf(earlier -> earlier.isBefore(now.minus(settings.counted())));
        return counted.isEmpty() ? Optional.empty() : Optional.of(new Standing(
                last.paused(now) ? last.times() : counted.size(), last.pause(), last.until()));
    }
}
