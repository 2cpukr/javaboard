package com.javaboard.service.minigame.vote;

import com.javaboard.domain.minigame.vote.DailyVote;
import com.javaboard.domain.minigame.vote.DailyVoteBallot;
import com.javaboard.domain.minigame.vote.DailyVoteCandidate;
import com.javaboard.domain.minigame.vote.DailyVotePhoto;
import com.javaboard.domain.minigame.vote.DailyVoteMark.Kind;
import com.javaboard.domain.minigame.vote.VoteChoice;
import com.javaboard.dto.common.PageNavigation;
import com.javaboard.dto.minigame.vote.DailyVotePage;
import com.javaboard.repository.minigame.vote.DailyVoteBallotRepository;
import com.javaboard.repository.minigame.vote.DailyVoteCandidateRepository;
import com.javaboard.repository.minigame.vote.DailyVoteMarkRepository;
import com.javaboard.repository.minigame.vote.DailyVoteRepository;
import com.javaboard.service.member.MemberDisplayNames;
import com.javaboard.service.member.MemberDisplayNames.Author;
import com.javaboard.service.posting.NewMemberSettings;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import com.javaboard.service.settings.DisplayTime;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Stream;

/** What the daily vote page shows. Not in a transaction: the first reader of a day may hang its vote in one of its own. */
@Service
public class DailyVoteQueryService {

    /** Candidates on a page, and past votes before and after 더보기. */
    static final int CANDIDATES = 10;
    static final int PAST = 5;
    static final int MORE_PAST = 30;
    private static final DateTimeFormatter MONTH_DAY = DateTimeFormatter.ofPattern("MM-dd");

    private final DailyVoteGame game;
    private final DailyVoteSettings settings;
    private final DailyVotePicker picker;
    private final DailyVotePoints points;
    private final DailyVoteRepository votes;
    private final DailyVoteCandidateRepository candidates;
    private final DailyVoteMarkRepository marks;
    private final DailyVoteBallotRepository ballots;
    private final MemberDisplayNames names;
    private final NewMemberSettings newMembers;
    private final DailyVotePhotos photos;
    private final DisplayTime displayTime;

    public DailyVoteQueryService(DailyVoteGame game, DailyVoteSettings settings, DailyVotePicker picker,
                                 DailyVotePoints points, DailyVoteRepository votes, DailyVoteCandidateRepository candidates,
                                 DailyVoteMarkRepository marks, DailyVoteBallotRepository ballots, MemberDisplayNames names,
                                 NewMemberSettings newMembers, DailyVotePhotos photos, DisplayTime displayTime) {
        this.game = game;
        this.settings = settings;
        this.picker = picker;
        this.points = points;
        this.votes = votes;
        this.candidates = candidates;
        this.marks = marks;
        this.ballots = ballots;
        this.names = names;
        this.newMembers = newMembers;
        this.photos = photos;
        this.displayTime = displayTime;
    }

    /** The page with its candidates' page links. */
    public record View(DailyVotePage page, PageNavigation nav) {
    }

    /**
     * For a viewer ({@code userId} null for visitors, {@code administrator}: takes down at once, {@link DailyVoteMarks#report});
     * {@code missed}: the candidates that were not picked in their time instead of the coming ones; {@code morePast}: the long
     * list of past votes. What is closed is told only to its member and administrators. 404 while it is off.
     */
    public View view(Long userId, boolean administrator, int page, boolean missed, boolean morePast) {
        game.requireOn();
        var today = picker.current();
        var viewer = userId == null ? 0L : userId;
        var request = PageRequest.of(PageNavigation.index(page), CANDIDATES);
        var rows = missed ? candidates.missed(viewer, administrator, request) : candidates.waiting(viewer, administrator, request);
        int shown = morePast ? MORE_PAST : PAST;
        // One more than shown, to know whether there are more.
        var past = votes.findByVoteDateBeforeOrderByVoteDateDesc(today.getVoteDate(), Limit.of(shown + 1));
        var hung = new HashMap<Long, Long>();
        var hungIds = Stream.concat(Stream.of(today), past.stream()).map(DailyVote::getCandidateId).filter(Objects::nonNull).toList();
        if (!hungIds.isEmpty()) {
            candidates.authorsOf(hungIds).forEach(row -> hung.put((Long) row[0], (Long) row[1]));
        }
        var ids = new HashSet<>(hung.values());
        rows.forEach(candidate -> ids.add(candidate.getAuthorId()));
        var authors = names.authors(ids);
        Function<DailyVote, String> author = vote -> Optional.ofNullable(vote.getCandidateId()).map(hung::get)
                .map(id -> Author.of(authors, id).name()).orElse(null);
        Predicate<DailyVote> seen = vote -> !vote.isHidden() || administrator
                || vote.getCandidateId() != null && hung.get(vote.getCandidateId()).equals(viewer);
        var shownPhotos = photos(today, rows);
        return new View(new DailyVotePage(!seen.test(today) ? closed(today)
                : today(userId, administrator, today, hung.get(today.getCandidateId()), author.apply(today), shownPhotos),
                rows(userId, administrator, rows, authors, shownPhotos), past.stream().limit(shown).map(vote -> seen.test(vote) ? past(vote, author.apply(vote), administrator)
                : new DailyVotePage.Past(MONTH_DAY.format(vote.getVoteDate()), null, null, null, null, null, true, null)).toList(),
                !morePast && past.size() > shown, Stream.concat(rules().stream(), limits().stream()).toList(),
                administrator, administrator ? 0 : points.forReporting(), settings.reportDays(), photos.maxBytes(), missed),
                PageNavigation.of(rows.getNumber() + 1, rows.getTotalPages()));
    }

