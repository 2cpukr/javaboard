package com.javaboard.service.giveaway;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.giveaway.Giveaway;
import com.javaboard.domain.giveaway.GiveawayMethod;
import com.javaboard.domain.giveaway.GiveawayRules;
import com.javaboard.domain.giveaway.GiveawayStatus;
import com.javaboard.dto.board.ArticleForm;
import com.javaboard.dto.common.MisleadingText;
import com.javaboard.dto.common.ShownValues;
import com.javaboard.dto.giveaway.GiveawayForm;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.giveaway.GiveawayEntryRepository;
import com.javaboard.repository.giveaway.GiveawayRepository;
import com.javaboard.service.board.ArticleDeletingEvent;
import com.javaboard.service.board.ArticleQueryService;
import com.javaboard.service.board.ArticleSavedEvent;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.board.PostPartEditTime;
import com.javaboard.service.point.PointSettings;
import com.javaboard.service.settings.DisplayTime;
import com.javaboard.service.settings.InputPeriods;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Making, changing and calling off a post's giveaway or ladder (추첨). It is made with the post only (user decision
 * 2026-12-29), on boards that allow it: {@link ArticleForm#getGiveaway} of a new post, in its transaction. Its author
 * changes it for a while ({@link PostPartEditTime}) and while nobody applied; afterwards its rules stay, and it may
 * only be called off before it is drawn. What first come applicants paid by then comes back ({@link GiveawayPoints}), also when the
 * post is deleted with the giveaway and its applications; after the draw nothing does (user decision 2026-12-19: the
 * items were given). Not audited: the giveaway, its applications and the point history are the record.
 */
@Service
public class GiveawayService {

    public static final Duration MAX_LENGTH = Duration.ofDays(366);
    public static final int MAX_RESULT_LENGTH = 20;

    private final GiveawayRepository giveaways;
    private final GiveawayEntryRepository entries;
    private final ArticleQueryService articles;
    private final InputPeriods periods;
    private final PointSettings points;
    private final GiveawaySettings settings;
    private final GiveawayDraw draw;
    private final PostPartEditTime editTime;
    private final DisplayTime displayTime;
    private final GiveawayPoints payments;

    public GiveawayService(GiveawayRepository giveaways, GiveawayEntryRepository entries, ArticleQueryService articles,
                           InputPeriods periods, PointSettings points, GiveawaySettings settings, GiveawayDraw draw,
                           PostPartEditTime editTime, DisplayTime displayTime, GiveawayPoints payments) {
        this.payments = payments;
        this.editTime = editTime;
        this.displayTime = displayTime;
        this.draw = draw;
        this.giveaways = giveaways;
        this.entries = entries;
        this.articles = articles;
        this.periods = periods;
        this.points = points;
        this.settings = settings;
    }

    /** A new post's giveaway; refused, the post is not written either. An edit's is not looked at. */
    @EventListener
    @Order(ArticleSavedEvent.AFTER_FIELDS)
    public void onArticleSaved(ArticleSavedEvent event) {
        var form = event.form().getGiveaway();
        if (!event.created() || form == null) {
            return;
        }
        requireAllowed(event.board()); // Said above the form, which has no place for a giveaway then.
        try {
            giveaways.save(new Giveaway(event.board().getId(), event.articleId(), event.memberId(),
                    rules(form, Instant.now())));
        } catch (BusinessException e) {
            // What is about no single box (the conditions) stands on one the form has.
            var field = "conditions".equals(e.getField()) ? "minJoinDays" : e.getField();
            throw new BusinessException(e.getStatus(), "giveaway." + field, e.getMessage());
        }
    }

    /** Refuses what a new post could not be written with, before it is (the giveaway's window on the post form). */
    public void check(Board board, GiveawayForm form) {
        requireAllowed(board);
        rules(form, Instant.now());
    }

    /** The giveaway these values would make, stored nowhere; refused as making it would be. */
    Giveaway unsaved(Board board, GiveawayForm form, Instant now) {
        return new Giveaway(board.getId(), null, null, rules(form, now));
    }

    private static void requireAllowed(Board board) {
        if (!board.allowsGiveaways()) {
            throw new BusinessException(HttpStatus.CONFLICT, "이 게시판은 추첨을 쓰지 않습니다.");
        }
    }

    /** The values the author may still change; refused once they may not. */
    @Transactional(readOnly = true)
    public GiveawayForm editing(Board board, Long articleId, Long memberId) {
        requireAuthor(board, articleId, memberId);
        var giveaway = giveaways.findByArticleId(articleId).orElseThrow(GiveawayService::missing);
        requireChangeable(giveaway);
        return stored(giveaway);
    }

    /** Changes every rule of a giveaway nobody applied for yet, its method too. */
    @Transactional
    public void edit(Board board, Long articleId, Long memberId, GiveawayForm form) {
        requireAuthor(board, articleId, memberId);
        var giveaway = giveaways.lockByArticleId(articleId).orElseThrow(GiveawayService::missing);
        requireChangeable(giveaway);
        if (ShownValues.changed(form.getShown(), stored(giveaway).mark())) {
            throw new BusinessException(HttpStatus.CONFLICT,
                    "그사이 다른 곳에서 바뀌어 저장하지 않았습니다. 글로 돌아가 다시 열면 지금 값이 보입니다.");
        }
        giveaway.change(rules(form, Instant.now()));
    }

    /** Whether its author may change it now ({@code applied}: whether anyone applied). */
    public boolean changeable(Giveaway giveaway, boolean applied, Instant now) {
        return giveaway.getStatus() == GiveawayStatus.OPEN && now.isBefore(giveaway.getEndsAt())
                && !editTime.over(giveaway.getCreatedAt(), applied, now);
    }

    private void requireChangeable(Giveaway giveaway) {
        if (!changeable(giveaway, entries.countByGiveawayId(giveaway.getId()) > 0, Instant.now())) {
            throw new BusinessException(HttpStatus.CONFLICT,
                    "신청한 회원이 있거나 고칠 수 있는 시간이 지나 수정할 수 없습니다. 취소만 할 수 있습니다.");
        }
    }

    private void requireAuthor(Board board, Long articleId, Long memberId) {
        BoardAccess.require(articles.head(board, articleId).isWrittenBy(memberId), "직접 만든 추첨만 수정할 수 있습니다.");
    }

    private static BusinessException missing() {
        return new BusinessException(HttpStatus.NOT_FOUND, "추첨을 찾을 수 없습니다.");
    }

    /** The giveaway as its form shows it; of a ladder only what the author wrote, not the misses added to it. */
    private GiveawayForm stored(Giveaway giveaway) {
        var form = new GiveawayForm();
        form.setMethod(giveaway.getMethod());
        form.setWinners(giveaway.getWinners());
        form.setStartsAt(displayTime.toInput(giveaway.getStartsAt()));
        form.setEndsAt(displayTime.toInput(giveaway.getEndsAt()));
        form.setCostPoints(giveaway.getCostPoints());
        form.setLadderResults(form.isLadder() ? String.join("\n", written(giveaway.ladderResultList())) : null);
        form.setMinJoinDays(giveaway.getMinJoinDays());
        form.setMinPoints(giveaway.getMinPoints());
        form.setMinArticles(giveaway.getMinArticles());
        form.setMinComments(giveaway.getMinComments());
        form.setShown(form.mark());
        return form;
    }

    private static List<String> written(List<String> results) {
        int end = results.size();
        while (end > 0 && results.get(end - 1).equals(GiveawayForm.MISS)) {
            end--;
        }
        return results.subList(0, end);
    }

    /**
     * Calls the giveaway off before its draw. It stays on the post, as it was with a mark that it was called off (user
     * decision 2026-12-30).
     */
    @Transactional
    public void cancel(Board board, Long articleId, Long memberId) {
        BoardAccess.require(articles.head(board, articleId).isWrittenBy(memberId), "직접 만든 추첨만 취소할 수 있습니다.");
        var giveaway = giveaways.lockByArticleId(articleId)
                .orElseThrow(GiveawayService::missing);
        if (giveaway.getStatus() != GiveawayStatus.OPEN) {
            throw new BusinessException(HttpStatus.CONFLICT, giveaway.getStatus() == GiveawayStatus.DRAWN
                    ? "당첨자가 정해진 추첨은 취소할 수 없습니다." : "이미 취소한 추첨입니다.");
        }
        draw.callOff(giveaway);
    }

    /** A deleted post takes its giveaway and applications; what was paid for one not drawn yet comes back. */
    @EventListener
    public void onArticleDeleting(ArticleDeletingEvent event) {
        giveaways.findByArticleId(event.articleId()).ifPresent(giveaway -> {
            if (giveaway.getStatus() == GiveawayStatus.OPEN) {
                payments.refund(giveaway, entries.findByGiveawayIdOrderByIdAsc(giveaway.getId()));
                entries.flush();
            }
            entries.deleteByGiveaway(giveaway.getId());
            giveaways.delete(giveaway);
            giveaways.flush();
        });
    }

    private GiveawayRules rules(GiveawayForm form, Instant now) {
        if (!form.hasCondition()) {
            throw new BusinessException(HttpStatus.CONFLICT, "conditions",
                    "신청 조건(가입 일수, 포인트, 게시글 수, 댓글 수)을 하나 이상 정하세요.");
        }
        var period = periods.fromNow(form.getStartsAt(), form.getEndsAt(), now, "끝나는 일시");
        var start = period.startsAt();
        var end = period.endsAt();
        if (end.isAfter(start.plus(MAX_LENGTH))) {
            throw new BusinessException(HttpStatus.CONFLICT, "endsAt", "추첨 기간은 1년을 넘을 수 없습니다.");
        }
        long cost = form.getCostPoints() == null ? 0 : form.getCostPoints();
        if (cost > 0 && !points.enabled()) {
            throw new BusinessException(HttpStatus.CONFLICT, "costPoints", "포인트를 쓰지 않는 사이트라 차감 포인트를 넣을 수 없습니다.");
        }
        if (cost > settings.maxCost()) {
            throw new BusinessException(HttpStatus.CONFLICT, "costPoints",
                    "차감 포인트는 " + settings.maxCost() + "점 이하로 입력하세요.");
        }
        if (form.getMinPoints() != null && !points.enabled()) {
            throw new BusinessException(HttpStatus.CONFLICT, "minPoints", "포인트를 쓰지 않는 사이트라 포인트 조건을 넣을 수 없습니다.");
        }
        if (form.getMethod() == GiveawayMethod.LADDER) {
            if (cost > 0) {
                throw new BusinessException(HttpStatus.CONFLICT, "costPoints", "사다리는 포인트를 쓰지 않습니다. 차감 포인트를 비우세요.");
            }
            var results = ladderResults(form.getWinners(), form.getLadderResults());
            return new GiveawayRules(GiveawayMethod.LADDER, results.size(), start, end, 0, 0, form.getMinJoinDays(),
                    form.getMinPoints(), form.getMinArticles(), form.getMinComments(), String.join("\n", results));
        }
        return new GiveawayRules(form.getMethod(), form.getWinners(), start, end, cost, settings.loserFee(cost),
                form.getMinJoinDays(), form.getMinPoints(), form.getMinArticles(), form.getMinComments(), null);
    }

    /** A ladder's results, one for each entrant: the author's, one per line of plain text, then misses. */
    static List<String> ladderResults(int entrants, String text) {
        if (entrants < GiveawayForm.MIN_LANES || entrants > GiveawayForm.MAX_LANES) {
            throw new BusinessException(HttpStatus.CONFLICT, "winners", "사다리 인원은 "
                    + GiveawayForm.MIN_LANES + "~" + GiveawayForm.MAX_LANES + "명으로 입력하세요.");
        }
        var results = new ArrayList<>(text == null ? List.<String>of()
                : text.lines().map(String::strip).filter(line -> !line.isEmpty()).toList());
        if (results.isEmpty()) {
            throw new BusinessException(HttpStatus.CONFLICT, "ladderResults", "사다리 결과를 하나 이상 쓰세요.");
        }
        if (results.size() > entrants) {
            throw new BusinessException(HttpStatus.CONFLICT, "ladderResults", "사다리 결과가 " + results.size()
                    + "개로 인원(" + entrants + "명)보다 많습니다. 인원을 늘리거나 결과를 줄이세요.");
        }
        if (results.stream().anyMatch(result -> result.codePointCount(0, result.length()) > MAX_RESULT_LENGTH
                || result.chars().anyMatch(Character::isISOControl))) {
            throw new BusinessException(HttpStatus.CONFLICT, "ladderResults",
                    "사다리 결과는 한 줄에 " + MAX_RESULT_LENGTH + "자까지 쓰세요.");
        }
        var misleading = MisleadingText.refusal(String.join("\n", results));
        if (misleading != null) {
            throw new BusinessException(HttpStatus.CONFLICT, "ladderResults", misleading);
        }
        while (results.size() < entrants) {
            results.add(GiveawayForm.MISS);
        }
        return results;
    }
}
