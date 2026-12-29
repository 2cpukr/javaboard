package com.javaboard.service.poll;

import com.javaboard.domain.notification.NotificationType;
import com.javaboard.domain.poll.Poll;
import com.javaboard.repository.poll.PollRepository;
import com.javaboard.service.board.BoardDirectory;
import com.javaboard.service.notification.NotificationService;
import com.javaboard.service.system.JobLabel;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

/**
 * Tells a poll's author that it reached its end ({@link NotificationType#POLL_CLOSED}, leading to the post), once per
 * close, by a job every minute ({@code javaboard.poll.close-notice-cron}), each poll in its own transaction. Voters are
 * not told, nor the author of a poll they closed by hand. A poll that closed more than {@value #CATCH_UP_DAYS} days
 * before (the server was off) is not told.
 */
@Component
public class PollCloseNotices {

    static final int CATCH_UP_DAYS = 3;
    static final int BATCH = 50;
    private static final Logger log = LoggerFactory.getLogger(PollCloseNotices.class);

    private final PollRepository polls;
    private final NotificationService notifications;
    private final BoardDirectory boards;
    private final EntityManager entityManager;
    private final TransactionTemplate transactions;

    public PollCloseNotices(PollRepository polls, NotificationService notifications,
                            BoardDirectory boards, EntityManager entityManager, TransactionTemplate transactions) {
        this.polls = polls;
        this.notifications = notifications;
        this.boards = boards;
        this.entityManager = entityManager;
        this.transactions = transactions;
    }

    @Scheduled(cron = "${javaboard.poll.close-notice-cron:15 * * * * *}")
    @JobLabel(value = "투표 마감 알림", frequent = true)
    public void noticeClosed() {
        var now = Instant.now();
        for (var id : polls.findCloseUnnoticed(now.minus(Duration.ofDays(CATCH_UP_DAYS)), now, PageRequest.of(0, BATCH))) {
            try {
                // Locked: when two servers run the job at once, the second waits and finds the poll noticed.
                transactions.executeWithoutResult(status -> Optional.ofNullable(
                                entityManager.find(Poll.class, id, LockModeType.PESSIMISTIC_WRITE))
                        .filter(poll -> !poll.isCloseNoticed() && poll.isClosed(Instant.now()))
                        .ifPresent(this::notice));
            } catch (RuntimeException e) {
                log.warn("The close of poll {} could not be notified: {}", id, e.toString());
            }
        }
    }

    /** Tells the author; in the caller's transaction. */
    void notice(Poll poll) {
        poll.markCloseNoticed();
        var code = boards.byId(poll.getBoardId()).map(board -> board.code()).orElse(null);
        if (code == null) {
            return;
        }
        entityManager.createQuery("select a.author.id from Article a where a.id = :id", Long.class)
                .setParameter("id", poll.getArticleId()).getResultStream().findFirst()
                .ifPresent(authorId -> notifications.notify(authorId, NotificationType.POLL_CLOSED, null,
                        poll.getArticleId(), "/boards/" + code + "/" + poll.getArticleId() + "#poll", poll.getTitle()));
    }
}
