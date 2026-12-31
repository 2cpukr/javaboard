package com.javaboard.service.report;

import com.javaboard.dto.report.ReportedAuthor;
import com.javaboard.service.member.MemberRecords;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

/** What the report lists say beside an author's name, so that who decides sees whether they only came to advertise (user request 2027-01-01). */
@Component
class ReportedAuthors {

    private final MemberRecords members;
    private final AdPauses pauses;
    private final DisplayTime times;

    ReportedAuthors(MemberRecords members, AdPauses pauses, DisplayTime times) {
        this.members = members;
        this.pauses = pauses;
        this.times = times;
    }

    /** By member id; two queries however many there are. */
    Map<Long, ReportedAuthor> of(Collection<Long> ids) {
        var now = Instant.now();
        var standings = pauses.standings(ids);
        var authors = new HashMap<Long, ReportedAuthor>();
        members.joinedAt(ids).forEach((id, joined) -> {
            var standing = standings.get(id);
            boolean paused = standing != null && standing.paused(now);
            authors.put(id, new ReportedAuthor(times.formatDate(joined) + " 가입, " + since(joined, now), standing == null ? 0 : standing.times(),
                    paused ? standing.pause().toHours() + "시간 정지 중" : null, paused ? times.formatMinutes(standing.until()) : null));
        });
        return authors;
    }

    /** "2일째", "3개월째", "5년째": the day they joined is the first. */
    static String since(Instant joined, Instant now) {
        long days = Math.max(0, Duration.between(joined, now).toDays());
        return days < 30 ? days + 1 + "일째" : days < 365 ? days / 30 + "개월째" : days / 365 + "년째";
    }
}
