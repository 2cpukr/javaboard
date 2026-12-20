package com.javaboard.service.poll;

import com.javaboard.domain.notification.NotificationType;
import com.javaboard.domain.poll.Poll;
import com.javaboard.repository.poll.PollRepository;
import com.javaboard.repository.poll.PollVoteRepository;
import com.javaboard.service.board.BoardDirectory;
import com.javaboard.service.notification.NotificationService;
import com.javaboard.service.system.JobLabel;
import jakarta.persistence.EntityManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashSet;

/**
 * Tells a poll's author and voters that it closed ({@link NotificationType#POLL_CLOSED}, leading to the post), once
 * per close: right away when the author closes it by hand (the author is not told what they did), otherwise by a job
 * every minute ({@code javaboard.poll.close-notice-cron}) for polls that reached their end, each in its own
 * transaction. A poll that closed more than {@value #CATCH_UP_DAYS} days before (the server was off) is not told.
 */
@Component
public class PollCloseNotices {

    static final int CATCH_UP_DAYS = 3;
    static final int BATCH = 50;
    private static final Logger log = LoggerFactory.getLogger(PollCloseNotices.class);

    private final PollRepository polls;
    private final PollVoteRepository votes;
    private final NotificationService notifications;
    private final BoardDirectory boards;
    private final EntityManager entityManager;
    private final TransactionTemplate transactions;

    public PollCloseNotices(PollRepository polls, PollVoteRepository votes, NotificationService notifications,
                            BoardDirectory boards, EntityManager entityManager, TransactionTemplate transactions) {
        this.polls = polls;
        this.votes = votes;
        this.notifications = notifications;
        this.boards = boards;
        this.entityManager = entityManager;
        this.transactions = transactions;
    }

    @Scheduled(cron = "${javaboard.poll.close-notice-cron:15 * * * * *}")
    @JobLabel("투표 마감 알림")
    public void noticeClosed() {
        var now = Instant.now();
        for (var id : polls.findCloseUnnoticed(now.minus(Duration.ofDays(CATCH_UP_DAYS)), now, PageRequest.of(0, BATCH))) {
            try {
                transactions.executeWithoutResult(status -> polls.findById(id)
                        .filter(poll -> !poll.isCloseNoticed() && poll.isClosed(Instant.now()))
                        .ifPresent(poll -> notice(poll, null)));
            } catch (RuntimeException e) {
                log.warn("The close of poll {} could not be notified: {}", id, e.toString());
            }
        }
    }

    /** Tells the author and voters, except {@code closerId} (who closed it); in the caller's transaction. */
    void notice(Poll poll, Long closerId) {
        poll.markCloseNoticed();
        var code = boards.byId(poll.getBoardId()).map(board -> board.code()).orElse(null);
        if (code == null) {
            return;
        }
        var told = new LinkedHashSet<Long>();
        entityManager.createQuery("select a.author.id from Article a where a.id = :id", Long.class)
                .setParameter("id", poll.getArticleId()).getResultStream().findFirst().ifPresent(told::add);
        told.addAll(votes.findVoterIds(poll.getId()));
        var link = "/boards/" + code + "/" + poll.getArticleId() + "#poll";
        for (var userId : told) {
            notifications.notify(userId, NotificationType.POLL_CLOSED, closerId, poll.getArticleId(), link, poll.getTitle());
        }
    }
}
