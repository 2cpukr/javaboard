package com.javaboard.repository.adcheck;

import com.javaboard.domain.adcheck.AdCheckWaiting;
import com.javaboard.domain.report.ReportTarget;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.Optional;

public interface AdCheckWaitingRepository extends JpaRepository<AdCheckWaiting, Long> {

    boolean existsByTargetTypeAndTargetId(ReportTarget targetType, Long targetId);

    /** The one to look at next: the least tried, then the newest. */
    Optional<AdCheckWaiting> findFirstByOrderByTriesAscIdDesc();

    /** Takes one that was tried {@code tries} times; 0 when another server took it meanwhile. */
    @Modifying
    @Query("update AdCheckWaiting w set w.tries = w.tries + 1 where w.id = :id and w.tries = :tries")
    int claim(Long id, int tries);

    @Modifying
    @Query("delete from AdCheckWaiting w where w.targetType = :targetType and w.targetId = :targetId")
    int forget(ReportTarget targetType, Long targetId);

    @Modifying
    @Query("delete from AdCheckWaiting w where w.createdAt < :before")
    int forgetBefore(Instant before);
}
