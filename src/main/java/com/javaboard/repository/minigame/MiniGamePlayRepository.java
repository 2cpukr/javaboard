package com.javaboard.repository.minigame;

import com.javaboard.domain.minigame.MiniGamePlay;
import com.javaboard.domain.minigame.MiniGamePlayId;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface MiniGamePlayRepository extends JpaRepository<MiniGamePlay, MiniGamePlayId> {

    /** The day's row locked, so two rounds of one member count one after the other. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from MiniGamePlay p where p.id = :id")
    Optional<MiniGamePlay> findLocked(@Param("id") MiniGamePlayId id);

    @Query("select p.plays from MiniGamePlay p where p.id = :id")
    Optional<Integer> findPlays(@Param("id") MiniGamePlayId id);

    @Modifying
    @Query("delete from MiniGamePlay p where p.id.playDate < :day and (p.netPoints is null or p.id.playDate < :scoresFrom)")
    int deleteBefore(@Param("day") LocalDate day, @Param("scoresFrom") LocalDate scoresFrom);

    /**
     * The members (id, points won less points lost) who played the game on these days, the highest first; without
     * administrators and withdrawn members.
     */
    @Query("select u.id, sum(p.netPoints) from MiniGamePlay p join User u on u.id = p.id.userId "
            + "where p.id.game = :game and p.id.playDate between :from and :to and p.netPoints is not null "
            + "and u.status <> com.javaboard.domain.member.MemberStatus.WITHDRAWN "
            + "and not exists (select a.id from AdminUser a where a.user = u and a.isActive = true) "
            + "group by u.id order by sum(p.netPoints) desc, u.id")
    List<Object[]> topScores(@Param("game") String game, @Param("from") LocalDate from, @Param("to") LocalDate to,
                             Limit limit);
}
