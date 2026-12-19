package com.javaboard.repository.ranking;

import com.javaboard.domain.ranking.MemberRankingPeriod;
import com.javaboard.domain.ranking.RankingPeriod;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.Optional;

public interface MemberRankingPeriodRepository extends JpaRepository<MemberRankingPeriod, Long> {

    boolean existsByPeriodTypeAndPeriodStart(RankingPeriod periodType, LocalDate periodStart);

    /** The latest counted period of this kind. */
    Optional<MemberRankingPeriod> findFirstByPeriodTypeOrderByPeriodStartDesc(RankingPeriod periodType);

    /** Older periods of this kind (their places go with them, ON DELETE CASCADE, and first by query for H2 tests). */
    @Modifying
    @Query("delete from MemberRankingPeriod p where p.periodType = :periodType and p.periodStart < :start")
    int deleteBefore(RankingPeriod periodType, LocalDate start);
}
