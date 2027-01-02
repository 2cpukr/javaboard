package com.javaboard.service.giveaway;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.giveaway.Giveaway;
import com.javaboard.domain.giveaway.GiveawayEntry;
import com.javaboard.domain.giveaway.GiveawayMethod;
import com.javaboard.domain.giveaway.GiveawayStatus;
import com.javaboard.domain.giveaway.Ladder;
import com.javaboard.dto.board.BoardPermissions;
import com.javaboard.dto.giveaway.GiveawayForm;
import com.javaboard.dto.giveaway.GiveawayView;
import com.javaboard.repository.giveaway.GiveawayEntryRepository;
import com.javaboard.repository.giveaway.GiveawayRepository;
import com.javaboard.service.member.MemberDisplayNames;
import com.javaboard.service.point.PointSettings;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Reading a post's giveaway for one viewer: its rules and conditions, how many applied (who only first come and on a ladder), whether the viewer
 * applied or won, what they may do, and once drawn the winners' names. A fixed number of queries.
 */
@Service
public class GiveawayQueryService {

    private final GiveawayRepository giveaways;
    private final GiveawayEntryRepository entries;
    private final MemberDisplayNames names;
    private final DisplayTime displayTime;
    private final GiveawayService giveawayService;
    private final GiveawayEligibility eligibility;
    private final PointSettings points;

    public GiveawayQueryService(GiveawayRepository giveaways, GiveawayEntryRepository entries, MemberDisplayNames names,
                                DisplayTime displayTime, GiveawayService giveawayService, GiveawayEligibility eligibility, PointSettings points) {
        this.points = points;
        this.eligibility = eligibility;
        this.giveawayService = giveawayService;
        this.giveaways = giveaways;
        this.entries = entries;
        this.names = names;
        this.displayTime = displayTime;
    }

    /**
     * The giveaway of a post for one viewer, or {@code null} when it has none.
     *
     * @param viewerId the signed-in member, or {@code null}
     * @param author   whether the viewer wrote the post
     */
    @Transactional(readOnly = true)
    public GiveawayView panel(Long articleId, Long viewerId, boolean author, BoardPermissions permissions) {
        var giveaway = giveaways.findByArticleId(articleId).orElse(null);
        if (giveaway == null) {
            return null;
        }
        var now = Instant.now();
        var mine = viewerId == null ? Optional.<GiveawayEntry>empty()
                : entries.findByGiveawayIdAndUserId(giveaway.getId(), viewerId);
        var state = state(giveaway, now);
        boolean taking = "OPEN".equals(state);
        List<GiveawayView.Winner> winners = List.of();
        if (giveaway.getStatus() == GiveawayStatus.DRAWN) {
            var ids = entries.findWinnerIds(giveaway.getId());
            var authors = names.authors(ids);
            winners = ids.stream().map(id -> MemberDisplayNames.Author.of(authors, id))
                    .map(found -> new GiveawayView.Winner(found.name(), found.key(), found.icon())).toList();
        }
        boolean mayApply = taking && viewerId != null && !author && permissions.read() && mine.isEmpty();
        var checks = eligibility.conditions(giveaway, mayApply ? viewerId : null);
        return view(giveaway, state, checks, applicants(giveaway), mine,
                mayApply && checks.stream().allMatch(GiveawayView.Condition::met),
                author && giveawayService.changeable(giveaway, entries.countByGiveawayId(giveaway.getId()) > 0, now),
                author && giveaway.getStatus() == GiveawayStatus.OPEN, winners, places(giveaway, viewerId), ladder(giveaway, viewerId));
    }

    /** How the post would show a giveaway with these values to a member who may apply; nothing is stored. */
    public GiveawayView preview(Board board, GiveawayForm form) {
        var now = Instant.now();
        var giveaway = giveawayService.unsaved(board, form, now);
        var state = state(giveaway, now);
        return view(giveaway, state, eligibility.conditions(giveaway, null), 0, Optional.empty(), "OPEN".equals(state), false, false, List.of(),
                giveaway.getMethod() == GiveawayMethod.FIRST_COME ? List.of() : null,
                form.isLadder() ? new GiveawayView.LadderPanel(giveaway.ladderResultList(), Ladder.ROWS, null, List.of(), List.of())
                        : null);
    }

