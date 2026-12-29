package com.javaboard.repository.outbox;

import com.javaboard.domain.outbox.OutboxJob;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

public interface OutboxJobRepository extends JpaRepository<OutboxJob, Long> {

    /** The oldest messages of a kind due now that no server is sending (or whose server stopped before {@code staleBefore}). */
    @Query("select j from OutboxJob j where j.kind = :kind and j.nextTryAt <= :now "
            + "and (j.claimedAt is null or j.claimedAt < :staleBefore) order by j.id")
    List<OutboxJob> findDue(@Param("kind") String kind, @Param("now") Instant now, @Param("staleBefore") Instant staleBefore,
                            Limit limit);

    /** The messages that wait now: all but those put off that were not tried yet. */
    @Query("select count(j) from OutboxJob j where j.attempts > 0 or j.nextTryAt <= :now")
    long countWaiting(@Param("now") Instant now);

    /** Takes a message for this server; 0 when another server took it first. */
    @Modifying
    @Query("update OutboxJob j set j.claimedAt = :now, j.attempts = j.attempts + 1 where j.id = :id "
            + "and j.nextTryAt <= :now and (j.claimedAt is null or j.claimedAt < :staleBefore)")
    int claim(@Param("id") Long id, @Param("now") Instant now, @Param("staleBefore") Instant staleBefore);

    /** Gives a failed message back, to be tried again at {@code nextTryAt}. */
    @Modifying
    @Query("update OutboxJob j set j.claimedAt = null, j.nextTryAt = :nextTryAt where j.id = :id")
    int retryAt(@Param("id") Long id, @Param("nextTryAt") Instant nextTryAt);

    /** Removes the messages of kinds nothing sends any more. */
    @Modifying
    @Query("delete from OutboxJob j where j.kind not in :kinds")
    int deleteOtherKinds(@Param("kinds") Collection<String> kinds);

    @Modifying
    @Query("delete from OutboxJob j where j.id = :id")
    int deleteJob(@Param("id") Long id);
}
