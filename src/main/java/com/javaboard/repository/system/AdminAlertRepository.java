package com.javaboard.repository.system;

import com.javaboard.domain.system.AdminAlert;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AdminAlertRepository extends JpaRepository<AdminAlert, Long> {

    /** The open (not confirmed) alert of a kind and key, if any. */
    Optional<AdminAlert> findFirstByKindAndAlertKeyAndConfirmedAtIsNull(String kind, String alertKey);

    /** Open alerts, the latest first. */
    List<AdminAlert> findByConfirmedAtIsNullOrderByLastAtDesc();

    /** Confirmed alerts, the latest first (a few, for the record). */
    List<AdminAlert> findByConfirmedAtIsNotNullOrderByConfirmedAtDesc(Pageable page);

    long countByConfirmedAtIsNull();

    /** A page of one kind's alerts, the latest first (e.g. jobs that did not run, on 정기 작업 결과). */
    Page<AdminAlert> findByKindOrderByLastAtDesc(String kind, Pageable page);
}
