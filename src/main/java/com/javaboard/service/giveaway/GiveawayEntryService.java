package com.javaboard.service.giveaway;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.giveaway.Giveaway;
import com.javaboard.domain.giveaway.GiveawayEntry;
import com.javaboard.domain.giveaway.GiveawayMethod;
import com.javaboard.dto.board.BoardPermissions;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.giveaway.GiveawayEntryRepository;
import com.javaboard.repository.giveaway.GiveawayRepository;
import com.javaboard.service.board.ArticleQueryService;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.member.level.MemberLevelGuard;
import com.javaboard.service.message.MessageBlockService;
import com.javaboard.service.point.PointSettings;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

/**
 * Applying to a post's giveaway and withdrawing while it takes applications. A signed-in member who may read the post
 * applies once, unless they wrote it, its author blocked them, or they miss one of its conditions
 * ({@link GiveawayEligibility}). The giveaway's row is locked, so a first-come giveaway or a ladder is drawn by the
 * application that fills it and never takes one more.
 */
@Service
public class GiveawayEntryService {

    public static final String ALREADY_APPLIED = "이미 신청했습니다.";

    private final GiveawayRepository giveaways;
    private final GiveawayEntryRepository entries;
    private final ArticleQueryService articles;
    private final MemberLevelGuard levels;
    private final MessageBlockService blocks;
    private final GiveawayEligibility eligibility;
    private final GiveawayPoints payments;
    private final GiveawayDraw draw;
    private final PointSettings points;

    public GiveawayEntryService(GiveawayRepository giveaways, GiveawayEntryRepository entries,
                                ArticleQueryService articles, MemberLevelGuard levels, MessageBlockService blocks,
                                GiveawayEligibility eligibility, GiveawayPoints payments, GiveawayDraw draw, PointSettings points) {
        this.giveaways = giveaways;
        this.entries = entries;
        this.articles = articles;
        this.levels = levels;
        this.blocks = blocks;
        this.eligibility = eligibility;
        this.payments = payments;
        this.draw = draw;
        this.points = points;
    }

    /**
     * Records the application; returns what to tell the member.
     *
     * @param lane on a ladder the lane (0-based) the member starts from, {@code null} for any free one (an app from
     *             before lanes were chosen); unused by the other methods
     */
    @Transactional
    public String apply(Board board, Long articleId, Long memberId, Integer lane, BoardPermissions permissions) {
        var giveaway = taking(board, articleId, memberId, permissions);
        if (giveaway.getAuthorId().equals(memberId)) {
            throw new BusinessException(HttpStatus.CONFLICT, "내 추첨에는 신청할 수 없습니다.");
        }
        if (entries.findByGiveawayIdAndUserId(giveaway.getId(), memberId).isPresent()) {
            throw new BusinessException(HttpStatus.CONFLICT, ALREADY_APPLIED);
        }
        if (!giveaways.isOffered(giveaway)) {
            throw new BusinessException(HttpStatus.CONFLICT, "글쓴이가 없는 추첨이라 신청할 수 없습니다.");
        }
        if (blocks.hasBlocked(giveaway.getAuthorId(), memberId)) {
            throw new BusinessException(HttpStatus.CONFLICT, "이 추첨에는 신청할 수 없습니다.");
        }
        eligibility.refusal(giveaway, memberId, points.enabled()).ifPresent(reason -> {
            throw new BusinessException(HttpStatus.CONFLICT, reason);
        });
        var entry = new GiveawayEntry(giveaway.getId(), memberId);
        if (giveaway.getMethod() == GiveawayMethod.LADDER) {
            entry.startAt(freeLane(giveaway, lane));
        }
        payments.charge(giveaway, entry);
        entries.saveAndFlush(entry);
        if (giveaway.getMethod().drawnWhenFull()
                && entries.countActive(giveaway.getId()) >= giveaway.getWinners()) {
            draw.draw(giveaway, Instant.now());
            if (giveaway.getMethod() == GiveawayMethod.LADDER) {
                return "신청했습니다. 자리가 다 차서 사다리를 탔습니다!";
            }
            return draw.won(giveaway.getId(), memberId) ? "신청했습니다. 당첨되었습니다!" : "신청했습니다.";
        }
        return "신청했습니다.";
    }

    /**
     * The lane as asked, if nobody holds it, or any free one. The giveaway's row is locked, so two never get the same.
     * Who withdrew or was blocked holds none: their lane is taken from them, and should they come back before the draw
     * they get one of those left.
     */
    private Integer freeLane(Giveaway giveaway, Integer lane) {
        int lanes = giveaway.ladderResultList().size();
        var entrants = entries.findActive(giveaway.getId());
        if (lane == null) {
            lane = draw.freeLanes(entrants, lanes).poll();
        } else if (lane < 0 || lane >= lanes) {
            throw new BusinessException(HttpStatus.CONFLICT, "없는 자리입니다. 다시 고르세요.");
        } else {
            final Integer wanted = lane;
            if (entrants.stream().anyMatch(entry -> wanted.equals(entry.getLadderLane()))) {
                throw new BusinessException(HttpStatus.CONFLICT, "다른 회원이 먼저 고른 자리입니다. 다른 자리를 고르세요.");
            }
        }
        if (lane != null) {
            entries.findByGiveawayIdAndLadderLane(giveaway.getId(), lane).forEach(gone -> gone.startAt(null));
        }
        return lane;
    }

    /** Withdraws the member's application while the giveaway takes applications. */
    @Transactional
    public String withdraw(Board board, Long articleId, Long memberId, BoardPermissions permissions) {
        var giveaway = taking(board, articleId, memberId, permissions);
        var entry = entries.findByGiveawayIdAndUserId(giveaway.getId(), memberId)
                .orElseThrow(() -> new BusinessException(HttpStatus.CONFLICT, "신청하지 않은 추첨입니다."));
        payments.refund(giveaway, List.of(entry));
        entries.delete(entry);
        return "신청을 취소했습니다.";
    }

    /** The post's giveaway, locked, while it takes applications. */
    private Giveaway taking(Board board, Long articleId, Long memberId, BoardPermissions permissions) {
        BoardAccess.require(permissions.read(), "이 게시판의 글을 볼 권한이 없습니다.");
        levels.requireMember(memberId);
        articles.findVisible(board, articleId, memberId, permissions.manage());
        var giveaway = giveaways.lockByArticleId(articleId)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "추첨을 찾을 수 없습니다."));
        var now = Instant.now();
        if (!giveaway.takesApplications(now)) {
            throw new BusinessException(HttpStatus.CONFLICT, now.isBefore(giveaway.getStartsAt())
                    ? "아직 신청을 받지 않습니다." : "신청이 끝난 추첨입니다.");
        }
        return giveaway;
    }
}
