package com.javaboard.repository.marketing;

import com.javaboard.domain.marketing.MarketingAudience;
import com.javaboard.domain.marketing.MarketingCampaign;
import com.javaboard.domain.marketing.MarketingKind;
import com.javaboard.domain.marketing.MarketingStatus;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

public interface MarketingCampaignRepository extends JpaRepository<MarketingCampaign, Long> {

    String ROW = "select new com.javaboard.repository.marketing.MarketingCampaignRow(c.id, c.kind, c.channel, c.audience, "
            + "c.minLevel, c.groupId, c.title, c.status, c.sendAt, c.sentCount, c.failedCount, c.finishedAt, "
            + "c.recallRequestedAt, c.recalledAt, c.recalledCount, c.expiresAt) "
            + "from MarketingCampaign c";

    /** The mailings that ended in a period, of some kinds, with {@code title} (a like pattern in small letters) in theirs. */
    String ENDED = " where c.finishedAt >= :from and c.finishedAt < :until and c.kind in :kinds "
            + "and lower(c.title) like :title escape '\\'";

    /** The mailings waiting for their time or being sent, the next first. */
    @Query(ROW + " where c.status in (com.javaboard.domain.marketing.MarketingStatus.SCHEDULED, "
            + "com.javaboard.domain.marketing.MarketingStatus.SENDING) order by c.sendAt, c.id")
    List<MarketingCampaignRow> findWaiting();

    @Query(value = ROW + ENDED + " order by c.finishedAt desc, c.id desc",
            countQuery = "select count(c) from MarketingCampaign c" + ENDED)
    Page<MarketingCampaignRow> findEnded(@Param("from") Instant from, @Param("until") Instant until,
                                         @Param("kinds") Collection<MarketingKind> kinds, @Param("title") String title,
                                         Pageable pageable);

    @Query(ROW + " where c.id = :id")
    java.util.Optional<MarketingCampaignRow> findRow(@Param("id") Long id);

    /** Mailings to a level above {@code highest} in one of the states, the next to be sent first. */
    @Query(ROW + " where c.audience = :audience and c.minLevel > :highest and c.status in :statuses order by c.sendAt, c.id")
    List<MarketingCampaignRow> findAboveLevel(@Param("audience") MarketingAudience audience,
                                              @Param("highest") int highest,
                                              @Param("statuses") Collection<MarketingStatus> statuses);

    /** Sends a mailing that has not started to {@code level} and above instead; 0 once it started. */
    @Modifying
    @Query("update MarketingCampaign c set c.minLevel = :level, c.updatedAt = :now where c.id = :id "
            + "and c.status = com.javaboard.domain.marketing.MarketingStatus.SCHEDULED")
    int changeScheduledLevel(@Param("id") Long id, @Param("level") int level, @Param("now") Instant now);

    /** Mailings whose time has come, and those a stopped server was sending (claimed before {@code staleBefore}). */
    @Query("select c.id from MarketingCampaign c where (c.status = com.javaboard.domain.marketing.MarketingStatus.SCHEDULED "
            + "and c.sendAt <= :now) or (c.status = com.javaboard.domain.marketing.MarketingStatus.SENDING "
            + "and c.claimedAt < :staleBefore) order by c.sendAt, c.id")
    List<Long> findDue(@Param("now") Instant now, @Param("staleBefore") Instant staleBefore, Limit limit);

    /** Takes a mailing for this server; 0 when another server has it or it was canceled. */
    @Modifying
    @Query("update MarketingCampaign c set c.status = com.javaboard.domain.marketing.MarketingStatus.SENDING, "
            + "c.claimedAt = :now, c.startedAt = coalesce(c.startedAt, :now) where c.id = :id and "
            + "((c.status = com.javaboard.domain.marketing.MarketingStatus.SCHEDULED and c.sendAt <= :now) or "
            + "(c.status = com.javaboard.domain.marketing.MarketingStatus.SENDING and c.claimedAt < :staleBefore))")
    int claim(@Param("id") Long id, @Param("now") Instant now, @Param("staleBefore") Instant staleBefore);

