package com.javaboard.repository.minigame;

import com.javaboard.domain.minigame.SutdaRound;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Optional;

public interface SutdaRoundRepository extends JpaRepository<SutdaRound, Long> {

    /** The member's round locked, so a button pressed twice settles it once. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from SutdaRound r where r.userId = :userId")
    Optional<SutdaRound> findLocked(@Param("userId") Long userId);

    @Modifying
    @Query("delete from SutdaRound r where r.playDate < :day")
    int deleteBefore(@Param("day") LocalDate day);
}
