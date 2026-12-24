package com.javaboard.service.slowquery;

import com.javaboard.domain.slowquery.SlowQuery;
import com.javaboard.domain.slowquery.SlowQueryKind;
import com.javaboard.dto.common.PageNavigation;
import com.javaboard.dto.common.SearchWords;
import com.javaboard.repository.common.TextMatch;
import com.javaboard.repository.slowquery.SlowQueryRepository;
import com.javaboard.service.settings.DisplayTime;
import com.javaboard.service.member.MemberDisplayNames;
import com.javaboard.service.settings.AdminListSettings;
import com.javaboard.service.system.AdminAlertLink;
import com.javaboard.service.system.AdminAlertLinkSource;
import com.javaboard.service.system.DatabaseWatch;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * The slow query records for administrators (menu {@value #MENU}, super administrators only: the statements show the
 * tables and columns of the database): newest first, all of them, only the cancelled ones or only the slow ones,
 * with how many each view has, narrowed as a {@link SlowQueryFilter} asks. A page costs a fixed number of queries.
 */
@Service
public class SlowQueryQueryService implements AdminAlertLinkSource {

    public static final String MENU = "slow-queries";
    static final String PATH = "/admin/" + MENU;
    private static final Sort NEWEST_FIRST = Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));
    private static final String NOBODY = "-";

    /** The views of the screen and the kinds each shows. */
    public enum View {
        ALL("전체", EnumSet.allOf(SlowQueryKind.class)),
        CANCELLED("취소됨", EnumSet.of(SlowQueryKind.STATEMENT_TIMEOUT, SlowQueryKind.LOCK_TIMEOUT)),
        SLOW("느림", EnumSet.of(SlowQueryKind.SLOW));

        private final String label;
        private final Set<SlowQueryKind> kinds;

        View(String label, Set<SlowQueryKind> kinds) {
            this.label = label;
            this.kinds = kinds;
        }

        /** The view named in the address ({@code cancelled}, {@code slow}); anything else is all. */
        public static View of(String name) {
            return Arrays.stream(values()).filter(view -> view.param().equals(name)).findFirst().orElse(ALL);
        }

        public String label() {
            return label;
        }

        public String param() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /** How many records each view has. */
    public record Counts(long all, long cancelled, long slow) {

        public long of(View view) {
            return switch (view) {
                case ALL -> all;
                case CANCELLED -> cancelled;
                case SLOW -> slow;
            };
        }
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

    /** One page (1-based) of the records the filter keeps. */
    @Transactional(readOnly = true)
    public Page<SlowQueryView> page(SlowQueryFilter filter, int page) {
        var rows = queries.findAll(found(filter).and(ofKind(filter.view().kinds)),
                PageRequest.of(PageNavigation.index(page), listSettings.pageSize(), NEWEST_FIRST));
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

    /** How many records each view has of what the filter looks for, whichever view it is in. */
    @Transactional(readOnly = true)
    public Counts counts(SlowQueryFilter filter) {
        long cancelled = queries.count(found(filter).and(ofKind(View.CANCELLED.kinds)));
        long slow = queries.count(found(filter).and(ofKind(View.SLOW.kinds)));
        return new Counts(cancelled + slow, cancelled, slow);
    }

    /** The filter's days and place, not its view. */
    private Specification<SlowQuery> found(SlowQueryFilter filter) {
        var conditions = new ArrayList<Specification<SlowQuery>>();
        if (filter.from() != null) {
            var start = displayTime.startOf(filter.from());
            conditions.add((root, query, cb) -> cb.greaterThanOrEqualTo(root.get("createdAt"), start));
        }
        if (filter.to() != null) {
            var end = displayTime.endOf(filter.to());
            conditions.add((root, query, cb) -> cb.lessThan(root.get("createdAt"), end));
        }
        if (!filter.origin().isEmpty()) {
            conditions.add(TextMatch.everyWord(SearchWords.of(filter.origin()), List.of(TextMatch.attribute("origin"))));
        }
        return Specification.allOf(conditions);
    }

    private static Specification<SlowQuery> ofKind(Set<SlowQueryKind> kinds) {
        return (root, query, cb) -> root.get("kind").in(kinds);
    }

    /** "30.0초", "3.3초". */
    static String seconds(long millis) {
        return String.format(Locale.ROOT, "%.1f초", millis / 1000.0);
    }

    @Override
    public List<AdminAlertLink> adminAlertLinks() {
        return List.of(new AdminAlertLink(DatabaseWatch.KIND, DatabaseWatch.POOL_KEY, MENU, PATH, "느린 쿼리 보기"));
    }
}