    /** The photos on the page by candidate; the one of a vote from the stock by {@code null}. */
    private Map<Long, List<DailyVotePhoto>> photos(DailyVote today, Page<DailyVoteCandidate> rows) {
        var ids = new HashSet<>(rows.map(DailyVoteCandidate::getId).toList());
        if (today.getCandidateId() != null) {
            ids.add(today.getCandidateId());
        }
        var found = new HashMap<Long, List<DailyVotePhoto>>();
        photos.shown(today, ids).forEach(photo -> found.computeIfAbsent(photo.getCandidateId(), id -> new ArrayList<>()).add(photo));
        return found;
    }

    /** A first, then B; {@code found}: {@code null} for none. */
    private List<DailyVotePage.Photo> photos(List<DailyVotePhoto> found, boolean hung) {
        if (found == null) {
            return List.of();
        }
        boolean pays = hung && points.forPhoto() > 0;
        return found.stream().sorted(Comparator.comparing(DailyVotePhoto::getSide)).map(photo -> new DailyVotePage.Photo(photo.getId(),
                photo.getSide(), photo.getImageWidth(), photo.getImageHeight(), pays && photo.isByAuthor())).toList();
    }

    /** To who may not see it: only the days it hangs. */
    private DailyVotePage.Today closed(DailyVote vote) {
        return new DailyVotePage.Today(vote.getId(), term(vote), null, null, 0, 0, null, null, null, List.of(), true);
    }

    private DailyVotePage.Today today(Long userId, boolean administrator, DailyVote vote, Long authorId, String author,
                                      Map<Long, List<DailyVotePhoto>> shownPhotos) {
        VoteChoice mine = userId == null ? null
                : ballots.findByVoteIdAndUserId(vote.getId(), userId).map(DailyVoteBallot::getChoice).orElse(null);
        Long reportable = userId == null || authorId == null || (authorId.equals(userId) || vote.isHidden()) && !administrator ? null : vote.getCandidateId();
        return new DailyVotePage.Today(vote.getId(), term(vote), vote.getChoiceA(), vote.getChoiceB(),
                vote.getVotesA(), vote.getVotesB(), mine, author, reportable, photos(shownPhotos.get(vote.getCandidateId()), true), vote.isHidden());
    }

    private List<DailyVotePage.Row> rows(Long userId, boolean administrator, Page<DailyVoteCandidate> found, Map<Long, Author> authors,
                                          Map<Long, List<DailyVotePhoto>> shownPhotos) {
        var ids = found.map(DailyVoteCandidate::getId).toList();
        Set<Long> recommended = userId == null || ids.isEmpty() ? Set.of() : marks.markedBy(userId, Kind.RECOMMEND, ids);
        int rank = found.getNumber() * CANDIDATES;
        var rows = new ArrayList<DailyVotePage.Row>();
        for (var candidate : found) {
            rank++;
            boolean waiting = candidate.isWaiting() && !candidate.isHidden();
            rows.add(new DailyVotePage.Row(candidate.getId(), waiting ? rank : 0, candidate.getChoiceA(), candidate.getChoiceB(),
                    candidate.getRecommends(), Author.of(authors, candidate.getAuthorId()).name(),
                    candidate.getAuthorId().equals(userId), recommended.contains(candidate.getId()),
                    waiting && rank == 1 && candidate.getRecommends() >= settings.minRecommends(),
                    photos(shownPhotos.get(candidate.getId()), false),
                    candidate.getAuthorId().equals(userId) && editable(candidate, administrator), candidate.getEdits(),
                    candidate.isHidden(), candidate.isWaiting() ? null : displayTime.formatDate(candidate.getCreatedAt()).substring("yyyy-".length())));
        }
        return rows;
    }

