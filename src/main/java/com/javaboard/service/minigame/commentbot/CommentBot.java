package com.javaboard.service.minigame.commentbot;

import com.javaboard.domain.point.PointReason;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.service.board.ArticleDeletingEvent;
import com.javaboard.service.board.ArticleSavedEvent;
import com.javaboard.service.board.CommentService;
import com.javaboard.domain.board.ListScope;
import com.javaboard.service.minigame.MiniGamePlays;
import com.javaboard.service.point.PointChange;
import com.javaboard.service.point.PointLedger;
import com.javaboard.service.point.PointSettings;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

import java.security.SecureRandom;
import java.util.random.RandomGenerator;

/**
 * The comment bot: once a member's new post is saved, with the administrator's chance it writes a congratulating
 * comment as the bot member and gives the author random points between the smallest and largest, at most so many
 * times a member a day ({@link MiniGamePlays}). It runs after the post's transaction in its own, so it never holds
 * up or undoes a post. Its comment is another member's, so the author cannot delete the post to write it again; if
 * the post goes anyway (once the bot's comment is gone) the points go back with it. Off unless the administrator turns it on, with points on and a bot member set.
 */
@Component
public class CommentBot {

    public static final String GAME = "comment-bot";

    private static final Logger log = LoggerFactory.getLogger(CommentBot.class);

    private final CommentBotSettings settings;
    private final PointSettings points;
    private final PointLedger ledger;
    private final UserRepository users;
    private final MiniGamePlays plays;
    private final CommentService comments;
    private final TransactionTemplate transaction;
    private final RandomGenerator random = new SecureRandom();

    public CommentBot(CommentBotSettings settings, PointSettings points, PointLedger ledger, UserRepository users,
                      MiniGamePlays plays, CommentService comments, PlatformTransactionManager transactions) {
        this.settings = settings;
        this.points = points;
        this.ledger = ledger;
        this.users = users;
        this.plays = plays;
        this.comments = comments;
        this.transaction = new TransactionTemplate(transactions);
        this.transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @TransactionalEventListener
    public void onArticleSaved(ArticleSavedEvent event) {
        if (!event.created() || event.memberId() == null || !settings.enabled() || !points.enabled()
                || event.board().getListScope() != ListScope.ALL || !settings.visits(event.board().getCode())
                || random.nextInt(100) >= settings.percent()) {
            return;
        }
        try {
            transaction.executeWithoutResult(status -> visit(event));
        } catch (RuntimeException e) {
            log.warn("Comment bot skipped post {}: {}", event.articleId(), e.getMessage());
        }
    }

    private void visit(ArticleSavedEvent event) {
        var botId = users.findIdByUsername(settings.member()).orElse(null);
        Long authorId = event.memberId();
        if (botId == null || botId.equals(authorId) || plays.left(authorId, GAME, settings.daily()) == 0) {
            return;
        }
        plays.take(authorId, GAME, settings.daily());
        long given = random.nextLong(settings.minPoints(), settings.maxPoints() + 1L);
        var boardId = event.board().getId();
        if (ledger.apply(PointChange.once(authorId, given, PointReason.COMMENT_BOT, String.valueOf(event.articleId()),
                boardId)).isPresent()) {
            comments.writeBySite(event.board(), event.articleId(), botId, settings.message(given));
        }
    }

    /** The author deleting the post gives back what the bot gave for it, in the deletion's transaction. */
    @EventListener
    public void onArticleDeleting(ArticleDeletingEvent event) {
        if (event.byAuthor() && event.memberId() != null) {
            ledger.takeBack(event.memberId(), PointReason.COMMENT_BOT, String.valueOf(event.articleId()), event.boardId());
        }
    }
}