    private GiveawayView view(Giveaway giveaway, String state, List<GiveawayView.Condition> checks, long applicants,
                              Optional<GiveawayEntry> mine,
                              boolean canApply, boolean canEdit, boolean canCancel, List<GiveawayView.Winner> winners,
                              List<GiveawayView.Place> places, GiveawayView.LadderPanel ladder) {
        return new GiveawayView(giveaway.getMethod().name(), giveaway.getMethod().label(), giveaway.getWinners(),
                displayTime.formatMinutes(giveaway.getStartsAt()), displayTime.formatMinutes(giveaway.getEndsAt()),
                state, label(state, giveaway.getMethod() == GiveawayMethod.LADDER), points.enabled() ? giveaway.getCostPoints() : 0,
                points.enabled() ? giveaway.getLoserFee() : 0,
                checks.stream().map(GiveawayView.Condition::text).toList(), checks, applicants, mine.isPresent(),
                mine.map(GiveawayEntry::isWinner).orElse(false), canApply, "OPEN".equals(state) && mine.isPresent(),
                canEdit, canCancel, winners, places, ladder);
    }

    /** How many applied: until it is drawn, those who can still win (as {@link GiveawayDraw} counts them). */
    private long applicants(Giveaway giveaway) {
        return giveaway.getStatus() == GiveawayStatus.OPEN ? entries.countActive(giveaway.getId())
                : entries.countByGiveawayId(giveaway.getId());
    }

    /** Who applied first come, in order; once drawn the winners. */
    private List<GiveawayView.Place> places(Giveaway giveaway, Long viewerId) {
        if (giveaway.getMethod() != GiveawayMethod.FIRST_COME) {
            return null;
        }
        var ids = giveaway.getStatus() == GiveawayStatus.DRAWN ? entries.findWinnerIds(giveaway.getId())
                : entries.findActive(giveaway.getId()).stream().map(GiveawayEntry::getUserId).toList();
        var authors = names.authors(ids);
        return ids.stream().map(id -> {
            var found = MemberDisplayNames.Author.of(authors, id);
            return new GiveawayView.Place(found.name(), found.key(), found.icon(), id.equals(viewerId));
        }).toList();
    }

    /** A ladder's results, who starts where, and once drawn its rungs and every entrant's result. */
    private GiveawayView.LadderPanel ladder(Giveaway giveaway, Long viewerId) {
        if (giveaway.getMethod() != GiveawayMethod.LADDER) {
            return null;
        }
        var drawn = giveaway.ladder();
        var placed = (drawn == null ? entries.findActive(giveaway.getId())
                : entries.findByGiveawayIdOrderByIdAsc(giveaway.getId())).stream()
                .filter(entry -> entry.getLadderLane() != null && (drawn == null || entry.getLadderResult() != null))
                .sorted(Comparator.comparingInt(GiveawayEntry::getLadderLane)).toList();
        var authors = names.authors(placed.stream().map(GiveawayEntry::getUserId).toList());
        var seats = placed.stream().map(entry -> {
            var found = MemberDisplayNames.Author.of(authors, entry.getUserId());
            return new GiveawayView.LadderPanel.Seat(entry.getLadderLane(), found.name(), found.key(), found.icon(),
                    entry.getUserId().equals(viewerId));
        }).toList();
        if (drawn == null) {
            return new GiveawayView.LadderPanel(giveaway.ladderResultList(), Ladder.ROWS, null, List.of(), seats);
        }
        var lanes = seats.stream().map(seat -> new GiveawayView.LadderPanel.Lane(seat.lane(), drawn.follow(seat.lane()),
                seat.name(), seat.key(), seat.icon(), seat.mine())).toList();
        return new GiveawayView.LadderPanel(giveaway.ladderResultList(), Ladder.ROWS, drawn.text(), lanes, seats);
    }

    private static String state(Giveaway giveaway, Instant now) {
        return switch (giveaway.getStatus()) {
            case DRAWN -> "DRAWN";
            case CANCELED -> "CANCELED";
            case OPEN -> now.isBefore(giveaway.getStartsAt()) ? "UPCOMING"
                    : now.isBefore(giveaway.getEndsAt()) ? "OPEN" : "DRAWING";
        };
    }

    private static String label(String state, boolean ladder) {
        return switch (state) {
            case "UPCOMING" -> "시작 전";
            case "OPEN" -> "신청 중";
            case "DRAWING" -> "추첨 중";
            case "DRAWN" -> ladder ? "결과 발표" : "당첨자 발표";
            default -> "취소됨";
        };
    }
}
