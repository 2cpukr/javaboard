package com.javaboard.repository.attachment;

import com.javaboard.domain.attachment.ThumbnailJob;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface ThumbnailJobRepository extends JpaRepository<ThumbnailJob, Long> {

    boolean existsByKindAndFileId(String kind, Long fileId);

    /** The oldest jobs no server is working on (or whose server stopped before {@code staleBefore}). */
    @Query("select j from ThumbnailJob j where j.claimedAt is null or j.claimedAt < :staleBefore order by j.id")
    List<ThumbnailJob> findWaiting(@Param("staleBefore") Instant staleBefore, Limit limit);

    /** Takes a job for this server; 0 when another server took it first. */
    @Modifying
    @Query("update ThumbnailJob j set j.claimedAt = :now, j.attempts = j.attempts + 1 "
            + "where j.id = :id and (j.claimedAt is null or j.claimedAt < :staleBefore)")
    int claim(@Param("id") Long id, @Param("now") Instant now, @Param("staleBefore") Instant staleBefore);

    /** Gives a job back untried (no copy slot was free after all). */
    @Modifying
    @Query("update ThumbnailJob j set j.claimedAt = null, j.attempts = j.attempts - 1 where j.id = :id")
    int release(@Param("id") Long id);
}
