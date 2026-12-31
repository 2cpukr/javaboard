package com.javaboard.repository.adcheck;

import com.javaboard.domain.adcheck.AdCheckDay;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.Optional;

public interface AdCheckDayRepository extends JpaRepository<AdCheckDay, Long> {

    Optional<AdCheckDay> findByCheckDate(LocalDate checkDate);

    /** Counts one more unless the day has {@code limit} already; 0 then, and when the day has no row yet. */
    @Modifying
    @Query("update AdCheckDay d set d.asked = d.asked + 1 where d.checkDate = :day and d.asked < :limit")
    int take(LocalDate day, int limit);

    /** Counts one less. */
    @Modifying
    @Query("update AdCheckDay d set d.asked = d.asked - 1 where d.checkDate = :day and d.asked > 0")
    int giveBack(LocalDate day);
}
