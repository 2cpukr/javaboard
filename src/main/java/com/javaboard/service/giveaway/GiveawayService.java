package com.javaboard.service.giveaway;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.giveaway.Giveaway;
import com.javaboard.domain.giveaway.GiveawayRules;
import com.javaboard.domain.giveaway.GiveawayStatus;
import com.javaboard.dto.giveaway.GiveawayForm;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.giveaway.GiveawayEntryRepository;
import com.javaboard.repository.giveaway.GiveawayRepository;
import com.javaboard.service.board.ArticleDeletingEvent;
import com.javaboard.service.board.ArticleQueryService;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.point.PointSettings;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;

/**
 * Making and calling off a post's giveaway (나눔). Only the post's author makes one, on boards that allow it, one per
 * post; its rules never change afterwards. The author calls it off (and may make a new one when nobody applied) only
 * before it is drawn; nothing was charged yet, since points move only at the draw. Deleting the post deletes the
 * giveaway with its applications and refunds nothing (user decision 2026-12-19: after the draw the items were given).
 * Not audited: the giveaway, its applications and the point history are the record.
 */
@Service
public class GiveawayService {

    public static final Duration MAX_LENGTH = Duration.ofDays(366);

    private final GiveawayRepository giveaways;
    private final GiveawayEntryRepository entries;
    private final ArticleQueryService articles;
    private final DisplayTime displayTime;
    private final PointSettings points;
    private final GiveawaySettings settings;

    public GiveawayService(GiveawayRepository giveaways, GiveawayEntryRepository entries, ArticleQueryService articles,
                           DisplayTime displayTime, PointSettings points, GiveawaySettings settings) {
        this.giveaways = giveaways;
        this.entries = entries;
        this.articles = articles;
        this.displayTime = displayTime;
        this.points = points;
        this.settings = settings;
    }

    @Transactional
    public void create(Board board, Long articleId, Long memberId, GiveawayForm form) {
        requireNew(board, articleId, memberId);
        giveaways.saveAndFlush(new Giveaway(board.getId(), articleId, memberId, rules(form, Instant.now())));
    }

    /** Whether the member may make a giveaway on the post (also the form page). */
    @Transactional(readOnly = true)
    public void requireNew(Board board, Long articleId, Long memberId) {
        if (!board.allowsGiveaways()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "이 게시판은 나눔 신청을 쓰지 않습니다.");
        }
        BoardAccess.require(articles.find(board, articleId).isWrittenBy(memberId), "직접 쓴 글에만 나눔을 만들 수 있습니다.");
        if (giveaways.existsByArticleId(articleId)) {
            throw new BusinessException(HttpStatus.CONFLICT, "이 글에는 이미 나눔이 있습니다.");
        }
    }

    /**
     * Calls the giveaway off before its draw. With no applications it is deleted (a new one may be made); otherwise it
     * stays as called off and its applications go.
     */
    @Transactional
    public void cancel(Board board, Long articleId, Long memberId) {
        BoardAccess.require(articles.find(board, articleId).isWrittenBy(memberId), "직접 만든 나눔만 취소할 수 있습니다.");
        var giveaway = giveaways.lockByArticleId(articleId)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "나눔을 찾을 수 없습니다."));
        if (giveaway.getStatus() != GiveawayStatus.OPEN) {
            throw new BusinessException(HttpStatus.CONFLICT, giveaway.getStatus() == GiveawayStatus.DRAWN
                    ? "당첨자가 정해진 나눔은 취소할 수 없습니다." : "이미 취소한 나눔입니다.");
        }
        if (entries.countByGiveawayId(giveaway.getId()) == 0) {
            giveaways.delete(giveaway);
            return;
        }
        entries.deleteByGiveaway(giveaway.getId());
        giveaway.cancel();
    }

    /** A deleted post takes its giveaway and applications; nothing is refunded. */
    @EventListener
    public void onArticleDeleting(ArticleDeletingEvent event) {
        giveaways.findByArticleId(event.articleId()).ifPresent(giveaway -> {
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
        var start = form.getStartsAt() == null || form.getStartsAt().isBlank() ? now
                : displayTime.fromInput(form.getStartsAt()).orElseThrow(() ->
                        new BusinessException(HttpStatus.CONFLICT, "startsAt", "시작 일시를 올바르게 입력하세요."));
        if (start.isBefore(now)) {
            start = now;
        }
        var end = displayTime.fromInput(form.getEndsAt()).orElseThrow(() ->
                new BusinessException(HttpStatus.CONFLICT, "endsAt", "끝나는 일시를 입력하세요."));
        if (!end.isAfter(start)) {
            throw new BusinessException(HttpStatus.CONFLICT, "endsAt", "끝나는 일시는 시작 일시(비우면 지금) 이후여야 합니다.");
        }
        if (end.isAfter(start.plus(MAX_LENGTH))) {
            throw new BusinessException(HttpStatus.CONFLICT, "endsAt", "나눔 기간은 1년을 넘을 수 없습니다.");
        }
        long cost = form.getCostPoints() == null ? 0 : form.getCostPoints();
        if (cost > 0 && !points.enabled()) {
            throw new BusinessException(HttpStatus.CONFLICT, "costPoints", "포인트를 쓰지 않는 사이트라 차감 포인트를 넣을 수 없습니다.");
        }
        if (form.getMinPoints() != null && !points.enabled()) {
            throw new BusinessException(HttpStatus.CONFLICT, "minPoints", "포인트를 쓰지 않는 사이트라 포인트 조건을 넣을 수 없습니다.");
        }
        return new GiveawayRules(form.getMethod(), form.getWinners(), start, end, cost, settings.loserFee(cost),
                form.getMinJoinDays(), form.getMinPoints(), form.getMinArticles(), form.getMinComments());
    }
}
