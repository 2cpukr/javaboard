package com.javaboard.service.minigame.commentbot;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.ListScope;
import com.javaboard.domain.point.PointReason;
import com.javaboard.repository.common.NewTransaction;
import com.javaboard.service.member.MemberRecords;
import com.javaboard.service.board.ArticleDeletingEvent;
import com.javaboard.service.board.ArticleSavedEvent;
import com.javaboard.service.board.comment.CommentService;
import com.javaboard.service.board.skin.BoardSkin;
import com.javaboard.service.board.skin.BoardSkins;
import com.javaboard.service.minigame.MiniGamePlays;
import com.javaboard.service.point.PointChange;
import com.javaboard.service.point.PointLedger;
import com.javaboard.service.point.PointSettings;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.security.SecureRandom;
import java.util.random.RandomGenerator;

/**
 * The comment bot: once a member's new post is saved, with the administrator's chance it writes a congratulating
 * comment as the bot member and gives the author random points between the smallest and largest, at most so many
 * times a member a day ({@link MiniGamePlays}). It runs after the post's transaction in its own, so it never holds
 * up or undoes a post. Its comment is another member's, so the author cannot delete the post to write it again; if
 * the post goes anyway (once the bot's comment is gone) the points go back with it. It stays away from boards whose
 * skin takes no comments of the site's own ({@link BoardSkin#siteComments}: Q&A, 한줄). Off unless the administrator
 * turns it on, with points on and a bot member set.
 */
@Component
public class CommentBot {

    public static final String GAME = "comment-bot";

    private static final Logger log = LoggerFactory.getLogger(CommentBot.class);

    private final CommentBotSettings settings;
    private final PointSettings points;
    private final PointLedger ledger;
    private final MemberRecords users;
    private final MiniGamePlays plays;
    private final CommentService comments;
    private final NewTransaction transaction;
    private final BoardSkins skins;
    private final RandomGenerator random = new SecureRandom();

    public CommentBot(CommentBotSettings settings, PointSettings points, PointLedger ledger, MemberRecords users,
                      MiniGamePlays plays, CommentService comments, NewTransaction transaction, BoardSkins skins) {
        this.settings = settings;
        this.points = points;
        this.ledger = ledger;
        this.users = users;
        this.plays = plays;
        this.comments = comments;
        this.transaction = transaction;
        this.skins = skins;
    }

    @TransactionalEventListener
    public void onArticleSaved(ArticleSavedEvent event) {
        if (!event.created() || event.memberId() == null || !settings.enabled() || !points.enabled()
                || !visits(event.board())
                || random.nextInt(100) >= settings.percent()) {
            return;
        }
        try {
            transaction.run(() -> visit(event));
        } catch (RuntimeException e) {
            log.warn("Comment bot skipped post {}: {}", event.articleId(), e.getMessage());
        }
    }

    /** A board whose posts everyone sees, where a comment of the site's own does no harm, among the boards named. */
    private boolean visits(Board board) {
        return board.getListScope() == ListScope.ALL && skins.of(board.getSkin()).siteComments()
                && settings.visits(board.getCode());
    }

    private void visit(ArticleSavedEvent event) {
        var botId = users.idOfUsername(settings.member()).orElse(null);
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
