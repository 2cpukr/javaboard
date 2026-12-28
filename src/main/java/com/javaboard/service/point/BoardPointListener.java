package com.javaboard.service.point;

import com.javaboard.domain.point.PointReason;
import com.javaboard.dto.point.BoardPointRules;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.board.ArticleDeletingEvent;
import com.javaboard.service.board.ArticleOpeningEvent;
import com.javaboard.service.board.ArticleSavedEvent;
import com.javaboard.service.board.OpeningCharge;
import com.javaboard.service.board.comment.CommentDeletingEvent;
import com.javaboard.service.board.comment.CommentQueryService;
import com.javaboard.service.board.comment.CommentWrittenEvent;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Board points, in the board's transaction (a refusal undoes the action): writing a post or a comment (refused when
 * the member cannot pay a negative score; a comment on a post older than {@link PointSettings#commentArticleDays()}
 * earns nothing, though a negative score is still charged), reading a post once per member (a negative score refused to visitors and
 * to members who cannot pay; the author, board managers and administrators read free, as does a reader who sees the
 * post covered), and authors deleting their own
 * post or comment: what writing gave is taken back (with their own comments under a deleted post) and the deletion's
 * score applies. A {@link WritePointRule} may set another score for writing some posts. A board manager deleting someone else's takes nothing. Off with the point system or the board's points.
 */
@Component
public class BoardPointListener implements OpeningCharge {

    private final PointLedger ledger;
    private final PointSettings settings;
    private final BoardPointSettingsService boards;
    private final CommentQueryService comments;
    private final List<WritePointRule> writeRules;

    public BoardPointListener(PointLedger ledger, PointSettings settings, BoardPointSettingsService boards,
                              CommentQueryService comments, List<WritePointRule> writeRules) {
        this.writeRules = writeRules;
        this.ledger = ledger;
        this.settings = settings;
        this.boards = boards;
        this.comments = comments;
    }

    @EventListener
    public void onArticleSaved(ArticleSavedEvent event) {
        if (event.created() && event.memberId() != null) {
            active(event.board().getId()).ifPresent(rules -> ledger.apply(PointChange.once(event.memberId(),
                    writePoints(event, rules.write()), PointReason.ARTICLE_WRITE, String.valueOf(event.articleId()), event.board().getId())
                    .payable()));
        }
    }

    private int writePoints(ArticleSavedEvent event, int write) {
        return writeRules.stream().map(rule -> rule.points(event.board(), event.form(), write))
                .filter(OptionalInt::isPresent).mapToInt(OptionalInt::getAsInt).findFirst().orElse(write);
    }

    @EventListener
    public void onCommentWritten(CommentWrittenEvent event) {
        active(event.boardId())
                .filter(rules -> rules.comment() < 0 || !settings.tooOldToEarnByComment(event.articleCreatedAt()))
                .ifPresent(rules -> ledger.apply(PointChange.once(event.authorId(), rules.comment(),
                        PointReason.COMMENT_WRITE, String.valueOf(event.commentId()), event.boardId()).payable()));
    }

    /** Whether reading a post of the board takes or gives points. */
    @Override
    public boolean chargesOn(Long boardId) {
        return active(boardId).filter(rules -> rules.read() != 0).isPresent();
    }

    @Override
    public long price(Long boardId, Long articleId, Long readerId) {
        if (readerId == null) {
            return 0;
        }
        return active(boardId).filter(rules -> rules.read() < 0)
                .filter(rules -> !ledger.had(readerId, PointReason.ARTICLE_READ, String.valueOf(articleId)))
                .map(rules -> -(long) rules.read()).orElse(0L);
    }

    @Override
    public Set<Long> closedToVisitors() {
        return !settings.enabled() ? Set.of() : boards.allRules().entrySet().stream()
                .filter(rules -> rules.getValue().enabled() && rules.getValue().read() < 0)
                .map(Map.Entry::getKey).collect(Collectors.toSet());
    }

    @EventListener
    public void onArticleOpening(ArticleOpeningEvent event) {
        if (event.exempt()) {
            return;
        }
        active(event.boardId()).filter(rules -> rules.read() != 0).ifPresent(rules -> {
            if (event.readerId() == null) {
                if (rules.read() < 0) {
                    throw new BusinessException(HttpStatus.FORBIDDEN, "로그인한 회원만 이 글을 볼 수 있습니다.");
                }
                return;
            }
            ledger.apply(PointChange.once(event.readerId(), rules.read(), PointReason.ARTICLE_READ,
                    String.valueOf(event.articleId()), event.boardId()).payable());
        });
    }

    @EventListener
    public void onArticleDeleting(ArticleDeletingEvent event) {
        if (!event.byAuthor() || !settings.enabled()) {
            return;
        }
        var articleId = String.valueOf(event.articleId());
        ledger.takeBack(event.memberId(), PointReason.ARTICLE_WRITE, articleId, event.boardId());
        for (var commentId : comments.idsWrittenBy(event.boardId(), event.articleId(), event.memberId())) {
            ledger.takeBack(event.memberId(), PointReason.COMMENT_WRITE, String.valueOf(commentId), event.boardId());
        }
        rulesOf(event.boardId()).ifPresent(rules -> ledger.apply(PointChange.once(event.memberId(),
                rules.articleDelete(), PointReason.ARTICLE_DELETE, articleId, event.boardId())));
    }

    @EventListener
    public void onCommentDeleting(CommentDeletingEvent event) {
        if (!event.byAuthor() || event.authorId() == null || !settings.enabled()) {
            return;
        }
        var commentId = String.valueOf(event.commentId());
        ledger.takeBack(event.authorId(), PointReason.COMMENT_WRITE, commentId, event.boardId());
        rulesOf(event.boardId()).ifPresent(rules -> ledger.apply(PointChange.once(event.authorId(),
                rules.commentDelete(), PointReason.COMMENT_DELETE, commentId, event.boardId())));
    }

    /** The board's rules while the point system and the board's points are on. */
    private Optional<BoardPointRules> active(Long boardId) {
        return settings.enabled() ? rulesOf(boardId) : Optional.empty();
    }

    private Optional<BoardPointRules> rulesOf(Long boardId) {
        return Optional.of(boards.rules(boardId)).filter(BoardPointRules::enabled);
    }
}
