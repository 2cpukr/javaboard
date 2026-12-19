package com.javaboard.repository.minigame;

import com.javaboard.domain.minigame.MiniGamePlay;
import com.javaboard.domain.minigame.MiniGamePlayId;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Optional;

public interface MiniGamePlayRepository extends JpaRepository<MiniGamePlay, MiniGamePlayId> {

    /** The day's row locked, so two rounds of one member count one after the other. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from MiniGamePlay p where p.id = :id")
    Optional<MiniGamePlay> findLocked(@Param("id") MiniGamePlayId id);

    @Query("select p.plays from MiniGamePlay p where p.id = :id")
    Optional<Integer> findPlays(@Param("id") MiniGamePlayId id);

    @Modifying
    @Query("delete from MiniGamePlay p where p.id.playDate < :day")
    int deleteBefore(@Param("day") LocalDate day);
}
