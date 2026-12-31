package com.javaboard.repository.system;

import com.javaboard.domain.system.AdminAlert;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface AdminAlertRepository extends JpaRepository<AdminAlert, Long> {

    /** The open (not confirmed) alert of a kind and key, if any. */
    Optional<AdminAlert> findFirstByKindAndAlertKeyAndConfirmedAtIsNull(String kind, String alertKey);

    /** The alert of a kind and key raised last before {@code before}, if any. */
    Optional<AdminAlert> findFirstByKindAndAlertKeyAndLastAtBeforeOrderByLastAtDesc(String kind, String alertKey, Instant before);

    /** Open alerts, the latest first. */
    List<AdminAlert> findByConfirmedAtIsNullOrderByLastAtDesc();

    /** Confirmed alerts of these kinds, the latest first (a few, for the record). */
    List<AdminAlert> findByConfirmedAtIsNotNullAndKindInOrderByConfirmedAtDesc(Collection<String> kinds, Pageable page);

    /** Confirmed alerts of every other kind, the latest first. */
    List<AdminAlert> findByConfirmedAtIsNotNullAndKindNotInOrderByConfirmedAtDesc(Collection<String> kinds, Pageable page);

    interface KindCount {

        String getKind();

        long getAlerts();
    }

    @Query("SELECT alert.kind AS kind, COUNT(alert) AS alerts FROM AdminAlert alert WHERE alert.confirmedAt IS NULL GROUP BY alert.kind")
    List<KindCount> countOpenByKind();

    @Modifying
    @Query("DELETE FROM AdminAlert alert WHERE alert.confirmedAt < :before")
    int deleteByConfirmedAtBefore(@Param("before") Instant before);

    /** A page of one kind's alerts, the latest first (e.g. jobs that did not run, on 정기 작업 결과). */
    Page<AdminAlert> findByKindOrderByLastAtDesc(String kind, Pageable page);
}