    /** To its member: one that was reported looks as if it could still be changed, and is refused then; an administrator may know. */
    private static boolean editable(DailyVoteCandidate candidate, boolean administrator) {
        return candidate.isEditable() || !administrator && candidate.isWaiting() && !candidate.isHidden() && candidate.getRecommends() == 0;
    }

    private static DailyVotePage.Past past(DailyVote vote, String author, boolean administrator) {
        int total = vote.getVotesA() + vote.getVotesB();
        VoteChoice winner = vote.getVotesA() == vote.getVotesB() ? null
                : vote.getVotesA() > vote.getVotesB() ? VoteChoice.A : VoteChoice.B;
        Integer percent = total == 0 ? null : (int) Math.round(100.0 * Math.max(vote.getVotesA(), vote.getVotesB()) / total);
        return new DailyVotePage.Past(MONTH_DAY.format(vote.getVoteDate()), vote.getChoiceA(), vote.getChoiceB(), winner, percent,
                author, vote.isHidden(), administrator && vote.isHidden() ? vote.getCandidateId() : null);
    }

    /** The days it hangs: "12월 28일 ~ 1월 3일". */
    private String term(DailyVote vote) {
        var first = vote.getVoteDate();
        var last = picker.lastDay(vote);
        return last.isAfter(first) ? day(first) + " ~ " + day(last) : day(first);
    }

    private static String day(LocalDate date) {
        return date.getMonthValue() + "월 " + date.getDayOfMonth() + "일";
    }

    /** How a vote goes and what it pays, in sentences, for the page and the point policy page. */
    List<String> rules() {
        var lines = new ArrayList<String>();
        lines.add(points.forVoting() > 0 ? "vs 1개에 한번 선택하면 " + points.forVoting() + "점을 받습니다."
                : "vs 1개에 한번 선택할 수 있습니다.");
        lines.add("추천을 " + settings.minRecommends() + "개 이상 받은 vs가 추천이 많거나 오래된 순서로 "
                + (settings.days() == 1 ? "매일" : settings.days() + "일마다") + " 밤 12시에 변경됩니다.");
        if (points.forPicked() > 0) {
            lines.add("내가 올린 vs가 선택되면, " + points.forPicked() + "포인트를 받습니다."
                    + (points.forPhoto() > 0 ? " 사진까지 올렸으면 " + (points.forPicked() + points.forPhoto()) + "포인트를 받습니다." : ""));
        } else if (points.forPhoto() > 0) {
            lines.add("사진까지 올린 내 vs가 선택되면, " + points.forPhoto() + "포인트를 받습니다.");
        }
        if (points.forRecommending() > 0) {
            lines.add("선택된 vs를 추천한 선착순 " + settings.recommenders() + "명은 " + points.forRecommending() + "점"
                    + (points.forLateRecommending() > 0 ? ", 나머지는 " + points.forLateRecommending() + "점" : "") + "을 받습니다.");
        } else if (points.forLateRecommending() > 0) {
            lines.add("선택된 vs를 추천한 회원은 " + points.forLateRecommending() + "점을 받습니다.");
        }
        return lines;
    }

    /** What a member may do with candidates, in sentences. How many reports close one is not told, so nobody aims for it. */
    private List<String> limits() {
        var lines = new ArrayList<String>();
        lines.add("vs는 " + DailyVoteWaits.BETWEEN.toDays() + "일에 하나만 올릴 수 있고, 추천을 받기 전까지 고칠 수 있습니다.");
        lines.add("추천은 하루에 " + settings.dailyRecommends() + "번까지 할 수 있습니다.");
        if (newMembers.days() > 0) {
            lines.add("가입하고 " + newMembers.days() + "일이 지나면 vs를 올리고 추천할 수 있습니다.");
        }
        lines.add(picker.waitingDays() + "일 동안 선택되지 못한 vs는 미진행으로 옮겨집니다.");
        lines.add("신고가 모인 vs는 비밀로 닫힙니다.");
        if (points.forReporting() > 0) {
            lines.add("신고하면 " + points.forReporting() + "점을 내고, " + settings.reportDays() + "일 안에 그 vs가 삭제되면 돌려받습니다.");
        }
        if (points.forPicked() > 0 || points.forPhoto() > 0 || points.forRecommending() > 0 || points.forLateRecommending() > 0) {
            lines.add("걸려 있는 vs가 신고로 삭제되면, 그 vs로 받은 포인트는 회수됩니다.");
        }
        return lines;
    }
}