    /**
     * Moves past one member (in the same transaction as what was sent to them) and keeps the claim fresh; 0 once an
     * administrator stopped it, so the caller rolls back what it sent and stops.
     */
    @Modifying
    @Query("update MarketingCampaign c set c.lastUserId = :userId, c.sentCount = c.sentCount + :sent, "
            + "c.failedCount = c.failedCount + :failed, c.claimedAt = :now where c.id = :id "
            + "and c.status = com.javaboard.domain.marketing.MarketingStatus.SENDING")
    int advance(@Param("id") Long id, @Param("userId") Long userId, @Param("sent") int sent, @Param("failed") int failed,
                @Param("now") Instant now);

    @Modifying
    @Query("update MarketingCampaign c set c.status = :status, c.finishedAt = :now, c.claimedAt = null where c.id = :id "
            + "and c.status = com.javaboard.domain.marketing.MarketingStatus.SENDING")
    int finish(@Param("id") Long id, @Param("status") MarketingStatus status, @Param("now") Instant now);

    /** Stops a mailing being sent (an administrator's 중지); 0 when it is not being sent. */
    @Modifying
    @Query("update MarketingCampaign c set c.status = com.javaboard.domain.marketing.MarketingStatus.STOPPED, "
            + "c.finishedAt = :now, c.claimedAt = null where c.id = :id and c.status = "
            + "com.javaboard.domain.marketing.MarketingStatus.SENDING")
    int stop(@Param("id") Long id, @Param("now") Instant now);

    /** Mailings asked back (회수) that no server is taking back now (or one that stopped, claimed before {@code staleBefore}). */
    @Query("select c.id from MarketingCampaign c where c.recallRequestedAt is not null and c.recalledAt is null "
            + "and (c.claimedAt is null or c.claimedAt < :staleBefore) order by c.recallRequestedAt, c.id")
    List<Long> findRecallDue(@Param("staleBefore") Instant staleBefore, Limit limit);

    /** Takes a mailing asked back for this server; 0 when another server has it or it is done. */
    @Modifying
    @Query("update MarketingCampaign c set c.claimedAt = :now where c.id = :id and c.recallRequestedAt is not null "
            + "and c.recalledAt is null and (c.claimedAt is null or c.claimedAt < :staleBefore)")
    int claimRecall(@Param("id") Long id, @Param("now") Instant now, @Param("staleBefore") Instant staleBefore);

    /** Counts what one batch took back (in the same transaction) and keeps the claim fresh. */
    @Modifying
    @Query("update MarketingCampaign c set c.recalledCount = c.recalledCount + :count, c.claimedAt = :now "
            + "where c.id = :id")
    int recalled(@Param("id") Long id, @Param("count") int count, @Param("now") Instant now);

    @Modifying
    @Query("update MarketingCampaign c set c.recalledAt = :now, c.claimedAt = null where c.id = :id")
    int finishRecall(@Param("id") Long id, @Param("now") Instant now);

    /**
     * Asks the queue to take back the notices whose period ended by {@code now} (like an administrator's 회수, once
     * they ended after sending to someone); returns how many.
     */
    @Modifying
    @Query("update MarketingCampaign c set c.recallRequestedAt = :now where c.kind = "
            + "com.javaboard.domain.marketing.MarketingKind.NOTICE and c.expiresAt <= :now and c.recallRequestedAt is null "
            + "and c.sentCount > 0 and c.status in (com.javaboard.domain.marketing.MarketingStatus.DONE, "
            + "com.javaboard.domain.marketing.MarketingStatus.STOPPED, com.javaboard.domain.marketing.MarketingStatus.HALTED)")
    int expire(@Param("now") Instant now);

    /** Cancels the notices whose period ended before they were sent (a server that was down); returns how many. */
    @Modifying
    @Query("update MarketingCampaign c set c.status = com.javaboard.domain.marketing.MarketingStatus.CANCELED, "
            + "c.finishedAt = :now where c.kind = com.javaboard.domain.marketing.MarketingKind.NOTICE "
            + "and c.expiresAt <= :now and c.status = com.javaboard.domain.marketing.MarketingStatus.SCHEDULED")
    int cancelExpired(@Param("now") Instant now);

    /** Mailings that went to anyone, members reached and failures, of the mailings {@link #findEnded} finds. */
    @Query("select count(c), coalesce(sum(c.sentCount), 0), coalesce(sum(c.failedCount), 0) from MarketingCampaign c"
            + ENDED + " and c.sentCount + c.failedCount > 0")
    List<Object[]> totals(@Param("from") Instant from, @Param("until") Instant until,
                          @Param("kinds") Collection<MarketingKind> kinds, @Param("title") String title);
}
