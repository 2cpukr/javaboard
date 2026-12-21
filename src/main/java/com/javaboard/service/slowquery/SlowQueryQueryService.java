package com.javaboard.service.slowquery;

import com.javaboard.domain.slowquery.SlowQuery;
import com.javaboard.domain.slowquery.SlowQueryKind;
import com.javaboard.dto.common.PageNavigation;
import com.javaboard.repository.slowquery.SlowQueryRepository;
import com.javaboard.service.settings.DisplayTime;
import com.javaboard.service.member.MemberDisplayNames;
import com.javaboard.service.settings.AdminListSettings;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * The slow query records for administrators (menu {@value #MENU}, super administrators only: the statements show the
 * tables and columns of the database): newest first, all of them, only the cancelled ones or only the slow ones,
 * with how many each view has. A page costs a fixed number of queries.
 */
@Service
public class SlowQueryQueryService {

    public static final String MENU = "slow-queries";
    private static final String NOBODY = "-";

    /** The views of the screen and the kinds each shows. */
    public enum View {
        ALL(EnumSet.allOf(SlowQueryKind.class)),
        CANCELLED(EnumSet.of(SlowQueryKind.STATEMENT_TIMEOUT, SlowQueryKind.LOCK_TIMEOUT)),
        SLOW(EnumSet.of(SlowQueryKind.SLOW));

        private final Set<SlowQueryKind> kinds;

        View(Set<SlowQueryKind> kinds) {
            this.kinds = kinds;
        }

        /** The view named in the address ({@code cancelled}, {@code slow}); anything else is all. */
        public static View of(String name) {
            return Arrays.stream(values()).filter(view -> view.param().equals(name)).findFirst().orElse(ALL);
        }

        public String param() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /** How many records each view has. */
    public record Counts(long all, long cancelled, long slow) {
    }

    private final SlowQueryRepository queries;
    private final SlowQueryLog recorder;
    private final MemberDisplayNames names;
    private final DisplayTime displayTime;
    private final AdminListSettings listSettings;

    public SlowQueryQueryService(SlowQueryRepository queries, SlowQueryLog recorder, MemberDisplayNames names,
                                 DisplayTime displayTime, AdminListSettings listSettings) {
        this.queries = queries;
        this.recorder = recorder;
        this.names = names;
        this.displayTime = displayTime;
        this.listSettings = listSettings;
    }

    /** One page (1-based) of the view's records; the ones still in memory are written first. */
    @Transactional(readOnly = true)
    public Page<SlowQueryView> page(View view, int page) {
        var rows = queries.findByKindInOrderByCreatedAtDescIdDesc(view.kinds,
                PageRequest.of(PageNavigation.index(page), listSettings.pageSize()));
        var people = names.of(rows.getContent().stream().map(SlowQuery::getUserId).filter(Objects::nonNull).toList());
        return rows.map(row -> new SlowQueryView(displayTime.format(row.getCreatedAt()), row.getKind().label(),
                row.getKind().detail(), row.getKind().cancelled(), seconds(row.getDurationMs()), row.getOrigin(),
                row.getUserId() == null ? NOBODY : MemberDisplayNames.nameOf(people, row.getUserId()),
                row.getStatement()));
    }

    /** Writes the records still in memory, so the screen shows what just happened. */
    public void writePending() {
        recorder.flush();
    }

    @Transactional(readOnly = true)
    public Counts counts() {
        long cancelled = 0;
        long slow = 0;
        for (var row : queries.countByKind()) {
            if (((SlowQueryKind) row[0]).cancelled()) {
                cancelled += (Long) row[1];
            } else {
                slow += (Long) row[1];
            }
        }
        return new Counts(cancelled + slow, cancelled, slow);
    }

    /** "30.0초", "3.3초". */
    static String seconds(long millis) {
        return String.format(Locale.ROOT, "%.1f초", millis / 1000.0);
    }
}
